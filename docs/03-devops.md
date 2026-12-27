# DevOps: CI/CD, triển khai, giám sát, log

Kế thừa cách làm đã chạy thật ở CDTH-QLTT (GitHub Actions → GHCR → SSH → `docker compose`, bí mật nằm trên server, không
lùi phiên bản khi hai lần deploy chồng nhau) và thiết kế lại cho nhiều service: ma trận image, quét Trivy, smoke test,
**rollback tự động**, tách stack giám sát.

> Đã có thật: §3 CI, §4 image, §5 CD, §6 compose. Còn lại là thiết kế; viết xong mục nào thì sửa mục đó cho khớp.

## 1. Tổng quan

```
nhánh feat/* ─► Pull Request ─┬─ quality           checkstyle + unit test + JaCoCo
                              ├─ deploy-config     shellcheck, compose, promtool, amtool, Fluent Bit --dry-run
                              ├─ integration-test  Testcontainers: PostgreSQL + Kafka thật
                              └─ images (ma trận theo service)  docker build → Trivy        (KHÔNG push)
                                     ▼
                                   ci-ok  đỏ thì không merge được (branch protection)
push main ───► như trên ─► images: build → Trivy → push GHCR tag <commit SHA>
                                     ▼
                              deploy (environment: production)
                                SSH → chép deploy/ vào incoming/ → deploy.sh <sha>
                                       ghi nhớ bản đang chạy → pull → up -d --wait → smoke-test.sh
                                       ├─ đạt   → ghi .release
                                       └─ hỏng  → quay về bản cũ → smoke test lại → job ĐỎ
                                observability.sh → cập nhật stack giám sát → smoke-observability.sh
workflow_dispatch rollback.yml (nhập SHA) ─► deploy.sh <sha cũ>
```

## 2. Source control

Monorepo. `main` được bảo vệ: chỉ vào bằng PR, bắt buộc check `ci-ok` xanh.
Quy tắc nhánh và commit (Conventional Commits, squash merge, PR phải xanh) ghi trong `README.md`.

## 3. CI — `.github/workflows/ci-cd.yml`

| Job | Chạy | Ghi chú |
|---|---|---|
| `quality` | `./gradlew checkstyleMain test jacocoTestReport` | Luôn upload báo cáo test + JaCoCo làm artifact (`if: always()`) |
| `integration-test` | ma trận theo module: `./gradlew :<module>:integrationTest` | Mỗi module một runner, có sẵn Docker cho Testcontainers; upload báo cáo. Job `quality` kiểm module nào cũng có trong ma trận |
| `deploy-config` | ShellCheck, `docker compose config`, `promtool check config` và `test rules`, `amtool check-config`, Fluent Bit `--dry-run` | File cấu hình không có compiler nào soát. Kiểm bằng đúng phiên bản image sẽ chạy |
| `images` | ma trận theo service đã có: build (`load: true`) → Trivy → push | `needs: quality, integration-test`. Chỉ push khi là `main`; SHA đã có image thì không ghi đè |
| `ci-ok` | Đỏ nếu một trong các job trên không thành công | Check duy nhất branch protection yêu cầu: mỗi service trong ma trận là một check riêng, thêm service mà quên khai báo là hở |
| `deploy` | §5 | Chỉ `main`; nhóm `deploy-production`, không hủy lượt đang chạy, `queue: max` để không mất lượt đang chờ |

- `rehearsal.yml` (chạy khi PR đổi `deploy/**`, hoặc bấm tay): dựng cả hệ thống và stack giám sát trên một máy sạch bằng chính các script của server,
  giết `billing-service` rồi chờ cảnh báo và tin khôi phục. Máy dev không đủ RAM cho Elasticsearch. Không bắt buộc để merge.
