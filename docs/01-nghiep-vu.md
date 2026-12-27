# Nghiệp vụ

Đề cương chỉ mô tả luồng ở mức khái quát (mục 3, 4). Các quy tắc chi tiết dưới đây là **thiết kế của ta** để luồng đó
chạy được và kiểm thử được; mã `BR-xx` dùng trong comment, test, commit.

## 1. Vai trò

| Vai trò | Được làm gì |
|---|---|
| `PATIENT` | Tự đăng ký; sửa hồ sơ hành chính của mình; tìm bác sĩ, đặt / đổi / hủy lịch của mình; xem kết quả khám, hóa đơn, thông báo của mình; thanh toán mô phỏng |
| `DOCTOR` | Xem lịch làm việc và lịch hẹn của mình; ghi kết quả khám cho lịch hẹn của mình; đánh dấu không đến |
| `RECEPTIONIST` | Tạo hồ sơ bệnh nhân tại quầy; đặt / đổi / hủy / xác nhận lịch cho mọi bệnh nhân; xem hóa đơn, thu tiền mô phỏng. **Không** xem được kết quả khám |
| `ADMIN` | Quản lý tài khoản, bác sĩ, chuyên khoa, ca làm việc, bảng giá. **Không** xem được kết quả khám |

## 2. Thuật ngữ

| Tiếng Việt | Trong code | Nghĩa |
|---|---|---|
| Chuyên khoa | `Specialty` | Nội, Nhi, Da liễu… |
| Ca làm việc | `WorkShift` | Bác sĩ X, ngày D, từ giờ A đến giờ B, mỗi lượt N phút |
| Khung giờ | slot | Một lượt khám trong ca. **Không lưu bảng riêng**: tính từ ca làm việc |
| Lịch hẹn | `Appointment` | Một bệnh nhân giữ một khung giờ |
| Kết quả khám | `Examination` | Triệu chứng, chẩn đoán, kết luận, dịch vụ đã thực hiện — đều giả lập |
| Hóa đơn | `Invoice` | Tạo tự động sau khi khám xong |

## 3. Luồng chính

```mermaid
sequenceDiagram
    actor BN as Bệnh nhân
    actor LT as Lễ tân
    actor BS as Bác sĩ
    participant D as doctor-service
    participant A as appointment-service
    participant E as examination-service
    participant B as billing-service
    participant N as notification-service

    BN->>D: (1) tìm bác sĩ theo chuyên khoa
    BN->>A: (2) xem khung giờ trống
    A->>D: ca làm việc trong ngày
    BN->>A: (3) đặt lịch, kèm Idempotency-Key
    A->>D: khung giờ này có thật không
    Note over A: lịch hẹn PENDING và event<br/>ghi trong một transaction
    A--)N: appointment.booked
    LT->>A: (4) xác nhận
    Note over A: CONFIRMED
    A--)N: appointment.confirmed
    BS->>E: (5) ghi kết quả khám
    E->>A: lịch CONFIRMED, đúng bác sĩ? giữ lại
    par examination.completed
        E--)A: COMPLETED
    and
        E--)B: lập hóa đơn UNPAID
    and
        E--)N: báo có kết quả
    end
    B--)N: invoice.created
    BN->>B: (6) thanh toán mô phỏng, kèm Idempotency-Key
    Note over B: PAID. Lễ tân cũng thu được tại quầy
    B--)N: invoice.paid
```

Mũi tên liền là gọi REST và chờ trả lời, mũi tên đứt là event qua Kafka. Mọi lời gọi của người dùng đều đi qua gateway.
Hình lược bớt các lời gọi chỉ để lấy họ tên (`02-kien-truc.md` §4).

## 4. Máy trạng thái

**Lịch hẹn** (`AppointmentStatus`) — trạng thái *còn hiệu lực* (đang giữ khung giờ): `PENDING`, `CONFIRMED`, `COMPLETED`.

```mermaid
stateDiagram-v2
    [*] --> PENDING: đặt lịch
    PENDING --> CONFIRMED: xác nhận
    CONFIRMED --> PENDING: đổi giờ
    PENDING --> CANCELLED: hủy
    CONFIRMED --> CANCELLED: hủy
    CONFIRMED --> COMPLETED: khám xong
    CONFIRMED --> NO_SHOW: không đến
    COMPLETED --> [*]
    CANCELLED --> [*]
    NO_SHOW --> [*]
```

Đổi giờ một lịch đang `PENDING` thì vẫn là `PENDING`.

