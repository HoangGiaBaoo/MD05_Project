# Tiến độ

Giữ file này ngắn, dưới 4000 ký tự. Cập nhật: 27/12/2026.

| GĐ | Nội dung | Trạng thái |
|---|---|---|
| 0 | Phân tích đề cương, thiết kế, tài liệu | ✅ |
| 1 | Khung Gradle, common-lib, gateway, identity, web đăng nhập + quản lý tài khoản | ✅ PR #1, đã merge |
| 2 | CI + image | ✅ PR #2, một lượt CI khoảng 5 phút |
| 3 | CD | ✅ PR #4: merge là tự triển khai (job `deploy` 91 giây); đã diễn tập tự lùi bản trên server |
| 4 | patient, doctor, appointment + màn hình web | ✅ PR #5, #6, #7, #9 |
| 5 | examination, billing, notification + màn hình web | ✅ PR #12 đến #16 |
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

## GĐ 5 đã kiểm gì

- Luồng đủ 6 bước chạy trên máy bằng Chrome: đặt lịch, xác nhận, ghi kết quả, hóa đơn tự lập, thanh toán, thông báo.
- `DuplicateEventIT`: giao lặp event, hoặc hai event khác nhau cho một lần khám, vẫn một hóa đơn. Bỏ lớp chặn thì test đỏ.
- 10 lượt trả tiền cùng lúc từ bệnh nhân và lễ tân: một lần thu. Bác sĩ ghi kết quả cùng lúc lễ tân hủy lịch: chỉ một bên được.
- Tắt billing-service rồi ghi kết quả: vẫn được; bật lại thì hóa đơn tự xuất hiện (kịch bản demo 5).
- Event không xử lý được nằm trong dead letter: `resend-dead-letters.sh` gửi lại, ra đúng một hóa đơn, chạy lần hai không gửi trùng.
- CI bắt được deadlock khi 8 người thêm ca cho một bác sĩ cùng lúc (lỗi có từ GĐ 4, sửa ở PR #13).
- Mạng chậm, rớt mạng giữa lúc gửi: hộp thoại không đóng được khi đang gửi, lỗi về muộn vẫn hiện, chữ đã gõ còn nguyên.
- Postman: khoảng 200 request. Log của bảy service không có họ tên, SĐT, email, nội dung khám.

## Việc tiếp theo

1. GĐ 6: Prometheus, Grafana, Alertmanager, EFK. Phải mở rộng đĩa VPS trước (mục 4).
2. Triển khai làm gián đoạn 154 giây vì bảy service khởi động cùng lúc (`03-devops.md` §5). Nên đổi `deploy.sh` sang thay lần lượt.
3. Thử workflow Rollback thật trên GitHub, làm được từ khi có hai bản triển khai trở lên.
4. Mở rộng phân vùng đĩa VPS lên 40 GB (`03-devops.md` §9), xong trước GĐ 6. Cần mật khẩu sudo nên phải tự làm.
5. Chụp ảnh PR #3 (`demo/failing-test`, bị `ci-ok` chặn) làm minh chứng kịch bản 1. **Không merge.**

## Đang chờ

- Hạn nộp và ngày bảo vệ.
