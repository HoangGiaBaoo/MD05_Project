create table patients (
    id            uuid primary key,             -- = users.id nếu tự đăng ký; UUID mới nếu lễ tân tạo tại quầy
    full_name     varchar(120) not null,
    date_of_birth date,                         -- tự đăng ký thì chỉ mới có họ tên, phần còn lại bổ sung sau
    gender        varchar(10) check (gender in ('MALE','FEMALE','OTHER')),
    phone         varchar(15),
    address       varchar(255),
    created_at    timestamptz  not null,
    version       bigint       not null default 0
);
create index ix_patients_created on patients (created_at desc, id);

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