- PR: push mới hủy lượt cũ. `main`: mỗi commit một nhóm `concurrency`, để merge liên tiếp không làm mất image của commit ở giữa.
- `permissions: contents: read` ở đầu file; chỉ job `images` có `packages: write`.
- **Quét trước khi push, và push đúng image đã quét** (build một lần, không build lại để push).
- Trivy: `severity: HIGH,CRITICAL`, `ignore-unfixed: true`, `exit-code: 1`; ngoại lệ ghi trong `.trivyignore` kèm lý do và ngày hết hạn. Kết quả lưu artifact.
- Action của bên thứ ba **ghim theo commit SHA**, không theo tag: tag có thể bị trỏ sang mã khác.
- Chỉ đổi `docs/**`, `**/*.md` thì không cần deploy. **Không** dùng `paths-ignore` ở `pull_request`: check bắt buộc không
  chạy thì PR kẹt mãi ở "Expected".

## 4. Image

- Một `Dockerfile` ở gốc, `--build-arg SERVICE=appointment-service`; multi-stage (JDK build → JRE alpine chạy), user không phải root, `HEALTHCHECK`.
- Jar được tách tầng, tầng thư viện (100 MB) nằm ngay trên image nền nên dùng chung cho các bản và các service. Mỗi bản mới của một service
  chiếm thêm 10–20 MB trên server; để nguyên file jar thì khoảng 200 MB, vì Docker ở đó giữ cả bản nén lẫn bản đã bung. Đặt tầng thư viện
  sau `apk upgrade` thì vẫn mất 120 MB: tầng dưới khác nhau là phải bung lại. Đo bằng `docker system df`, đừng tin cột UNIQUE SIZE.
- CI dùng lại thư viện Gradle của các lượt trước (`gradle-deps`), nếu không mỗi service tải hơn 700 file và Maven Central trả lỗi 429.
- Tầng chạy có `apk upgrade`, vì image nền ra chậm hơn bản vá. CI luôn build lại tầng này (`pull: true`, `no-cache-filters: runtime`);
  lấy từ cache thì bản vá bị đóng băng. Lần quét đầu 25/12/2026: web 39 lỗ hổng HIGH/CRITICAL, identity 4; sau khi vá còn 0.
- Lỗ hổng ở thư viện Java: ghim bản vá trong `dependencyManagement` của `build.gradle`, kèm ngày. Mỗi lần nâng Boot phải xem lại:
  `kafka-clients` đã kéo bản bằng hoặc mới hơn thì xóa, để lại là ép xuống bản cũ.
- Tên: `ghcr.io/hoanggiabaoo/hospital-<service>:<commit SHA đủ 40 ký tự>`. **Không đẩy `latest`** ⇒ không ai chạy nhầm được bản không rõ nguồn gốc.
- Nhãn `org.opencontainers.image.source` để package gắn với repo.

## 5. CD

### Trên server — `~/hospital` của user `deploy`

| File | Nguồn |
|---|---|
| `docker-compose.yml`, `docker-compose.observability.yml`, các script, `postgres/`, `prometheus/`, `grafana/`… | CI chép từ `deploy/` vào `incoming/`; `deploy.sh` giữ khóa và kéo đủ image rồi mới đưa vào dùng. Sửa trong repo, không sửa trên server |
| `.env` | Sinh **trên server**, quyền 600, không có trong repo hay GitHub: mật khẩu từng DB, `JWT_SECRET`, `DEMO_PASSWORD`, tài khoản smoke test, Grafana |
| `.release` | SHA đang chạy tốt gần nhất — chỉ ghi **sau khi** smoke test đạt |
| `.releases/<sha>/` | Compose và smoke test của từng bản đã chạy tốt, dùng khi quay về. Lỗi có thể nằm trong chính compose mới; còn smoke test mới thì đòi cả service mà bản cũ chưa có |
| `releases.log` | Nhật ký mỗi lần triển khai và rollback — minh chứng cho kịch bản 6 |
| `deploy.log` | Toàn bộ output của lần chạy gần nhất, đọc được cả khi SSH đã đứt |

