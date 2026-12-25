create table users (
    id            uuid primary key,
    email         varchar(120) not null,
    password_hash varchar(100) not null,
    full_name     varchar(120) not null,
    role          varchar(20)  not null check (role in ('PATIENT','DOCTOR','RECEPTIONIST','ADMIN')),
    status        varchar(20)  not null check (status in ('ACTIVE','LOCKED')),
    failed_logins int          not null default 0,
    locked_until  timestamptz,
    created_at    timestamptz  not null,
    version       bigint       not null default 0,
    constraint ux_users_email unique (email)      -- email luôn lưu chữ thường
);
create index ix_users_role on users (role, created_at desc);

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
