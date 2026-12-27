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
| 6 | Monitoring + logging | ✅ PR #17 đến #20, #22, #24: đang chạy trên server |
| 7 | Diễn tập + tài liệu | 🔶 |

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

## GĐ 6 đã kiểm gì

- `rehearsal.yml` dựng cả hệ thống và stack giám sát trên máy sạch: giết `billing-service` thì khoảng một phút rưỡi sau có cảnh báo (85 và 94 giây), bật lại thì có tin khôi phục.
- Một mã tìm ra đủ log của một lượt đặt lịch: web, gateway, appointment, patient, doctor, notification.
- Diễn tập bắt được hai lỗi: Kibana cần heap 700 MB (thiết kế ghi 450); bộ đếm đặt lịch bỏ sót các lượt đầu sau mỗi lần triển khai (PR #22).
- Triển khai thay lần lượt từng service: mỗi chức năng gián đoạn 33–41 giây, trước là 154 giây.
- Workflow Rollback chạy thật trên GitHub: lùi rồi tiến lại, mỗi chiều chưa tới 4 phút.

## GĐ 7 đang ở đâu

- **Lần 1: đủ sáu kịch bản chạy đúng trên server thật**, ngày 27/12/2026. Số liệu, ảnh: `minh-chung/README.md`.
- Bản hỏng đi qua cả pipeline (PR #23): server tự lùi, không ai can thiệp. Đã gỡ ở PR #25.
- Báo cáo sự cố thật: lượt đặt đầu tiên mất 13 giây vì service bị đẩy ra swap (`su-co/`), sửa ở PR #24.

## Việc tiếp theo

1. Chụp ảnh Grafana, Kibana vào `minh-chung/`.
2. Lần 2: đi trọn sáu kịch bản liền một mạch, vừa làm vừa nói như lúc bảo vệ.
3. Luyện vấn đáp (`/van-dap`).
4. **Không merge PR #3.**

## Đang chờ

- Hạn nộp và ngày bảo vệ.