GitHub chỉ giữ một bí mật là `DEPLOY_SSH_KEY`, đặt trong environment `production` mà **chỉ nhánh `main` dùng được**: workflow sửa ở nhánh khác không đọc được khóa.
Host ở Variables (`DEPLOY_HOST`). Khóa host ghi sẵn trong `deploy/known_hosts` (không `ssh-keyscan` lúc chạy). Token GHCR là `GITHUB_TOKEN` của
lần chạy, đi qua stdin, nằm trong thư mục tạm và bị xóa khi script kết thúc.

### `deploy.sh <sha>` làm gì

1. `flock` để không có hai lần chạy chồng nhau. Đọc `.release` → `PREV`.
2. Kiểm compose và `.env` đọc được, rồi kéo các image của ta, thử lại 3 lần. Hỏng ở đây ⇒ thoát, **chưa đụng** container hay file nào.
3. Thay **lần lượt từng service**, mỗi service `healthy` rồi mới sang service kế tiếp. Bản hỏng lộ ra ở service đầu tiên, các service sau chưa bị đụng tới.
   Trong vài phút đó bản mới và bản cũ chạy lẫn nhau, nên API nội bộ và event cũng phải theo quy tắc *chỉ thêm* ở dưới.
4. `smoke-test.sh`, đi từ cửa vào như người dùng: trang web mở được, đăng nhập → 200, không token → 401, sai vai trò → 403, `/internal/**` và
   `/actuator/**` → 404 (Nginx chặn; phần gateway chặn do `GatewayIT` kiểm). Tài khoản dùng để kiểm là tài khoản riêng, email không công bố: tài khoản demo
   thì ai cũng gõ sai 5 lần để khóa được, và mọi lần triển khai sẽ đỏ. **Chỉ đọc**, không để lại dữ liệu rác. Mỗi service thêm vào phải có một dòng ở đây.
5. Đạt ⇒ lưu `.releases/<sha>/` rồi mới ghi `.release`, dọn image cũ nhưng **giữ 3 bản gần nhất** để rollback không phải tải lại.
6. Hỏng ở 3 hoặc 4 ⇒ in log service lỗi → lấy lại file trong `.releases/<PREV>/` → chạy lại bước 3–4 với `PREV` → thoát mã 1. Job đỏ dù hệ thống đã sống lại.
   Bước này chạy nốt cả khi SSH đứt, bấm Cancel hay không ghi được nhật ký.

Trước khi deploy, workflow so SHA với `.release`: server đang chạy bản mới hơn (là con cháu của commit này) thì bỏ qua.

### `observability.sh` làm gì

Chạy sau `deploy.sh`, cập nhật stack giám sát. Hỏng ở đây thì job đỏ nhưng ứng dụng vẫn đang chạy bản mới, không lùi.

1. Thiếu image mà đĩa còn dưới 10 GB ⇒ dừng. Kéo tới lúc đầy đĩa thì PostgreSQL và Kafka của ứng dụng cũng hết chỗ ghi.
2. Bật Elasticsearch, nạp mẫu chỉ mục **trước khi** Fluent Bit gửi dòng log đầu tiên. Sau đó bật phần còn lại.
3. Gửi `SIGHUP` cho Prometheus, Alertmanager, Fluent Bit để nạp cấu hình mới mà không khởi động lại; Grafana tự đọc lại dashboard. Nạp data view vào Kibana.
4. `smoke-observability.sh`: đủ 10 nguồn số liệu, có quy tắc cảnh báo, có dashboard, và **một request thật truy vết được trong Elasticsearch** qua web →
   gateway → appointment → doctor. Container healthy mà không có dữ liệu thì cũng như không.

### Rollback và database

Rollback **chỉ lùi image, không lùi database**. Vì vậy mọi migration phải chạy được với cả bản code trước đó:

| Muốn | Làm |
|---|---|
| Thêm cột | Cho phép NULL hoặc có `DEFAULT` |
| Đổi tên / xóa cột | Hai lần phát hành: bản N thêm cột mới và ghi cả hai; bản N+1 mới bỏ cột cũ |
| Sửa migration đã merge | Không bao giờ. Thêm `V<n+1>__…` |

