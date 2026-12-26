create table appointments (
    id            uuid primary key,
    patient_id    uuid         not null,
    doctor_id     uuid         not null,
    patient_name  varchar(120) not null,       -- chép lúc đặt: danh sách lịch hẹn không phải hỏi hai service khác cho từng dòng
    doctor_name   varchar(120) not null,
    start_at      timestamptz  not null,
    end_at        timestamptz  not null,
    status        varchar(20)  not null check (status in ('PENDING','CONFIRMED','COMPLETED','CANCELLED','NO_SHOW')),
    cancel_reason varchar(500),
    slot_taken_at timestamptz  not null,       -- lúc bắt đầu giữ khung giờ hiện tại: khi đặt, hoặc lần đổi giờ gần nhất
    created_at    timestamptz  not null,
    version       bigint       not null default 0,
    check (end_at > start_at)
);

-- BR-01, BR-02: PostgreSQL chặn đặt trùng, kể cả khi nhiều request đến cùng lúc hoặc chạy nhiều instance.
-- Lịch đã hủy không nằm trong index nên khung giờ được nhả ra ngay.
create unique index ux_appointments_doctor_slot on appointments (doctor_id, start_at)
    where status in ('PENDING', 'CONFIRMED', 'COMPLETED');
create unique index ux_appointments_patient_time on appointments (patient_id, start_at)
    where status in ('PENDING', 'CONFIRMED', 'COMPLETED');

create index ix_appointments_patient on appointments (patient_id, start_at desc);
create index ix_appointments_doctor on appointments (doctor_id, start_at desc);
create index ix_appointments_start on appointments (start_at);

create table appointment_history (
    id             uuid primary key,
    appointment_id uuid        not null references appointments (id),
    status         varchar(20) not null,        -- trạng thái và giờ khám SAU thay đổi
    start_at       timestamptz not null,
    changed_by     uuid,                        -- null = hệ thống (ca làm việc bị hủy)
    changed_at     timestamptz not null
);
create index ix_appointment_history on appointment_history (appointment_id, changed_at);

create table outbox_events (
    id             uuid primary key,
    event_type     varchar(80)  not null,
    aggregate_id   varchar(64)  not null,
    correlation_id varchar(64),
    payload        text         not null,
    occurred_at    timestamptz  not null,
    published_at   timestamptz
);
create index ix_outbox_pending on outbox_events (occurred_at) where published_at is null;

create table processed_events (
    event_id     uuid primary key,
    processed_at timestamptz not null default now()
);

create table idempotency_keys (
    user_id      uuid         not null,
    operation    varchar(60)  not null,
    idem_key     varchar(80)  not null,
    request_hash varchar(200) not null,
    resource_id  uuid,
    created_at   timestamptz  not null default now(),
    primary key (user_id, operation, idem_key)
);
