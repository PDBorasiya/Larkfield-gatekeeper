create table if not exists decisions (
    request_id text primary key,
    member_id text not null,
    source_system text not null,
    channel text not null,
    category text not null,
    requested_at text not null,
    send_at text not null,
    template_id text not null,
    override_requested_by text,
    outcome text not null,
    reason text not null,
    decided_at text not null
);
