# Tiến độ

Giữ file này ngắn, dưới 4000 ký tự. Cập nhật: 27/12/2026.

| GĐ | Nội dung | Trạng thái |
|---|---|---|
| 0 | Phân tích đề cương, thiết kế, tài liệu | ✅ |
| 1 | Khung Gradle, common-lib, gateway, identity, web đăng nhập + quản lý tài khoản | ✅ PR #1, đã merge |
| 2 | CI + image | ✅ PR #2, một lượt CI khoảng 5 phút |
| 3 | CD | ✅ PR #4: merge là tự triển khai (job `deploy` 91 giây); đã diễn tập tự lùi bản trên server |
| 4 | patient, doctor, appointment + màn hình web | ✅ PR #5, #6, #7, #9 |
| 5 | examination, billing, notification + màn hình web | ⬜ |
| 6 | Monitoring + logging | ⬜ |
| 7 | Diễn tập + tài liệu | ⬜ |

## GĐ 1 đã kiểm gì

38 test xanh (31 test chạy với PostgreSQL và Kafka thật hoặc gateway thật). Cả hệ thống chạy bằng container, đi qua giao diện bằng Chrome.
Kafka chết giữa chừng: đăng ký vẫn được, event tự tới khi sống lại. Log không có email, họ tên, token.

## GĐ 4 đã kiểm gì

- `ConcurrentBookingIT`: 20 người tranh một khung giờ, đúng 1 người được. Bỏ `unique` hoặc `where` của index thì test đỏ.
- Trên server, qua API công khai: đăng ký, tìm bác sĩ, hai người đặt cùng lúc (một người được), đổi giờ, hủy. Chưa thử bước lễ tân xác nhận.
- Năm service chạy cùng lúc trên máy: đi hết bước 1–4 bằng Chrome, gồm hủy ca làm việc kéo theo hủy lịch hẹn qua Kafka.
- Postman: 143 request, gồm ma trận 401/403/404 của mọi endpoint. Log không có họ tên, SĐT, email.

## Việc tiếp theo

1. GĐ 5: examination, billing, notification. appointment còn thiếu nghe `examination.completed` và `GET /internal/appointments/{id}`.
2. Thử workflow Rollback thật trên GitHub, làm được từ khi có hai bản triển khai trở lên.
3. Mở rộng phân vùng đĩa VPS lên 40 GB (`03-devops.md` §9), xong trước GĐ 6. Cần mật khẩu sudo nên phải tự làm.
4. Chụp ảnh PR #3 (`demo/failing-test`, bị `ci-ok` chặn) làm minh chứng kịch bản 1. **Không merge.**

## Đang chờ

- Hạn nộp và ngày bảo vệ.