Event cũng vậy: chỉ thêm trường, bên nhận bỏ qua trường lạ.

Lùi bằng tay: Actions › **Rollback** › Run workflow › dán SHA. SHA phải nằm trên `main`, có image (commit chỉ đổi tài liệu không build nên không có)
và đã có `deploy/smoke-test.sh`, tức là từ GĐ 3 trở đi. **Lùi xong phải revert commit hỏng trên `main` trước lần merge kế tiếp**: lần merge đó chứa cả
commit hỏng nên sẽ đưa nó trở lại.

### Đã diễn tập trên server, 26/12/2026

| Tình huống | Kết quả |
|---|---|
| Triển khai lần đầu | 128 giây, phần lớn là tải image |
| Tag không phải SHA · SHA không có image · compose sai cú pháp | Từ chối, container đang chạy không bị đụng tới |
| Hai lần deploy chồng nhau | Lần sau bị từ chối |
| Container `unhealthy` | Tự lùi, 65 giây từ lúc bắt đầu tới lúc bản cũ chạy lại |
| Mọi container healthy nhưng smoke test hỏng | Tự lùi, smoke test cũng về bản cũ |
| Container `unhealthy`, SSH bị cắt sau 8 giây và không ghi được `releases.log` | Script tự chạy nốt và lùi về bản cũ |

Mỗi service chỉ chạy một container nên deploy không phải zero-downtime. Đo trên server, hỏi từng service mỗi giây trong lúc triển khai, 27/12/2026:

| Cách thay | Mỗi chức năng gián đoạn |
|---|---|
| Cả loạt, 7 service cùng khởi động | 154 giây, mọi chức năng cùng lúc |
| Lần lượt từng service (đang dùng) | 33–41 giây: 12 giây chung khi thay gateway, 20–27 giây khi thay chính service đó |

Cả lượt triển khai mất 5 phút. Không service nào chết quá 1 phút nên cảnh báo `ServiceDown` không kêu oan. `start-period` của healthcheck vẫn để 180
giây: lần dựng đầu tiên hoặc khi cả máy khởi động lại thì mọi service vẫn lên cùng lúc.

### `observability.sh` làm gì

Chạy sau `deploy.sh`, cập nhật stack giám sát. Hỏng ở đây thì job đỏ nhưng ứng dụng vẫn đang chạy bản mới, không lùi.

1. Thiếu image mà đĩa còn dưới 10 GB ⇒ dừng. Kéo tới lúc đầy đĩa thì PostgreSQL và Kafka của ứng dụng cũng hết chỗ ghi.
2. Bật Elasticsearch, nạp mẫu chỉ mục **trước khi** Fluent Bit gửi dòng log đầu tiên. Sau đó bật phần còn lại.
3. Gửi `SIGHUP` cho Prometheus, Alertmanager, Fluent Bit để nạp cấu hình mới mà không khởi động lại; Grafana tự đọc lại dashboard. Nạp data view vào Kibana.
4. `smoke-observability.sh`: đủ 10 nguồn số liệu, có quy tắc cảnh báo, có dashboard, và **một request thật truy vết được trong Elasticsearch** qua web →
   gateway → appointment → doctor. Container healthy mà không có dữ liệu thì cũng như không.

### Rollback và database

Rollback **chỉ lùi image, không lùi database**. Vì vậy mọi migration phải chạy được với cả bản code trước đó:

| Muốn | Làm |
|---|---|
| Thêm cột | Cho phép NULL hoặc có `DEFAULT` |
| Đổi tên / xóa cột | Hai lần phát hành: bản N thêm cột mới và ghi cả hai; bản N+1 mới bỏ cột cũ |
| Sửa migration đã merge | Không bao giờ. Thêm `V<n+1>__…` |

Event cũng vậy: chỉ thêm trường, bên nhận bỏ qua trường lạ.

