create table examinations (
    id             uuid primary key,
    appointment_id uuid          not null,
    patient_id     uuid          not null,
    doctor_id      uuid          not null,
    patient_name   varchar(120)  not null,      -- chép từ lịch hẹn: danh sách không phải hỏi service khác cho từng dòng
    doctor_name    varchar(120)  not null,
    appointment_at timestamptz   not null,
    symptoms       varchar(2000) not null,
    diagnosis      varchar(2000) not null,
    conclusion     varchar(2000) not null,
    created_at     timestamptz   not null,
    -- BR-08: bấm gửi hai lần, hoặc lịch hẹn chưa kịp chuyển sang "đã khám", thì vẫn chỉ có một kết quả.
    constraint ux_examinations_appointment unique (appointment_id)
);
create index ix_examinations_patient on examinations (patient_id, created_at desc);
create index ix_examinations_doctor on examinations (doctor_id, created_at desc);

create table examination_items (
    examination_id uuid        not null references examinations (id),
    code           varchar(30) not null,        -- mã trong bảng giá của billing-service; giá không thuộc service này
    quantity       int         not null check (quantity between 1 and 99),
    primary key (examination_id, code)
);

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
