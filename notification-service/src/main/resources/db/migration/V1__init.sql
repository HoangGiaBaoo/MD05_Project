create table notifications (
    id           uuid primary key,
    event_id     uuid         not null,
    recipient_id uuid         not null,
    event_type   varchar(80)  not null,
    message      varchar(300) not null,         -- không bao giờ có triệu chứng, chẩn đoán, kết luận (BR-13)
    created_at   timestamptz  not null,
    read_at      timestamptz,
    constraint ux_notifications_event_recipient unique (event_id, recipient_id)
);
create index ix_notifications_recipient on notifications (recipient_id, created_at desc);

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
