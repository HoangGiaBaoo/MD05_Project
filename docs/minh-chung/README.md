# Minh chứng

Số liệu lấy từ lượt CI/CD của commit [`d22973b`](https://github.com/HoangGiaBaoo/MD05_Project/actions/runs/52104821134) trên `main` và từ server thật, ngày 27/12/2026.
Giờ ghi trong bảng là giờ Việt Nam.

## Sáu kịch bản demo

| # | Kịch bản | Kết quả | Xem lại |
|---|---|---|---|
| 1 | CI chặn thay đổi lỗi | [PR #3](https://github.com/HoangGiaBaoo/MD05_Project/pull/3) làm sai phần khóa tài khoản: `quality`, `integration-test`, `ci-ok` đều đỏ, không build image | [ảnh](kb1-ci-chan-loi.png) |
| 2 | Merge → image → server | 12 phút 57 giây từ lúc merge tới lúc bản mới chạy trên server và qua smoke test | [ảnh](kb2-ci-cd-main.png) |
| 3 | Metrics thay đổi | `scripts/demo-tai.sh`: 5 khung giờ, khung nào cũng đúng một người đặt được (201), một người bị chặn (409) | Grafana › Tổng quan |
| 4 | Truy vết Correlation ID | Một mã ra log của web, gateway, appointment, patient, doctor, notification | Kibana › *Truy vết một request* |
| 5 | Service chết | Bảng dưới | [ảnh Discord](kb5-canh-bao-discord.png), `scripts/demo-su-co.sh` |
| 6 | Rollback | Lùi một bản 3 phút 48 giây, [tiến lại](https://github.com/HoangGiaBaoo/MD05_Project/actions/runs/52095677510) 3 phút 58 giây. Tự lùi khi bản mới hỏng: `03-devops.md` §5 | [ảnh](kb6-rollback.png) |

### Kịch bản 5: `billing-service` chết lúc bác sĩ ghi kết quả khám

| Giờ | Từ lúc tắt | Việc |
|---|---|---|
| 19:11:32 | 0 giây | Tắt `billing-service`. Xem hóa đơn trả về 503 |
| 19:11:33 | 1 giây | Bác sĩ ghi kết quả khám: **201**. Lịch hẹn chuyển sang đã khám, bệnh nhân có thông báo |
| 19:12:49 | 77 giây | Discord nhận cảnh báo `ServiceDown` |
| 19:12:50 | 78 giây | Bật lại `billing-service` |
| 19:13:17 | 105 giây | Hóa đơn tự được lập: 150.000 + 2 × 80.000 = **310.000** |
| 19:13:50 | 138 giây | Discord nhận tin đã khôi phục |

Trên Kibana, mã `su-co-1798373490` nối cả chuỗi này, từ request của bác sĩ tới hóa đơn lập sau đó gần hai phút: mã đi theo event qua outbox và Kafka.

## Test và quét lỗ hổng

| | Kết quả |
|---|---|
| Unit test | 57 test, 0 lỗi, 0 bỏ qua |
| Integration test (PostgreSQL và Kafka thật) | 163 test, 0 lỗi, 0 bỏ qua |
| Trivy, 9 image | 0 lỗ hổng HIGH hoặc CRITICAL đã có bản vá |

Báo cáo đầy đủ nằm ở mục *Artifacts* của lượt chạy trên, GitHub giữ 90 ngày. Image: [GHCR](https://github.com/HoangGiaBaoo?tab=packages&repo_name=MD05_Project).

## Báo cáo sự cố

[27/12/2026: lượt đặt lịch đầu tiên mất 13 giây](../su-co/2026-12-27-dat-lich-cham.md)
