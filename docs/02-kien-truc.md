# Kiến trúc

Tham khảo cách chia module, `common-lib`, outbox và `/internal/**` từ project Ride_Hailing_Logistics; đã lược bớt cho
đúng quy mô đề cương (không Eureka, không Config Server, không Redis — lý do ở `00-yeu-cau.md` §4).

## 1. Sơ đồ

```mermaid
flowchart TB
    user([Trình duyệt / Postman]) -->|":80"| web["web (Nginx)<br/>file tĩnh của React"]
    web -->|"/api/**"| gw["api-gateway<br/>định tuyến, kiểm JWT,<br/>gắn X-Correlation-Id"]
    gw --> identity[identity-service] --> identity_db[(identity_db)]
    gw --> patient[patient-service] --> patient_db[(patient_db)]
    gw --> doctor[doctor-service] --> doctor_db[(doctor_db)]
    gw --> appointment[appointment-service] --> appointment_db[(appointment_db)]
    gw --> examination[examination-service] --> examination_db[(examination_db)]
    gw --> billing[billing-service] --> billing_db[(billing_db)]
    gw --> notification[notification-service] --> notification_db[(notification_db)]
```

Bảy database nằm trong một PostgreSQL, mỗi cái một user: service nào chỉ vào được database của mình.

Service gọi nhau bằng REST khi cần câu trả lời ngay (§4):

```mermaid
flowchart LR
    examination[examination-service] -->|"lịch đã xác nhận chưa? giữ lại"| appointment[appointment-service]
    billing[billing-service] -->|"họ tên, giờ khám"| appointment
    appointment -->|"khung giờ của ca"| doctor[doctor-service]
    appointment -->|"có hồ sơ chưa, họ tên"| patient[patient-service]
    patient -->|"họ tên lúc đăng ký"| identity[identity-service]
```

và báo tin cho nhau bằng event qua Kafka khi không cần chờ (§5):

```mermaid
flowchart LR
    identity[identity-service] -.->|user.patient-registered| patient[patient-service]
    doctor[doctor-service] -.->|doctor.shift-cancelled| appointment[appointment-service]
    examination[examination-service] -.->|examination.completed| appointment
    examination -.->|examination.completed| billing[billing-service]
    examination -.->|examination.completed| notification[notification-service]
    appointment -.->|"appointment.*"| notification
    billing -.->|"invoice.*"| notification
```

Giám sát và log:

```mermaid
flowchart LR
    svc["gateway và 7 service"] -->|"/actuator/prometheus"| prom[Prometheus]
    exp["node-exporter<br/>kafka-exporter"] --> prom
    prom --> grafana[Grafana]
    prom --> am[Alertmanager] --> discord([Discord])
    all["stdout JSON của mọi container"] --> fb[Fluent Bit] --> es[(Elasticsearch)] --> kibana[Kibana]
```

## 2. Module Gradle và service

```
hospital-management/                (gốc repo = MD05_Project)
├── settings.gradle  build.gradle   cấu hình chung: Java 21, BOM, test, chất lượng code
├── common-lib/                     thư viện dùng chung, KHÔNG chạy độc lập
├── web/                  :5173 dev React + Vite; image Nginx. Không phải module Gradle
├── api-gateway/          :8080     Spring Cloud Gateway (WebFlux) — cửa vào duy nhất của API; actuator ở cổng riêng :8090
├── identity-service/     :8081     tài khoản, đăng nhập, cấp JWT                 identity_db
├── patient-service/      :8082     hồ sơ hành chính bệnh nhân                    patient_db
├── doctor-service/       :8083     bác sĩ, chuyên khoa, ca làm việc              doctor_db
├── appointment-service/  :8084     khung giờ trống, đặt / đổi / hủy / xác nhận   appointment_db
├── examination-service/  :8085     kết quả khám mô phỏng                         examination_db
├── billing-service/      :8086     bảng giá, hóa đơn, thanh toán mô phỏng        billing_db
├── notification-service/ :8087     thông báo                                     notification_db
├── Dockerfile                      một file cho mọi module Java, chọn bằng --build-arg SERVICE=; web có Dockerfile riêng
├── docker-compose.yml              hạ tầng để chạy trên máy dev
├── deploy/                         compose cho server, script, cấu hình monitoring và logging
├── postman/                        collection kiểm luồng chính + ma trận phân quyền
└── .github/workflows/
```

