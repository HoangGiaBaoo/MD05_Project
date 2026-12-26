# Tiến độ

Giữ file này ngắn, dưới 4000 ký tự. Cập nhật: 26/12/2026.

| GĐ | Nội dung | Trạng thái |
|---|---|---|
| 0 | Phân tích đề cương, thiết kế, tài liệu | ✅ |
| 1 | Khung Gradle, common-lib, gateway, identity, web đăng nhập + quản lý tài khoản | ✅ PR #1, đã merge |
| 2 | CI + image | ✅ PR #2, một lượt CI khoảng 5 phút |
| 3 | CD | 🔄 đã chạy và diễn tập rollback trên server; job `deploy` chưa chạy trên GitHub |
| 4 | patient, doctor, appointment + màn hình web | ⬜ |
| 5 | examination, billing, notification + màn hình web | ⬜ |
| 6 | Monitoring + logging | ⬜ |
| 7 | Diễn tập + tài liệu | ⬜ |

## GĐ 1 đã kiểm gì

38 test xanh (31 test chạy với PostgreSQL và Kafka thật hoặc gateway thật). Cả hệ thống chạy bằng container, đi qua giao diện bằng Chrome.
Kafka chết giữa chừng: đăng ký vẫn được, event tự tới khi sống lại. Log không có email, họ tên, token.

## Việc tiếp theo

1. Chốt GĐ 3: merge `ci/deploy`, xem job `deploy` tự triển khai, thử workflow Rollback.
2. Mở rộng phân vùng đĩa VPS lên 40 GB (`03-devops.md` §9), xong trước GĐ 6. Cần mật khẩu sudo nên phải tự làm.
3. Chụp ảnh PR #3 (`demo/failing-test`, bị `ci-ok` chặn) làm minh chứng kịch bản 1. **Không merge.**
4. GĐ 4: patient, doctor, appointment.

## Đang chờ

- Hạn nộp và ngày bảo vệ.
- Còn thiếu của GĐ 1: collection Postman cho `auth`, `users` (đã có test tự động tương đương trong `IdentityApiIT`).