Lùi bằng tay: Actions › **Rollback** › Run workflow › dán SHA. SHA phải nằm trên `main`, có image (commit chỉ đổi tài liệu không build nên không có)
và đã có `deploy/smoke-test.sh`, tức là từ GĐ 3 trở đi. **Lùi xong phải revert commit hỏng trên `main` trước lần merge kế tiếp**: lần merge đó chứa cả
commit hỏng nên sẽ đưa nó trở lại.

### Đã diễn tập trên server, 26/12/2026

| Tình huống | Kết quả |
|---|---|
| Triển khai lần đầu | 128 giây, phần lớn là tải image |
| Tag không phải SHA · SHA không có image · compose sai cú pháp | Từ chối, container đang chạy không bị đụng tới |
| Hai lần deploy chồng nhau | Lần sau bị từ chối |
| Container `unhealthy` | Tự lùi, 65 giây từ lúc bắt đầu tới lúc bản cũ chạy lại |
| Mọi container healthy nhưng smoke test hỏng | Tự lùi, smoke test cũng về bản cũ |
| Container `unhealthy`, SSH bị cắt sau 8 giây và không ghi được `releases.log` | Script tự chạy nốt và lùi về bản cũ |

Mỗi service chỉ chạy một container nên deploy không phải zero-downtime. Thời gian không đăng nhập được, hỏi server 2 giây một lần, 27/12/2026:

| Số service | Mỗi service khởi động | Gián đoạn |
|---|---|---|
| 6 (thêm billing) | 113–121 giây | 132 giây |
| 7 (thêm notification) | 130–139 giây | 154 giây |

Càng nhiều service cùng khởi động trên 2 vCPU thì mỗi cái càng chậm. Vì vậy `start-period` của healthcheck là 180 giây. Muốn ngắn lại thì thay lần
lượt từng service thay vì cả loạt.

## 6. Docker Compose

Hai stack tách nhau, để deploy ứng dụng không khởi động lại phần giám sát, và phần giám sát còn sống khi ứng dụng chết:

| File | Gồm |
|---|---|
| `docker-compose.yml` (gốc repo) | Máy dev: chỉ PostgreSQL + Kafka |
| `deploy/docker-compose.yml` | postgres, kafka, web, api-gateway, 7 service |
| `deploy/docker-compose.observability.yml` | prometheus, alertmanager, grafana, node-exporter, kafka-exporter, fluent-bit, elasticsearch, kibana |

- **Network**: `edge` (web + gateway) · `backend` (gateway + service) · `data` (service + postgres + kafka). Web và gateway không thấy database.
- **Cổng ra ngoài**: chỉ web `80:8080`. Grafana, Kibana, Prometheus gắn `127.0.0.1:` và xem qua SSH tunnel —
  cổng Docker publish **đi vòng qua UFW**, nên UFW không cứu được.
- **Volume**: `postgres-data`, `kafka-data`, `prometheus-data`, `grafana-data`, `es-data`.
- Mọi service có `restart: unless-stopped`, `healthcheck`, `mem_limit`; `depends_on: condition: service_healthy` với postgres và kafka.
- Image hạ tầng ghim phiên bản cụ thể, không `latest`.
- `postgres:18` lưu dữ liệu ở `/var/lib/postgresql` (bản ≤ 17 là `/var/lib/postgresql/data`) — gắn volume sai chỗ là mất dữ liệu khi tạo lại container.
- `deploy/postgres/init-databases.sh` tạo 7 database + 7 user. Script này **chỉ chạy khi volume còn trống**; thêm service sau này phải tạo database bằng tay.

## 7. Monitoring

| Nguồn | Scrape |
|---|---|
| 7 service | `http://<service>:<cổng>/actuator/prometheus`, 15 giây một lần |
| api-gateway | cổng quản trị `:8090`, không publish |
| Kafka | kafka-exporter `:9308` — độ trễ của từng consumer group, vẫn đo được khi chính service nhận đã chết |
| Máy chủ | node-exporter |

