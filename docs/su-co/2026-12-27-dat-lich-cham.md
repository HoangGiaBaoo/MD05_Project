# Sự cố: lượt đặt lịch đầu tiên mất 13 giây

| | |
|---|---|
| Ngày | 27/12/2026, giờ Việt Nam |
| Ảnh hưởng | Hai lượt đặt lịch đầu tiên sau khi bật giám sát mất hơn 13 giây. Các lượt sau bình thường. Không mất, không trùng lịch hẹn |
| Phát hiện | Chạy `scripts/demo-tai.sh` trên server ngay sau khi bật giám sát. **Không có cảnh báo nào kêu** |
| Khắc phục | PR #24, có trên server lúc 19:08, sau 21 phút |

## Dòng thời gian

| Giờ | Việc |
|---|---|
| 18:33 – 18:44 | Lần đầu bật Prometheus, Grafana, Elasticsearch, Kibana trên server. RAM còn dùng được giảm từ 2,4 GB xuống 1,1 GB, swap từ 0 lên 1,1 GB |
| 18:47:04 | Hai bệnh nhân cùng đặt một khung giờ. Script chờ 10 giây rồi bỏ cuộc |
| 18:47:18 | Database ghi xong: một người đặt được, một người bị chặn vì trùng giờ, đúng quy tắc BR-01 |
| khoảng 18:50 | Truy vết, đo swap theo container, tìm ra nguyên nhân |
| 19:08 | Bản sửa lên server |
| 19:10 | Đo lại: lượt đầu tiên 0,36 giây |
| 19:38 | Đo lại sau 21 phút không ai dùng: lượt đầu tiên 0,21 giây |

## Tìm nguyên nhân thế nào

**1. Kibana, `correlationId : "demo-1798372024-0-b"`** cho thấy chậm ở đâu:

| Giờ | Service | Mất |
|---|---|---|
| 18:47:08.902 | patient-service trả lời | 1,0 giây |
| 18:47:09.368 | doctor-service trả lời | 0,2 giây |
| 18:47:18.277 | appointment-service ghi xong lịch hẹn | **gần 9 giây sau khi có đủ dữ liệu** |

Vậy không phải do service khác hay do mạng. PostgreSQL không ghi lỗi nào ngoài lần chặn trùng giờ.

**2. Đo swap theo container** (`memory.swap.current` trong cgroup) cho thấy vì sao:

| Container | Bị đẩy ra swap |
|---|---|
| 7 service, gateway, Kafka, PostgreSQL | khoảng 900 MB |
| Grafana | 75 MB |
| Elasticsearch, Kibana | **0** |

Riêng `appointment-service` đã phải đọc lại khoảng 94 MB từ đĩa.

## Nguyên nhân gốc

Bật giám sát làm tổng nhu cầu bộ nhớ sát mức 6 GB của máy. Linux chọn đẩy ra đĩa phần bộ nhớ ít được dùng gần đây, và lúc đó các service đang rảnh còn Elasticsearch, Kibana
đang khởi động. Kết quả là phần phụ trợ chiếm chỗ của phần chính.

## Đã sửa

Đặt `memswap_limit` bằng `mem_limit` cho mọi container của ứng dụng: chúng không được dùng swap nữa, máy thiếu chỗ thì phần giám sát phải nhường.

| | Trước | Sau |
|---|---|---|
| Lượt đặt đầu tiên từ khi khởi động lại | 13,7 giây | 0,36 giây |
| Lượt đặt đầu tiên sau 21 phút rảnh | không đo | 0,21 giây |
| Swap của ứng dụng | khoảng 900 MB | 0 |
| Swap của phần giám sát | 75 MB | khoảng 290 MB |

Dòng đầu so hai lượt cùng điều kiện, nên khác biệt không phải do chương trình chạy lần đầu.

## Bài học

- Diễn tập trên máy của GitHub không thấy được lỗi này vì máy đó có nhiều RAM hơn. Đo trên server thật vẫn là bước bắt buộc.
- Giới hạn RAM của từng container không nói lên ai được ưu tiên khi cả máy thiếu chỗ. Phải quy định riêng.
- Script bỏ cuộc sau 10 giây nhưng lịch hẹn vẫn được ghi ở giây thứ 13: hết giờ chờ không có nghĩa là thất bại. Vì vậy API đặt lịch cần `Idempotency-Key`, gửi lại
  cùng khóa thì nhận về lịch đã đặt chứ không tạo lịch thứ hai.
- Chưa có cảnh báo nào cho việc trả lời chậm: cả sáu cảnh báo hiện có đều im lặng. Hiện chỉ nhìn thấy trên biểu đồ p95.
- Đổi lại, container ứng dụng vượt giới hạn RAM thì bị khởi động lại chứ không chậm dần. Mỗi service hiện còn cách giới hạn khoảng 60 MB.
