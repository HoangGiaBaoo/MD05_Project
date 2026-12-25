# Tiến độ

Giữ file này ngắn, dưới 4000 ký tự. Cập nhật: 25/12/2026.

| GĐ | Nội dung | Trạng thái |
|---|---|---|
| 0 | Phân tích đề cương, thiết kế, tài liệu | ✅ |
| 1 | Khung Gradle, common-lib, gateway, identity, web đăng nhập + quản lý tài khoản | ✅ trên nhánh `feat/identity-and-web` |
| 2 | CI + image | ⬜ |
| 3 | CD | ⬜ |
| 4 | patient, doctor, appointment + màn hình web | ⬜ |
| 5 | examination, billing, notification + màn hình web | ⬜ |
| 6 | Monitoring + logging | ⬜ |
| 7 | Diễn tập + tài liệu | ⬜ |

## GĐ 1 đã kiểm gì

38 test xanh (31 test chạy với PostgreSQL và Kafka thật hoặc gateway thật). Cả hệ thống chạy bằng container, đi qua giao diện bằng Chrome.
Kafka chết giữa chừng: đăng ký vẫn được, event tự tới khi sống lại. Log không có email, họ tên, token.

## Việc tiếp theo

1. GĐ 2: đưa `ci-cd.yml` vào repo, chỉ gồm `quality`, `integration-test`, `images`; rồi bật branch protection.
2. Trước GĐ 3 trên VPS: mở rộng phân vùng đĩa lên 40 GB, dừng QLTT (`03-devops.md` §9).

## Đang chờ

- Hạn nộp và ngày bảo vệ.
- Còn thiếu của GĐ 1: collection Postman cho `auth`, `users` (đã có test tự động tương đương trong `IdentityApiIT`).