- Nhãn `application` = tên service, do Prometheus gắn theo địa chỉ nên service chết vẫn còn nhãn.
- Request tới `/actuator` không tính vào tỷ lệ lỗi và p95: healthcheck gọi liên tục, tính vào là làm loãng số liệu của người dùng.
- Dashboard nạp tự động từ `deploy/grafana/`: **Tổng quan** (service sống/chết theo thời gian, request/s, tỷ lệ lỗi 5xx, p95, đặt lịch, event tồn đọng, CPU/RAM/đĩa) và
  **Theo service** (biến `$application`: JVM heap, GC, thread, HTTP theo URI, pool kết nối DB, circuit breaker).
- Metric nghiệp vụ: `appointments_booked_total`, `appointments_slot_conflict_total`, `outbox_pending_events`.

| Cảnh báo | Điều kiện |
|---|---|
| `ServiceDown` | `up == 0` trong 1 phút, gồm cả hai exporter |
| `HighErrorRate` | 5xx > 5% tổng request trong 2 phút |
| `EventDeadLettered` | `increase(events_dead_lettered_total[5m]) > 0` |
| `ConsumerLagging` | `kafka_consumergroup_lag > 20` trong 2 phút |
| `OutboxStuck` | `outbox_pending_events > 20` trong 2 phút |
| `DiskAlmostFull` | đĩa dùng trên 85% trong 5 phút. Đầy 95% thì Elasticsearch chuyển sang chỉ đọc, log ngừng vào mà không báo lỗi ở đâu |

Quy tắc cảnh báo có test (`deploy/prometheus/alerts.test.yml`): dựng số liệu giả, kiểm cảnh báo bật đúng lúc và không bật oan.

Alertmanager gửi về Discord webhook (URL là bí mật, nằm trong `.env`). Có tin cả lúc bắt đầu lẫn lúc khôi phục.

Xem từ máy mình, mật khẩu Grafana là `GRAFANA_ADMIN_PASSWORD` trong `.env` trên server:

```bash
ssh -L 3000:localhost:3000 -L 5601:localhost:5601 -L 9090:localhost:9090 -L 9093:localhost:9093 deploy@<server>
# Grafana http://localhost:3000 · Kibana :5601 · Prometheus :9090 · Alertmanager :9093
```

## 8. Logging

- Service ghi **JSON ra stdout** bằng structured logging có sẵn của Spring Boot (`logging.structured.format.console: ecs`), không ghi file.
  Stack trace cắt ở 8 KB, nguyên nhân gốc đứng đầu: Docker cắt đôi dòng dài hơn 16 KB, nửa dòng thì không còn là JSON.
- Gateway và mỗi service ghi một dòng `access` cho mỗi request (đường dẫn, mã trả về, thời gian; không có query string). Service chỉ đọc dữ liệu
  không có dòng log nghiệp vụ nào, thiếu dòng này thì chuỗi truy vết đứt ở đó. `/actuator` không ghi: Docker và Prometheus hỏi liên tục.
- Fluent Bit đọc file log của Docker, tách JSON, đẩy vào Elasticsearch chỉ mục `hospital-logs-YYYY.MM.DD`. Chỉ lấy container của project `hospital`.
- PostgreSQL, Kafka, nginx ghi chữ thường: `normalize.lua` đưa về cùng bộ trường (tên service lấy từ nhãn của Docker, mức lỗi đoán theo từ khóa,
  mã truy vết lấy ở cuối dòng của nginx). Không làm vậy thì trường `log` vừa là chữ vừa là object, Elasticsearch từ chối một trong hai loại.
- Elasticsearch chết thì Fluent Bit gửi lại trong khoảng nửa giờ rồi mới bỏ; gửi lại không sinh dòng trùng.
- Trường chuẩn: `@timestamp` · `service.name` · `log.level` · `correlationId` · `message`.
- Correlation ID: gateway sinh → header `X-Correlation-Id` → MDC → Feign header → header message Kafka → MDC bên nhận. Trả lại cho client trong header và thân lỗi.
- Docker giới hạn log `max-size: 10m`, `max-file: 3`. Chỉ mục tự xóa sau 7 ngày (ILM).
- Kibana › Discover › Open có sẵn hai câu tìm kiếm: *Truy vết một request*, *Lỗi và cảnh báo của mọi service*. Truy vấn mẫu `correlationId : "…"`, `service.name : "billing-service" and log.level : "ERROR"`.
- **Không log**: token, mật khẩu, nội dung khám, tên, SĐT, email. Chỉ ghi ID.

