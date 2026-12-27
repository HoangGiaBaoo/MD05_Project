create table service_prices (
    code       varchar(30)   primary key,       -- mã không đổi được: kết quả khám và hóa đơn đều ghi theo mã
    name       varchar(100)  not null,
    unit_price numeric(15,2) not null check (unit_price > 0),
    version    bigint        not null
);

create table invoices (
    id             uuid primary key,
    examination_id uuid          not null,
    patient_id     uuid          not null,
    patient_name   varchar(120)  not null,      -- chép từ lịch hẹn: lễ tân tìm hóa đơn theo tên, không phải theo UUID
    appointment_at timestamptz   not null,
    total_amount   numeric(15,2) not null check (total_amount > 0),
    status         varchar(20)   not null check (status in ('UNPAID', 'PAID', 'VOID')),
    void_reason    varchar(200),
    created_at     timestamptz   not null,
    version        bigint        not null,
    -- BR-09: lớp chặn thứ hai, sau processed_events. Một lần khám mà phát hai event khác nhau thì vẫn chỉ có một hóa đơn.
    constraint ux_invoices_examination unique (examination_id)
);
create index ix_invoices_patient on invoices (patient_id, created_at desc);
create index ix_invoices_status on invoices (status, created_at desc);

create table invoice_items (
    invoice_id uuid          not null references invoices (id),
    code       varchar(30)   not null,          -- cố ý không khóa ngoại: tên và giá là bản chép lúc lập hóa đơn (BR-10)
    name       varchar(100)  not null,
    unit_price numeric(15,2) not null,
    quantity   int           not null check (quantity > 0),
    amount     numeric(15,2) not null,
    primary key (invoice_id, code)
);

create table payments (
    id         uuid primary key,
    invoice_id uuid          not null references invoices (id),
    amount     numeric(15,2) not null,
    paid_by    uuid          not null,          -- bệnh nhân, hoặc lễ tân thu tại quầy
    paid_at    timestamptz   not null,
    constraint ux_payments_invoice unique (invoice_id)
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

create table idempotency_keys (
    user_id      uuid         not null,
    operation    varchar(60)  not null,
    idem_key     varchar(80)  not null,
    request_hash varchar(200) not null,
    resource_id  uuid,
    created_at   timestamptz  not null default now(),
    primary key (user_id, operation, idem_key)
);
