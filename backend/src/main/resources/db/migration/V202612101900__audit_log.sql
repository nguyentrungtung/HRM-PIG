-- TASK-017 (BR-20): log of every view of sensitive fields and every change to a record.
-- Append-only: hrm_app may INSERT and SELECT, never UPDATE / DELETE / TRUNCATE. Kept >= 2 years
-- (no purge job yet; rows are never removed by the application).

create table audit_log (
    id          uuid         primary key,
    group_id    uuid         not null references org_group (id),
    company_id  uuid         not null references org_company (id),
    actor_id    uuid,
    actor_email varchar(254),
    action      varchar(20)  not null check (action in ('VIEW_SENSITIVE', 'CREATE', 'UPDATE')),
    entity_type varchar(50)  not null,
    entity_id   uuid         not null,
    -- names of the fields shown or changed; never their values
    fields      text[]       not null default '{}',
    occurred_at timestamptz  not null default now()
);
create index ix_audit_log_entity on audit_log (entity_type, entity_id, occurred_at desc);
create index ix_audit_log_company on audit_log (company_id, occurred_at desc);

alter table audit_log enable row level security;
create policy p_audit_log_tenant on audit_log
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

-- default privileges grant update/delete on new tables: take them back here
revoke update, delete, truncate on audit_log from hrm_app;