## 9. Máy chủ

VPS Ubuntu 24.04, **2 vCPU / 6 GB RAM / 40 GB đĩa**, 2 GB swap — chính là máy từng chạy CDTH-QLTT.

| Nhóm | RAM | Nguồn số liệu |
|---|---|---|
| 7 service × ~300 MB | ~2,1 GB | đo trên VPS vài phút sau khi khởi động, 27/12/2026; sau 17.000 request thì ~310 MB |
| Kafka 374 · gateway 153 · web 4 · PostgreSQL 134 MB | ~0,7 GB | đo cùng lúc, đủ 7 database |
| Hệ điều hành + Docker | ~0,65 GB | đo trên VPS, 27/12/2026 |
| Elasticsearch 920 · Kibana 860 MB | ~1,75 GB | đo trên runner của GitHub, 27/12/2026. Heap của Kibana dưới 700 MB thì không khởi động được |
| Grafana 280 · Prometheus 75 · Alertmanager, Fluent Bit, 2 exporter 65 MB | ~0,4 GB | đo cùng lúc, 7 phút sau khi bật |
| **Tổng** | **~5,6 GB** trên 5,8 GB | sát, có thêm 2 GB swap |

- **QLTT và torano phải dừng** vì cùng giữ cổng 80. Đã dừng cả hai, cùng `nginx-8080`, `nginx-8081`, ngày 26/12/2026; dữ liệu còn nguyên trong volume.
  Bật lại: `cd ~/qltt` hoặc `cd ~/torano` rồi `docker compose start`. Push lên `main` của một trong hai repo đó sẽ tự bật nó lại và chiếm cổng 80.
- Trước GĐ 6 máy còn trống 2,5 GB RAM (27/12/2026), phần giám sát và log cần khoảng 2,2 GB. Chật thì tắt Kibana khi không dùng (`docker compose stop kibana`): log vẫn được gom, bật lại là tra được.
- **Mở rộng đĩa trước**: ổ 40 GB nhưng phân vùng mới 20 GB, còn trống 4,5 GB (26/12/2026), không đủ cho image của Elasticsearch, Kibana và các bản để rollback.
  `sda2` là phân vùng cuối nên mở được khi máy đang chạy: `sudo growpart /dev/sda 2` rồi `sudo resize2fs /dev/sda2`. Chụp snapshot trước.

Máy dev: Docker Desktop giới hạn 4 GB, đủ cho PostgreSQL, Kafka và Testcontainers. Không chạy cả EFK trên máy dev.

Bảo mật máy chủ: user `deploy`, chỉ SSH key, chặn root, UFW mở 22 và 80.

## 10. Xử lý sự cố

1. Cảnh báo báo service nào → Grafana xem bắt đầu lúc nào, service nào lỗi trước.
2. Kibana: `service.name` + `log.level: ERROR` quanh thời điểm đó → lấy một `correlationId` → xem cả chuỗi.
3. `docker compose ps`, `docker compose logs --tail=200 <service>`.
4. Khôi phục: `docker compose restart <service>`, hoặc workflow `rollback` với SHA trước.
5. Kiểm lại: smoke test, cảnh báo về *resolved*, lag và outbox về 0; event trong `<service>.dlt` thì sửa nguyên nhân rồi gửi lại bằng
   `~/hospital/incoming/resend-dead-letters.sh <service>`. Ví dụ: kết quả khám ghi mã dịch vụ chưa có giá thì chưa có hóa đơn; thêm giá rồi gửi lại.
6. Ghi lại vào `docs/su-co/<ngày>-<tên>.md`: dòng thời gian, nguyên nhân, cách phát hiện, cách phòng.