Phiên bản đã thử biên dịch cùng nhau ngày 25/12/2026: **Spring Boot 4.2.1 · Spring Cloud 2026.0.1 · springdoc 3.3.1 ·
Gradle 9.7.1 · Java 21**. Muốn nâng thì nâng Boot và Spring Cloud cùng nhau — mỗi bản Spring Cloud chỉ đi với một dòng Boot.

### Package trong mỗi service — `com.hospital.<service>`

Lớp `*ServiceApplication` đặt ở `com.hospital` (package cha), để Spring quét được cả entity và repository trong `common-lib`.

| Package | Nội dung |
|---|---|
| `controller` | REST controller; `/api/v1/**` cho người dùng, `/internal/**` cho service khác |
| `dto` | record `...Request`, `...Response` |
| `entity`, `repository` | JPA entity, enum trạng thái, Spring Data repository |
| `service` | nghiệp vụ, `@Transactional`, kiểm quyền sở hữu |
| `client` | Feign client gọi service khác |
| `messaging` | `@KafkaListener`, record payload event |

`common-lib` (`com.hospital.common`): `api` (ApiResponse, PageResponse) · `error` · `security` · `web` (CorrelationIdFilter, Clock) ·
`client` (Feign: header, token SERVICE) · `messaging` (outbox, EventConsumer, topic, DLT) · `idempotency`.
Cấu hình giống nhau ở mọi service nằm trong `common-lib/src/main/resources/hospital-common.yml`; `application.yml` của service chỉ còn phần riêng.
**Không** đặt entity nghiệp vụ, enum trạng thái hay DTO của một service vào đây — làm vậy là các service dính vào nhau.

## 3. Ranh giới dữ liệu

| Service | Bảng nghiệp vụ | Ràng buộc đáng chú ý |
|---|---|---|
| identity | `users` | unique `email` |
| patient | `patients` | `id` = `users.id` nếu tự đăng ký; UUID mới nếu lễ tân tạo tại quầy |
| doctor | `specialties`, `doctors`, `work_shifts` | `doctors.id` = `users.id`; các ca `OPEN` của một bác sĩ không chồng giờ (exclusion constraint `gist`) |
| appointment | `appointments`, `appointment_history` | 2 partial unique index (BR-01, BR-02), `@Version`; chép họ tên bệnh nhân và bác sĩ lúc đặt |
| examination | `examinations`, `examination_items` | unique `appointment_id` |
| billing | `service_prices`, `invoices`, `invoice_items`, `payments` | unique `examination_id`; unique `payments.invoice_id` |
| notification | `notifications` | unique `(event_id, recipient_id)` |
| **mọi service** (trừ gateway) | `outbox_events`, `processed_events` | entity nằm trong `common-lib` nên Hibernate kiểm hai bảng này ở mọi service; đặt trong `V1__init.sql` |
| appointment, billing | `idempotency_keys` | khóa chính `(user_id, operation, idem_key)` |

Luật ranh giới:
- Mỗi service có user PostgreSQL riêng, chỉ có quyền trên database của mình.
- Không `@ManyToOne` xuyên service — chỉ lưu UUID.
- `patients.id` và `doctors.id` trùng `users.id` ⇒ kiểm sở hữu chỉ cần so với `sub` trong token, không phải gọi service khác.

### Vì sao khung giờ trống do appointment-service tính

Lịch **đã đặt** và lịch **làm việc** nằm ở hai service. Việc phải tuyệt đối đúng là *không đặt trùng*, nên nó phải được
giữ bởi một ràng buộc trong **một** database: bảng `appointments`. Ca làm việc đổi ít, chỉ cần đọc qua REST. Nếu để
doctor-service giữ cờ "đã đặt" thì đặt lịch thành giao dịch phân tán trên hai database.

## 4. Gọi đồng bộ giữa service (REST `/internal/**`)

| Bên gọi | Bên nhận | Endpoint | Dùng cho |
|---|---|---|---|
| appointment | doctor | `GET /internal/doctors/{id}/slots?date=` | liệt kê khung giờ để trừ đi khung đã đặt |
| appointment | doctor | `GET /internal/doctors/{id}/slot?startAt=` | kiểm khung giờ khi đặt / đổi / xác nhận |
| appointment | patient | `GET /internal/patients/{id}` | khi đặt lịch: đã có hồ sơ chưa, lấy họ tên để chép vào lịch hẹn |
| examination | appointment | `POST /internal/appointments/{id}/start-examination?doctorId=` | trước khi lưu kết quả: lịch `CONFIRMED`? đúng bác sĩ? Đúng thì giữ lịch lại, không ai hủy hay đổi giờ được nữa |
| billing | appointment | `GET /internal/appointments/{id}` | nhận event khám xong thì hỏi họ tên, giờ khám để ghi vào hóa đơn (event chỉ có ID) |
| patient | identity | `GET /internal/users/{id}` | nhận event đăng ký xong thì hỏi họ tên để tạo hồ sơ (event chỉ có ID) |