| Từ → Đến | Ai | Điều kiện | Event |
|---|---|---|---|
| (mới) → `PENDING` | PATIENT, RECEPTIONIST | BR-01…BR-05 | `appointment.booked` |
| `PENDING` → `CONFIRMED` | RECEPTIONIST | chưa tới giờ khám | `appointment.confirmed` |
| `PENDING`/`CONFIRMED` → `PENDING` (đổi giờ) | PATIENT chủ lịch, RECEPTIONIST | BR-01…BR-06, khung giờ mới khác khung cũ | `appointment.rescheduled` |
| `PENDING`/`CONFIRMED` → `CANCELLED` | PATIENT chủ lịch, RECEPTIONIST; hệ thống khi ca bị hủy | BR-06 (với PATIENT), có lý do | `appointment.cancelled` |
| `CONFIRMED` → `COMPLETED` | hệ thống, khi nhận `examination.completed` | — | — |
| `CONFIRMED` → `NO_SHOW` | DOCTOR của lịch, RECEPTIONIST | đã qua giờ khám | — |

`COMPLETED`, `CANCELLED`, `NO_SHOW` là trạng thái cuối.

Bác sĩ vừa gửi kết quả khám thì lịch bị giữ lại ngay (`examination_started_at`): vẫn là `CONFIRMED` nhưng chỉ còn đi tới `COMPLETED`. Không có bước này thì
trong lúc event `examination.completed` chưa tới, lễ tân vẫn hủy được một lịch đã có kết quả khám và hóa đơn.

**Hóa đơn**: `UNPAID` → `PAID` (thanh toán) · `UNPAID` → `VOID` (ADMIN hủy, có lý do). `PAID` là cuối.

**Ca làm việc**: `OPEN` → `CANCELLED` (ADMIN, chỉ khi ca chưa bắt đầu: ca đang diễn ra có thể đã khám xong vài người) — phát `doctor.shift-cancelled`, appointment-service hủy các lịch
`PENDING`/`CONFIRMED` trong ca và báo từng bệnh nhân. Event tới muộn khi ca đã được mở lại thì không đụng tới lịch giữ chỗ sau lúc hủy ca.

**Kết quả khám**: chỉ có một lần ghi, không sửa.

## 5. Quy tắc nghiệp vụ

| Mã | Quy tắc | Chặn ở đâu | Mã lỗi |
|---|---|---|---|
| BR-01 | Một bác sĩ, một giờ bắt đầu: tối đa **một** lịch còn hiệu lực | **Partial unique index** | `SLOT_ALREADY_BOOKED` 409 |
| BR-02 | Một bệnh nhân không có hai lịch còn hiệu lực cùng giờ bắt đầu | Partial unique index | `PATIENT_TIME_CONFLICT` 409 |
| BR-03 | Khung giờ phải nằm trong ca `OPEN` của bác sĩ và đúng nhịp chia của ca | doctor-service trả lời qua `/internal` | `SLOT_NOT_AVAILABLE` 409 |
| BR-04 | Không đặt giờ trong quá khứ; đặt trước tối đa 30 ngày | service, số ngày đọc từ cấu hình | `VALIDATION_ERROR` 400 |
| BR-05 | Gửi lại cùng `Idempotency-Key` + cùng nội dung ⇒ trả đúng kết quả cũ; khác nội dung ⇒ lỗi | bảng `idempotency_keys` | `IDEMPOTENCY_KEY_REUSED` 409 |
| BR-06 | Bệnh nhân tự đổi / hủy phải trước giờ khám ít nhất 2 giờ; lễ tân không bị giới hạn này | service, số giờ đọc từ cấu hình | `TOO_LATE_TO_CHANGE` 409 |
| BR-07 | Chỉ bác sĩ của lịch hẹn ghi kết quả, và lịch phải `CONFIRMED` | examination-service hỏi appointment-service | `INVALID_STATE` 409 / 404 |
| BR-08 | Một lịch hẹn có tối đa một kết quả khám | unique `appointment_id` | `INVALID_STATE` 409 |
| BR-09 | Một kết quả khám có tối đa một hóa đơn, dù event giao lại nhiều lần | unique `examination_id` + inbox | — |
| BR-10 | Hóa đơn lưu **đơn giá tại thời điểm lập**; đổi bảng giá không đổi hóa đơn cũ | billing-service chép giá vào `invoice_items` | — |
| BR-11 | Số tiền do server tính từ bảng giá; client không gửi số tiền | DTO không có trường số tiền | — |
| BR-12 | Kết quả khám chỉ bệnh nhân đó và bác sĩ đã khám xem được | examination-service | `RESOURCE_NOT_FOUND` 404 |
| BR-13 | Event và thông báo **không chứa** triệu chứng, chẩn đoán, kết luận | payload chỉ có ID, giờ hẹn, mã dịch vụ | — |

