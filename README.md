# Hệ thống quản lý bệnh viện

Đồ án DevOps (MD05): ứng dụng microservices mô phỏng việc đặt lịch khám, ghi kết quả khám và lập hóa đơn. Phần chính là quy trình
từ mã nguồn → kiểm thử → đóng gói → triển khai → giám sát → xử lý sự cố.

> Toàn bộ dữ liệu là giả lập. Không nhập thông tin sức khỏe hay thông tin cá nhân của người thật.

**Công nghệ**: Java 21, Spring Boot 4.2, Spring Cloud Gateway · React, Vite · PostgreSQL (mỗi service một database) · Kafka ·
Docker Compose · GitHub Actions, Trivy, GHCR · Prometheus, Grafana · Elasticsearch, Fluent Bit, Kibana.

## Đang có gì

| Phần | Trạng thái |
|---|---|
| `web`, `api-gateway`, `identity-service`, `common-lib` | Chạy được: đăng ký, đăng nhập, quản lý tài khoản |
| `patient-service`, `doctor-service`, `appointment-service` | Chạy được: hồ sơ, bác sĩ và ca làm việc, đặt lịch, xác nhận, đổi giờ, hủy |
| `examination-service` | Chạy được: bác sĩ ghi kết quả khám, bệnh nhân xem; ghi xong thì lịch hẹn chuyển sang "đã khám" |
| `billing-service` | Chạy được: tự lập hóa đơn sau khi khám, thanh toán mô phỏng, hủy hóa đơn, bảng giá |
| `notification-service` | Chạy được: báo cho bệnh nhân và bác sĩ khi lịch hẹn, kết quả khám, hóa đơn có thay đổi |
| CI/CD: kiểm thử, build image, quét Trivy, đẩy lên GHCR, triển khai, tự rollback | Chạy thật: `.github/workflows/ci-cd.yml`, `rollback.yml` |
| Giám sát (Prometheus, Grafana, Alertmanager) và log tập trung (Fluent Bit, Elasticsearch, Kibana) | Chạy thật: `deploy/docker-compose.observability.yml` |

Kế hoạch và tiến độ: [docs/04-ke-hoach.md](docs/04-ke-hoach.md), [docs/TIEN-DO.md](docs/TIEN-DO.md).

## Chạy trên máy

Cần JDK 21, Node 22, Docker Desktop. Trên Windows chạy các lệnh dưới đây trong Git Bash.

```bash
bash scripts/tao-env.sh                   # tạo .env với mật khẩu ngẫu nhiên, chỉ làm một lần
docker compose up -d                      # PostgreSQL (cổng 5433) và Kafka (9092)
./gradlew :identity-service:bootRun       # mỗi service một cửa sổ terminal, hoặc bấm Run trong IntelliJ
./gradlew :patient-service:bootRun        # tương tự cho các service còn lại
./gradlew :api-gateway:bootRun
cd web && npm install && npm run dev      # http://localhost:5173
```

Tài khoản có sẵn, mật khẩu chung là giá trị `DEMO_PASSWORD` trong `.env`:

| Email | Vai trò |
|---|---|
| `admin@example.com` | Quản trị |
| `letan@example.com` | Lễ tân |
| `bacsi01@example.com`, `bacsi02@example.com` | Bác sĩ |
| `benhnhan01@example.com`, `benhnhan02@example.com` | Bệnh nhân |

**IntelliJ**: mở thư mục gốc, chọn JDK 21 cho cả Project SDK và Gradle JVM. Service tự đọc `.env`, không cần khai biến môi trường.

## Kiểm thử

```bash
./gradlew checkstyleMain test             # unit test
./gradlew integrationTest                 # PostgreSQL và Kafka thật trong container, cần Docker đang chạy
cd web && npm run build                   # kiểm kiểu TypeScript và build
```

`postman/hospital.postman_collection.json` đi luồng đặt lịch từ đầu đến cuối và kiểm ma trận phân quyền của mọi endpoint. Mở bằng Postman,
điền `demoPassword` (giá trị `DEMO_PASSWORD` trong `.env`) rồi chạy cả collection theo thứ tự; hoặc chạy bằng dòng lệnh:

```bash
npx newman run postman/hospital.postman_collection.json --env-var "demoPassword=$(sed -n 's/^DEMO_PASSWORD=//p' .env)"
```

## Chạy cả hệ thống bằng container

