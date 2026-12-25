# Yêu cầu đề tài và các quyết định

Nguồn chính: `01_Hospital_Management.docx` — *Đề cương Project DevOps: Hệ thống quản lý bệnh viện*. Khi file này
mâu thuẫn với đề cương thì **đề cương thắng**.

Đây là đề tài **DevOps**: ứng dụng ở mức mô phỏng, dữ liệu giả lập, **không dùng hồ sơ sức khỏe thật**. Phần được
chấm nhiều nhất là quy trình từ mã nguồn → kiểm thử → đóng gói → phát hành → giám sát → xử lý sự cố.

## 1. Bắt buộc theo đề cương

| Mục | Nội dung | Tài liệu của ta |
|---|---|---|
| 3 | 6 microservice: Patient, Doctor, Appointment, Examination, Billing, Notification | `02-kien-truc.md` §2 |
| 4 | Luồng chính: tìm bác sĩ + khung giờ trống → đặt lịch → ghi kết quả khám → hóa đơn + thông báo | `01-nghiep-vu.md` §3 |
| 5 | Gateway; mỗi service một database; REST đồng bộ + broker bất đồng bộ; Actuator; log có Correlation ID; tách cấu hình theo môi trường | `02-kien-truc.md` |
| 7.1–7.7 | Source control, CI, CD, container, monitoring, logging, kiểm thử và độ tin cậy | `03-devops.md` |
| 8 | 6 kịch bản demo | `04-ke-hoach.md` §3 |
| 9 | 6 rủi ro kỹ thuật phải xử lý | bảng §3 dưới đây |
| 10 | Sản phẩm bàn giao | `04-ke-hoach.md` §4 |

## 2. Thang điểm (100) — dùng để xếp ưu tiên

| Hạng mục | Điểm | Minh chứng |
|---|---|---|
| Phân tích và kiến trúc Microservices | 10 | Phân tách service, sơ đồ, ranh giới dữ liệu, luồng giao tiếp |
| Chức năng ứng dụng | 10 | Use case chính chạy đúng, xử lý lỗi nghiệp vụ |
| Docker và Docker Compose | 10 | Dockerfile, network, volume, healthcheck |
| CI Pipeline | 10 | Build, test, quality check, build image tự động |
| **CD và triển khai** | **15** | Push GHCR, deploy tự động, smoke test, rollback |
| Monitoring | 10 | Metrics thực, dashboard có ý nghĩa, cảnh báo |
| Logging | 10 | Log tập trung, chuẩn hóa, truy vết Correlation ID |
| Testing, Security, Resilience | 10 | Kiểm thử, quét image, xử lý lỗi và phục hồi |
| Tài liệu | 5 | README, sơ đồ, hướng dẫn tái triển khai |
| Demo và bảo vệ | 10 | Minh chứng thực tế, giải thích được quyết định |

Chức năng ứng dụng chỉ 10 điểm ⇒ **làm gọn nghiệp vụ, dồn sức cho DevOps**. Không thêm chức năng ngoài đề cương.

## 3. Rủi ro đề cương nêu (mục 9) và cách xử lý

| Rủi ro | Xử lý | Chứng minh bằng |
|---|---|---|
| Đặt trùng lịch khám | Partial unique index trong PostgreSQL trên (bác sĩ, giờ bắt đầu) của lịch còn hiệu lực | `ConcurrentBookingIT` |
| Phân quyền sai làm lộ dữ liệu | Hai lớp: vai trò ở controller, sở hữu ở service; không phải của mình ⇒ 404 | Postman ma trận quyền |
| Đổi lịch cần đồng bộ thông báo | Transactional outbox: đổi lịch và event ghi cùng một transaction | IT đổi lịch → có thông báo |
| Secret sai cách, thông tin nhạy cảm vào log | `.env` trên server, GitHub Secrets; log chỉ ghi ID | Hook, Trivy secret scan, soát log |
| CI/CD không kiểm tra sau triển khai | `deploy.sh` chờ health → chạy `smoke-test.sh` → hỏng thì tự rollback | Kịch bản demo 6 |
| Dashboard chỉ có dữ liệu mẫu | Dashboard đọc từ Prometheus đang scrape service thật | Kịch bản demo 3 |

## 4. Quyết định của ta (đề cương để mở hoặc cho chọn)

| # | Quyết định | Lý do |
|---|---|---|
| QĐ1 | **PostgreSQL**, một container, **mỗi service một database và một user riêng** | Đúng đề cương. Tách user để service này không đọc được DB service kia, kể cả khi cấu hình nhầm |
| QĐ2 | **Gradle** multi-project (Groovy DSL), Java 21 | Đề cương ghi Gradle |
| QĐ3 | **Monorepo** | Một người làm; một PR sửa được cả nơi phát và nơi nhận event; một commit SHA là một phiên bản của cả hệ thống nên rollback đơn giản |
| QĐ4 | **Kafka** (KRaft một node, không ZooKeeper) cho event | Đề cương cho chọn RabbitMQ hoặc Kafka. Kafka giữ event nhiều ngày: service mới hoặc vừa sống lại đọc tiếp từ chỗ dở; event của cùng một lịch hẹn luôn tới đúng thứ tự. Đánh đổi: tốn RAM hơn RabbitMQ |
| QĐ5 | **Spring Cloud Gateway** là cửa vào của API; Nginx chỉ phục vụ file web và chuyển `/api` vào gateway | JWT, Correlation ID và định tuyến theo service nằm ở một chỗ có test, không nằm trong file cấu hình Nginx |
| QĐ6 | Thêm **identity-service** (đăng nhập, cấp JWT) ngoài 6 service của đề cương | Đề cương yêu cầu phân quyền đúng nhưng không giao việc cấp token cho service nào |
| QĐ7 | **Không** Eureka, **không** Config Server | Docker Compose đã có DNS theo tên service, cấu hình đi qua biến môi trường. Bớt 2 JVM và 2 điểm chết |
| QĐ8 | Bốn vai trò: `PATIENT`, `DOCTOR`, `RECEPTIONIST`, `ADMIN` | Đề cương không liệt kê vai trò; đây là số tối thiểu đủ cho luồng mục 4 |
| QĐ9 | **Có giao diện web** (React + Vite) cho cả bốn vai trò, làm dần theo từng service | Demo luồng nghiệp vụ dễ theo dõi. Giữ đơn giản: thang điểm không có mục giao diện |
| QĐ10 | Cảnh báo bằng Prometheus rules + Alertmanager | Quy tắc cảnh báo nằm trong git, soát được qua PR |

## 5. Ngoài phạm vi

Kubernetes, tracing (OpenTelemetry), GitOps, load test, ký image là phần mở rộng ở mục 12 đề cương — chỉ làm khi
mọi mục bắt buộc đã xong. Không làm: thanh toán thật, bảo hiểm, đơn thuốc, kho dược, nội trú, gửi email/SMS thật.

## 6. Điểm cần xác nhận với giảng viên

| # | Câu hỏi | Mặc định đang dùng |
|---|---|---|
| 1 | Hạn nộp và ngày bảo vệ? | Chưa có, đang chia theo giai đoạn |

Đã chốt ngày 25/12/2026: đồ án **cá nhân** (tự soát rồi merge khi CI xanh) · có identity-service · có giao diện web · dùng Kafka.