Đổi giờ là **cập nhật một dòng trong một transaction**: khung cũ được nhả và khung mới được giữ cùng lúc. Không làm
kiểu "hủy rồi đặt lại" — giữa hai bước người khác có thể lấy mất cả hai.

### Giới hạn đã biết

Ca bị hủy đúng lúc có người đang đặt: appointment-service có thể kiểm khung giờ *trước* khi ca bị hủy rồi ghi lịch
*sau* khi đã xử lý event hủy ca, để lại một lịch trong ca đã hủy. Xác suất rất nhỏ ở quy mô demo; lễ tân thấy khi xác
nhận vì bước xác nhận kiểm lại khung giờ với doctor-service. Chấp nhận, không thêm khóa phân tán.

## 6. Tiền

`BigDecimal`, VND. Bảng giá `service_prices(code, name, unit_price)` thuộc billing-service, ví dụ giả lập:
`CONSULTATION` 150.000 · `BLOOD_TEST` 80.000 · `XRAY` 120.000.

Ví dụ tính tay dùng cho test: khám + 2 xét nghiệm máu = 150.000 + 2 × 80.000 = **310.000**.
Mọi hóa đơn luôn có đúng một dòng `CONSULTATION`, kể cả khi bác sĩ không ghi dịch vụ nào.

## 7. Mã lỗi

Thân lỗi: `{ "code", "message", "errors", "correlationId" }`. `message` tiếng Việt, đủ để hiển thị, **không** chứa mã
`BR-xx` hay chi tiết nội bộ.

| Mã | HTTP | Khi nào |
|---|---|---|
| `VALIDATION_ERROR` | 400 | Sai dữ liệu nhập, kèm `errors[]` theo trường |
| `UNAUTHORIZED` | 401 | Thiếu / sai / hết hạn token; sai tên đăng nhập hoặc mật khẩu |
| `ACCESS_DENIED` | 403 | Sai **vai trò** |
| `RESOURCE_NOT_FOUND` | 404 | Không tồn tại, **hoặc không phải của mình** (không tiết lộ là có tồn tại) |
| `DUPLICATE_RESOURCE` | 409 | Trùng email, mã chuyên khoa… |
| `SLOT_ALREADY_BOOKED`, `PATIENT_TIME_CONFLICT`, `SLOT_NOT_AVAILABLE`, `TOO_LATE_TO_CHANGE` | 409 | BR-01, 02, 03, 06 |
| `INVALID_STATE` | 409 | Trạng thái hiện tại không cho phép thao tác |
| `IDEMPOTENCY_KEY_REUSED` | 409 | BR-05 |
| `DEPENDENCY_UNAVAILABLE` | 503 | Service phụ thuộc không trả lời (hết retry / circuit breaker mở) |
| `INTERNAL_ERROR` | 500 | Lỗi không lường trước; chi tiết chỉ nằm trong log |

## 8. Thông báo

notification-service lưu vào bảng `notifications` và "gửi" bằng cách ghi một dòng log (chỉ ID, không nội dung).

| Event | Người nhận | Nội dung |
|---|---|---|
| `appointment.booked` | bệnh nhân, bác sĩ | Đã nhận yêu cầu đặt lịch lúc … |
| `appointment.confirmed` | bệnh nhân | Lịch khám … đã được xác nhận |
| `appointment.rescheduled` | bệnh nhân, bác sĩ | Lịch khám đổi từ … sang … |
| `appointment.cancelled` | bệnh nhân, bác sĩ | Lịch khám … đã hủy |
| `examination.completed` | bệnh nhân | Đã có kết quả khám, đăng nhập để xem |
| `invoice.created`, `invoice.paid` | bệnh nhân | Có hóa đơn mới / đã thanh toán |

Mỗi (event, người nhận) tối đa một thông báo.

## 9. Dữ liệu giả lập

Seed chỉ dùng tên và số điện thoại bịa rõ ràng (`Bệnh nhân Demo 01`, `0900000001`, `patient01@example.com`).
Không nhập thông tin người thật, kể cả của chính mình.
