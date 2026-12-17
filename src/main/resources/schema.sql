create table if not exists devices (
    id uuid primary key,
    name varchar(120) not null,
    type varchar(50) not null,
    location varchar(200) not null,
    attributes varchar(8192) not null,
    status varchar(8) not null check (status in ('ACTIVE', 'INACTIVE')),
    token_hash binary(32) not null unique
);

create table if not exists rules (
    id uuid primary key,
    device_id uuid not null references devices,
    metric_name varchar(80) not null,
    operator varchar(12) not null check (operator in ('GREATER_THAN', 'LESS_THAN', 'EQUALS')),
    threshold numeric(27,9) not null,
    severity varchar(8) not null check (severity in ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    enabled boolean not null,
    deleted boolean not null default false
);

create index if not exists matching_rules on rules(device_id, metric_name, enabled);

create table if not exists metrics (
    device_id uuid not null references devices,
    metric_name varchar(80) not null,
    measured_at timestamp(9) with time zone not null,
    reading numeric(27,9) not null,
    primary key (device_id, metric_name, measured_at)
);

create table if not exists alerts (
    id uuid primary key,
    rule_id uuid not null references rules,
    metric_name varchar(80) not null,
    trigger_value numeric(27,9) not null,
    severity varchar(8) not null,
    opened_at timestamp(9) with time zone not null,
    closed_at timestamp(9) with time zone,
    check (closed_at is null or closed_at >= opened_at),
    open_rule_id uuid generated always as (case when closed_at is null then rule_id end) unique
);

create index if not exists alert_history on alerts(rule_id, opened_at);