```bash
for s in {identity,patient,doctor,appointment,examination,billing,notification}-service api-gateway; do docker build --build-arg SERVICE=$s -t ghcr.io/hoanggiabaoo/hospital-$s:dev .; done
docker build -t ghcr.io/hoanggiabaoo/hospital-web:dev web
IMAGE_TAG=dev WEB_PORT=8088 docker compose --env-file .env -f deploy/docker-compose.yml up -d --wait    # http://localhost:8088
```

## Triển khai

Merge vào `main` là tự triển khai: CI xanh → image lên GHCR → SSH vào server chạy `deploy/deploy.sh <commit SHA>` → chờ healthy → smoke test. Hỏng thì tự
quay về bản trước và job đỏ. Lùi bằng tay: Actions › **Rollback** › dán commit SHA.

Dựng server mới:

1. Ubuntu có Docker, user `deploy` trong nhóm `docker`, tường lửa mở cổng 22 và 80.
2. Tạo cặp khóa SSH riêng, thêm khóa công khai vào `~deploy/.ssh/authorized_keys`, đứng sau từ `restrict`.
3. Tạo `~/hospital/.env` từ `.env.example`, quyền 600.
   Phải điền `DISCORD_WEBHOOK_URL` (Discord › cài đặt kênh › Integrations › Webhooks), thiếu thì stack giám sát không bật.
4. GitHub: environment `production` chỉ cho nhánh `main`, đặt secret `DEPLOY_SSH_KEY` trong đó; thêm biến `DEPLOY_HOST`.
5. Đối chiếu dấu vân tay rồi ghi khóa host vào `deploy/known_hosts`.
6. Triển khai xong lần đầu thì đăng ký một tài khoản bệnh nhân riêng cho smoke test, ghi `SMOKE_EMAIL`, `SMOKE_PASSWORD` vào `.env`.

Cần 6 GB RAM và 40 GB đĩa. Chi tiết: [docs/03-devops.md](docs/03-devops.md) §5, §9.

## Giám sát và log

Không cổng nào của phần này mở ra Internet, xem qua SSH tunnel:

```bash
ssh -L 3000:localhost:3000 -L 5601:localhost:5601 -L 9090:localhost:9090 -L 9093:localhost:9093 deploy@<server>
```

| Muốn biết | Mở |
|---|---|
| Service nào chết, lỗi bao nhiêu, chậm tới đâu | Grafana <http://localhost:3000>, dashboard *Tổng quan* rồi *Theo service*. Tài khoản `admin`, mật khẩu là `GRAFANA_ADMIN_PASSWORD` trong `.env` của server |
| Một request đã đi qua đâu | Kibana <http://localhost:5601> › Discover › Open › *Truy vết một request*, gõ `correlationId : "<mã>"`. Mã nằm ở header `X-Correlation-Id` và trong thông báo lỗi |
| Cảnh báo nào đang bật | Alertmanager <http://localhost:9093>, và tin nhắn trên Discord |

## Khi gặp lỗi

| Hiện tượng | Cách xử lý |
|---|---|
| `Could not resolve placeholder 'JWT_SECRET'` | Chưa có `.env`: chạy `bash scripts/tao-env.sh` |
| `password authentication failed for user "identity"` | Database được tạo với mật khẩu cũ. Xóa dữ liệu dev rồi tạo lại: `docker compose down -v && docker compose up -d` |
| Web báo *Chức năng này tạm thời gián đoạn* | Service phía sau chưa chạy hoặc đang khởi động |
| Có mã truy vết trong thông báo lỗi | Trên server: tìm bằng Kibana như trên. Máy dev: tìm trong log của gateway và service |
| Job deploy đỏ ở bước *Cập nhật stack giám sát* | Ứng dụng vẫn đang chạy bản mới. Đọc dòng lỗi của bước đó: thường là đĩa không đủ hoặc thiếu biến trong `.env` |

## Tài liệu

[Yêu cầu và quyết định](docs/00-yeu-cau.md) · [Nghiệp vụ](docs/01-nghiep-vu.md) · [Kiến trúc](docs/02-kien-truc.md) ·
[DevOps](docs/03-devops.md) · [Minh chứng](docs/minh-chung/README.md)

## Quy ước Git

Nhánh `feat/…`, `fix/…`, `ci/…`, `docs/…` từ `main`; vào `main` bằng Pull Request, merge kiểu squash. Commit theo Conventional Commits,
ví dụ `feat(identity): lock account after repeated failed logins`.
