create table specialties (
    id   uuid primary key,
    code varchar(30)  not null,
    name varchar(100) not null,
    constraint ux_specialties_code unique (code)      -- mã luôn viết hoa
);

create table doctors (
    id           uuid primary key,                    -- = users.id
    specialty_id uuid         not null references specialties (id),
    full_name    varchar(120) not null,
    description  varchar(500),
    version      bigint       not null default 0
);
create index ix_doctors_specialty on doctors (specialty_id, full_name);

-- btree_gist cho phép trộn "doctor_id bằng nhau" với "khoảng giờ giao nhau" trong một ràng buộc.
create extension if not exists btree_gist;

create table work_shifts (
    id           uuid primary key,
    doctor_id    uuid        not null references doctors (id),
    work_date    date        not null,                -- theo giờ Việt Nam
    start_at     timestamptz not null,
    end_at       timestamptz not null,
    slot_minutes int         not null check (slot_minutes between 5 and 120),
    status       varchar(20) not null check (status in ('OPEN','CANCELLED')),
    version      bigint      not null default 0,
    check (end_at > start_at),
    -- Hai ca chồng giờ thì cùng một giờ khám sinh ra hai khung. Kiểm trong code không chặn được hai người cùng thêm một lúc.
    constraint ux_work_shifts_doctor_time exclude using gist
        (doctor_id with =, tstzrange(start_at, end_at) with &&) where (status = 'OPEN')
);
create index ix_work_shifts_day on work_shifts (doctor_id, work_date);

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