- OpenFeign, địa chỉ lấy từ `app.clients.<service>` (biến môi trường), ví dụ `http://doctor-service:8083`.
- Service gọi tự ký JWT ngắn hạn vai trò `SERVICE`. `/internal/**` chỉ nhận vai trò này; gateway **không có route**
  `/internal` và **từ chối** token vai trò `SERVICE` đi từ ngoài vào.
- Timeout kết nối 1 s, đọc 2 s. **Chỉ thử lại với GET**, tối đa 2 lần. Circuit breaker (Resilience4j) bỏ qua lỗi 4xx; 5 lượt gọi mà hỏng
  một nửa thì ngắt 10 giây. Cấu hình chung ở `FeignResilience`, chạy ngay trên luồng của request để không mất Correlation ID.
- `/internal/**` trả thẳng DTO, không bọc `ApiResponse`, và chỉ trả trường bên gọi cần (`/internal/users/{id}`: id, họ tên).
- Hết cách ⇒ 503 `DEPENDENCY_UNAVAILABLE`. Không trả dữ liệu giả để "cho qua".
- Không gọi REST khi đang mở transaction.

## 5. Event (outbox → Kafka → consumer)

Năm topic, suy ra từ phần đầu của tên event: `user.events` · `doctor.events` · `appointment.events` · `examination.events` ·
`invoice.events`. Khóa message = ID đối tượng, nên mọi event của một lịch hẹn vào cùng partition và tới nơi **đúng thứ tự**.
Mỗi service nhận là một consumer group, có một dead-letter topic `<service>.dlt`. Topic do ứng dụng khai báo; tự tạo topic bị tắt.

| Event | Phát | Nhận | Payload |
|---|---|---|---|
| `user.patient-registered` | identity | patient | userId |
| `doctor.shift-cancelled` | doctor | appointment | doctorId, startAt, endAt, cancelledAt |
| `appointment.booked` / `.confirmed` / `.cancelled` | appointment | notification | appointmentId, patientId, doctorId, startAt |
| `appointment.rescheduled` | appointment | notification | như trên + oldStartAt |
| `examination.completed` | examination | appointment, billing, notification | examinationId, appointmentId, patientId, doctorId, items[{code, quantity}] |
| `invoice.created` / `invoice.paid` | billing | notification | invoiceId, patientId, totalAmount |

Đường đi một event:
1. Service ghi `outbox_events` **trong cùng transaction** với thay đổi nghiệp vụ.
2. `OutboxRelay` (500 ms) lấy event chưa gửi bằng `FOR UPDATE SKIP LOCKED`, chờ Kafka xác nhận đã lưu (`acks=all`) rồi
   mới ghi `published_at`. Kafka chết ⇒ event nằm lại DB, sống lại thì gửi tiếp.
3. `EventConsumer.handleOnce` mở transaction: chèn `processed_events(event_id)`; đã có ⇒ bỏ qua; chưa có ⇒ xử lý. Giao trùng không gây tác dụng trùng.
4. Xử lý lỗi ⇒ thử lại sau 1, 2, 4 giây ⇒ vào `<service>.dlt`, có cảnh báo. Riêng lỗi do database hoặc service khác chết thì thử lại
   mãi: event không có lỗi gì, đẩy sang DLT là tự đánh mất nó.
5. Service chạy lần đầu đọc từ đầu topic (`auto-offset-reset: earliest`); event giữ 7 ngày.

Header message: `eventId` (chống lặp), `eventType`, `X-Correlation-Id` (nối log bên nhận với request gốc). Vì Kafka lưu message nhiều
ngày nên payload **chỉ có ID**, giờ hẹn, mã dịch vụ, số tiền.

## 6. API công khai (`/api/v1`)

