create table if not exists devices (
    id uuid not null,
    name varchar(120) not null,
    type varchar(50) not null,
    location varchar(200) not null,
    attributes varchar(8192) not null,
    status varchar(8) not null,
    token_hash binary(32) not null,

    constraint pk_devices primary key (id),
    constraint uq_devices_token_hash unique (token_hash),
    constraint ck_devices_status check (status in ('ACTIVE', 'INACTIVE'))
);

create table if not exists rules (
    id uuid not null,
    device_id uuid not null,
    metric_name varchar(80) not null,
    operator varchar(12) not null,
    threshold numeric(27,9) not null,
    severity varchar(8) not null,
    enabled boolean not null,
    deleted boolean not null default false,

    constraint pk_rules primary key (id),
    constraint fk_rules_device foreign key (device_id) references devices(id),
    constraint ck_rules_operator check (operator in ('GREATER_THAN', 'LESS_THAN', 'EQUALS')),
    constraint ck_rules_severity check (severity in ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL'))
);

create index if not exists matching_rules on rules(device_id, metric_name, enabled);

create table if not exists metrics (
    device_id uuid not null,
    metric_name varchar(80) not null,
    measured_at timestamp(9) with time zone not null,
    reading numeric(27,9) not null,

    constraint pk_metrics primary key (device_id, metric_name, measured_at),
    constraint fk_metrics_device foreign key (device_id) references devices(id)
);

create table if not exists alerts (
    id uuid not null,
    rule_id uuid not null,
    metric_name varchar(80) not null,
    trigger_value numeric(27,9) not null,
    severity varchar(8) not null,
    opened_at timestamp(9) with time zone not null,
    closed_at timestamp(9) with time zone,
    open_rule_id uuid generated always as (case when closed_at is null then rule_id end),

    constraint pk_alerts primary key (id),
    constraint fk_alerts_rule foreign key (rule_id) references rules(id),
    constraint uq_alerts_open_rule unique (open_rule_id),
    constraint ck_alerts_time_order check (closed_at is null or closed_at >= opened_at)
);

create index if not exists alert_history on alerts(rule_id, opened_at);
