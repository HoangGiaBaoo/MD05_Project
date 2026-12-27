# Kế hoạch thực hiện

Chưa có hạn nộp trong đề cương nên chia theo giai đoạn, chưa gắn ngày. Có hạn rồi thì ghi ngày vào cột *Hạn*.

Nguyên tắc: **dựng đường ống trước, nghiệp vụ sau**. Có CI/CD từ khi mới có một service thì mỗi service thêm vào đều được
kiểm và triển khai ngay; để dồn cuối kỳ là phần 15 điểm (CD) dễ hỏng nhất.

## 1. Giai đoạn

| GĐ | Nội dung | Xong khi | Hạn |
|---|---|---|---|
| 1 | **Khung**: Gradle multi-project, `common-lib`, gateway, identity-service, web (đăng nhập, đăng ký, quản lý tài khoản), compose dev, README | Đăng nhập từ web qua gateway trên máy; `./gradlew test` xanh | |
| 2 | **CI + image**: Dockerfile, `ci-cd.yml` (quality, integration-test, images), Trivy, GHCR, branch protection | PR có lỗi test bị chặn; image SHA có trên GHCR | |
| 3 | **CD**: máy chủ, `deploy.sh`, `smoke-test.sh`, rollback | Merge là lên server; bản hỏng tự lùi | |
| 4 | **Lõi nghiệp vụ**: patient, doctor, appointment (đặt / đổi / hủy) + màn hình tìm bác sĩ, đặt lịch, lịch hẹn, quầy lễ tân | `ConcurrentBookingIT` xanh; luồng bước 1–4 chạy trên server | |
| 5 | **Nghiệp vụ sau khám**: examination, billing, notification + màn hình ghi kết quả khám, hóa đơn, thông báo | Luồng đầu–cuối chạy; event giao trùng không tạo 2 hóa đơn | |
| 6 | **Monitoring + logging**: Prometheus, Grafana, Alertmanager, EFK | Tìm được cả chuỗi log của một request bằng Correlation ID | |
| 7 | **Diễn tập + tài liệu**: 6 kịch bản demo, báo cáo sự cố, sơ đồ, README | Chạy trọn 6 kịch bản hai lần không vấp | |

Structured logging, Correlation ID và Actuator làm luôn ở GĐ 1 (nằm trong `common-lib`), không đợi GĐ 6.

Nếu thiếu thời gian, cắt theo thứ tự: đổi bảng giá qua API → hủy ca làm việc → đánh dấu không đến → dashboard theo service (giữ
dashboard tổng quan). **Không cắt**: chống đặt trùng, smoke test, rollback, Correlation ID, cảnh báo.

## 2. Thứ tự việc trong một service

Migration → entity + repository → service + unit test → controller → integration test → Postman → màn hình web → thêm vào ma trận image,
compose, `prometheus.yml`, route gateway. Dùng `/ke-hoach <việc>` để chia nhỏ.

## 3. Sáu kịch bản demo bắt buộc (mục 8 đề cương)

| # | Kịch bản | Chuẩn bị | Cho xem |
|---|---|---|---|
| 1 | CI chặn thay đổi lỗi | [PR #3](https://github.com/HoangGiaBaoo/MD05_Project/pull/3), nhánh `demo/failing-test` làm sai phần khóa tài khoản. Không merge | PR đỏ, nút merge bị khóa; sửa lại → xanh |
| 2 | Merge → image → server | Một thay đổi nhỏ nhìn thấy được (đổi một `message` trả về; `/actuator` không mở ra ngoài nên đừng dùng để khoe) | Actions, tag SHA trên GHCR, `.release` trên server |
| 3 | Metrics thay đổi | `scripts/demo-tai.sh http://<server>`: 200 request xem lịch, rồi hai bệnh nhân tranh 5 khung giờ | Grafana › Tổng quan: request/s, p95, *Đặt lịch mỗi phút* có cả "đặt được" và "bị chặn vì trùng giờ" |
| 4 | Truy vết Correlation ID | Mã do `demo-tai.sh` in ra ở dòng cuối, hoặc `X-Correlation-Id` ở header trả về khi đặt lịch trên web | Kibana: log gateway → appointment → doctor → notification cùng một mã |
| 5 | Service chết | `ssh deploy@<server> 'cd hospital && bash -s' < scripts/demo-su-co.sh`: tắt `billing-service`, ghi một kết quả khám, chờ cảnh báo, bật lại | Cảnh báo `ServiceDown`; ghi kết quả khám **vẫn thành công**; bật lại billing → hóa đơn tự xuất hiện |
| 6 | Bản lỗi và rollback | Nhánh `demo/*` chứa bản hỏng: test vẫn xanh nhưng profile `prod` đòi một biến môi trường chưa khai báo. Mở lại cho lần diễn tập sau: `git switch -c demo/broken-release-2 origin/main && git revert c2b3fc4`, rồi mở PR. Demo xong phải revert ngay | `deploy.sh` phát hiện, tự lùi bản, job đỏ, web vẫn chạy |

Kịch bản 5 là chỗ chứng minh được giá trị của outbox + Kafka — nên giảng kỹ. Cho xem thêm lag của group `billing-service` tăng lên rồi về 0.

## 4. Sản phẩm bàn giao (mục 10 đề cương)

- [x] Source + lịch sử commit trên GitHub
- [x] Sơ đồ kiến trúc, sơ đồ luồng nghiệp vụ, mô tả API (`docs/`, Swagger)
- [x] Dockerfile, Docker Compose, `.env.example` không chứa bí mật
- [x] Workflow CI/CD + liên kết image GHCR
- [x] Cấu hình Prometheus, Grafana, EFK
- [ ] Báo cáo test, kết quả Trivy, minh chứng rollback ([docs/minh-chung/](minh-chung/README.md)): còn thiếu ảnh Grafana, Kibana
- [x] README: cài đặt, triển khai, vận hành, xử lý lỗi