| Service | Endpoint | Quyền |
|---|---|---|
| identity | `POST /auth/register` · `POST /auth/login` | công khai |
| | `GET /users/me` | đã đăng nhập |
| | `POST /users` · `GET /users` · `PATCH /users/{id}/status` | ADMIN |
| patient | `GET/PUT /patients/me` | PATIENT |
| | `POST /patients` · `GET /patients?keyword=` · `GET/PUT /patients/{id}` | RECEPTIONIST |
| doctor | `GET /specialties` · `GET /doctors?specialtyId=&keyword=` · `GET /doctors/{id}` | đã đăng nhập |
| | `POST/PUT /specialties` · `POST/PUT /doctors` | ADMIN |
| | `GET /doctors/{id}/shifts?from=&to=` | DOCTOR (của mình), RECEPTIONIST, ADMIN |
| | `POST /doctors/{id}/shifts` · `POST /shifts/{id}/cancel` | ADMIN |
| appointment | `GET /appointments/available-slots?doctorId=&date=` | đã đăng nhập |
| | `POST /appointments` *(Idempotency-Key)* | PATIENT, RECEPTIONIST |
| | `GET /appointments?status=&from=&to=` · `GET /appointments/{id}` | PATIENT, DOCTOR (của mình), RECEPTIONIST |
| | `POST /appointments/{id}/confirm` | RECEPTIONIST |
| | `POST /appointments/{id}/reschedule` · `/cancel` | PATIENT (của mình), RECEPTIONIST |
| | `POST /appointments/{id}/no-show` | DOCTOR (của mình), RECEPTIONIST |
| examination | `POST /examinations` | DOCTOR của lịch hẹn |
| | `GET /examinations` · `GET /examinations/{id}` | PATIENT, DOCTOR (của mình) |
| billing | `GET /service-prices` | đã đăng nhập |
| | `POST /service-prices` · `PUT /service-prices/{code}` | ADMIN |
| | `GET /invoices?status=` · `GET /invoices/{id}` | PATIENT (của mình), RECEPTIONIST, ADMIN |
| | `POST /invoices/{id}/pay` *(Idempotency-Key)* | PATIENT (của mình), RECEPTIONIST |
| | `POST /invoices/{id}/void` | ADMIN |
| notification | `GET /notifications?unread=` · `POST /notifications/{id}/read` | của mình |

Thành công: `{ "code": "SUCCESS", "data": …, "correlationId": … }`. Danh sách luôn phân trang (`page`, `size` ≤ 100), trừ
chuyên khoa, bảng giá, ca làm việc và khung giờ: vốn ngắn hoặc đã giới hạn theo khoảng ngày.
Thời gian ISO-8601 UTC; "ngày" của ca làm việc hiểu theo múi giờ `Asia/Ho_Chi_Minh` (cấu hình `app.zone`).

## 7. Bảo mật

- JWT HS256, bí mật chung `JWT_SECRET` ≥ 32 byte, hạn 2 giờ; claim: `sub` = userId, `role`.
- Gateway kiểm token trước; **từng service kiểm lại** — gọi thẳng vào mạng nội bộ cũng không qua được.
- Swagger UI chỉ bật ở profile `dev`.
- Chỉ container `web` mở cổng ra ngoài; Nginx trả 404 cho `/internal`, `/actuator`.
- Token lưu trong `sessionStorage`: đóng tab là hết phiên. Khóa một tài khoản thì token đã cấp còn dùng được tối đa 2 giờ.
- Kafka không có mật khẩu, chỉ nối tới được từ mạng `data`.
- Tài khoản demo do `DemoAccounts` tạo lúc khởi động, mật khẩu lấy từ `DEMO_PASSWORD`: repo công khai nên không để trong migration.
  Hai bác sĩ demo được `DemoShifts` xếp sẵn ca cho 14 ngày tới (trừ chủ nhật).

## 8. Cấu hình

`application.yml` trong từng service chứa giá trị không bí mật và `${BIEN}` cho phần còn lại; profile `dev` (IntelliJ),
`prod` (container). Bí mật: file `.env` (gitignored, mẫu `.env.example`). **Không** có bí mật nào trong image.

## 9. Chạy trên IntelliJ

1. `bash scripts/tao-env.sh` (một lần) rồi `docker compose up -d` — PostgreSQL ở cổng **5433**, Kafka ở 9092.
2. Mở thư mục gốc bằng IntelliJ (nhận Gradle tự động), Gradle JVM và Project SDK chọn **JDK 21**.
3. Bí mật được đọc thẳng từ `.env`, không phải khai trong Run Configuration. Muốn log dạng chữ: *Active profiles* = `dev`.
4. Chạy `IdentityServiceApplication`, rồi các service cần dùng, rồi `ApiGatewayApplication`. Có thể gộp bằng *Compound*.
5. Web: `cd web && npm install && npm run dev` → http://localhost:5173, đăng nhập `admin@example.com` với `DEMO_PASSWORD` trong `.env`.

Máy dev 16 GB: không bật cả EFK lẫn 8 service cùng lúc nếu Docker (WSL2) chỉ được cấp 4 GB — xem `03-devops.md` §8.
