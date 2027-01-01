-- Decision log: request snapshot plus outcome, reason, and optional retry_after.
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
    decided_at text not null,
    retry_after text
);

-- Member snapshot used for status and enrollment checks.
create table if not exists members (
    member_id text primary key,
    client_id text not null,
    program text not null,
    enrolled_at text not null,
    status text not null,
    status_changed_at text,
    timezone text,
    device_os text
);

-- Consent history used for channel opt-out checks as of send_at.
create table if not exists consent_events (
    id integer primary key autoincrement,
    member_id text not null,
    channel text not null,
    event text not null,
    occurred_at text not null,
    source text
);

-- Ops pause/resume history used for kill-switch checks as of send_at.
create table if not exists control_events (
    id integer primary key autoincrement,
    occurred_at text not null,
    actor text not null,
    action text not null,
    note text
);
