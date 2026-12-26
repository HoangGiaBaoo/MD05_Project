# Tiến độ

Giữ file này ngắn, dưới 4000 ký tự. Cập nhật: 26/12/2026.

| GĐ | Nội dung | Trạng thái |
|---|---|---|
| 0 | Phân tích đề cương, thiết kế, tài liệu | ✅ |
| 1 | Khung Gradle, common-lib, gateway, identity, web đăng nhập + quản lý tài khoản | ✅ PR #1, đã merge |
| 2 | CI + image | 🔄 viết xong ở `ci/pipeline`, chưa chạy trên GitHub |
| 3 | CD | ⬜ |
| 4 | patient, doctor, appointment + màn hình web | ⬜ |
| 5 | examination, billing, notification + màn hình web | ⬜ |
| 6 | Monitoring + logging | ⬜ |
| 7 | Diễn tập + tài liệu | ⬜ |

## GĐ 1 đã kiểm gì

38 test xanh (31 test chạy với PostgreSQL và Kafka thật hoặc gateway thật). Cả hệ thống chạy bằng container, đi qua giao diện bằng Chrome.
Kafka chết giữa chừng: đăng ký vẫn được, event tự tới khi sống lại. Log không có email, họ tên, token.

## Việc tiếp theo

1. GĐ 2: mở PR `ci/pipeline`, chờ CI xanh, merge, xem image trên GHCR; bật branch protection (`quality`, `integration-test`,
   `images (web)`, `images (api-gateway)`, `images (identity-service)`); thử `demo/failing-test` để lấy ảnh PR bị chặn.
2. Trước GĐ 3 trên VPS: mở rộng phân vùng đĩa lên 40 GB (`03-devops.md` §9). QLTT, torano và hai nginx bài tập đã dừng 26/12/2026,
   cổng 80 đang trống.

## Đang chờ

- Hạn nộp và ngày bảo vệ.
- Còn thiếu của GĐ 1: collection Postman cho `auth`, `users` (đã có test tự động tương đương trong `IdentityApiIT`).
