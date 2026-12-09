-- TASK-013: group, companies, unit tree + row-level security by company (ADR-0003).

-- The application connects as hrm_app (not the table owner), so RLS always applies to it (Q2).
-- Its password is set by the afterMigrate callback from APP_DB_PASSWORD.
do $$
begin
    if not exists (select 1 from pg_roles where rolname = 'hrm_app') then
        create role hrm_app nologin;
    end if;
end
$$;

create table org_group (
    id         uuid         primary key,
    code       varchar(20)  not null,
    name       varchar(200) not null,
    created_at timestamptz  not null,
    created_by uuid,
    updated_at timestamptz  not null,
    updated_by uuid,
    version    bigint       not null default 0
);
create unique index uq_org_group_code on org_group (lower(code));

create table org_company (
    id                      uuid         primary key,
    group_id                uuid         not null references org_group (id),
    code                    varchar(20)  not null,
    name                    varchar(200) not null,
    employee_code_prefix    varchar(10)  not null check (employee_code_prefix ~ '^[A-Z0-9]{1,10}$'),
    weekly_days_off         smallint[]   not null check (cardinality(weekly_days_off) between 1 and 7
                                                         and weekly_days_off <@ array[1,2,3,4,5,6,7]::smallint[]),
    approval_reminder_hours integer      not null check (approval_reminder_hours between 1 and 168),
    status                  varchar(20)  not null default 'ACTIVE' check (status in ('ACTIVE')),
    created_at              timestamptz  not null,
    created_by              uuid,
    updated_at              timestamptz  not null,
    updated_by              uuid,
    version                 bigint       not null default 0
);
create unique index uq_org_company_code on org_company (group_id, lower(code));
create unique index uq_org_company_prefix on org_company (group_id, employee_code_prefix);

create table org_unit (
    id         uuid         primary key,
    group_id   uuid         not null references org_group (id),
    company_id uuid         not null references org_company (id),
    parent_id  uuid         references org_unit (id),
    code       varchar(20)  not null,
    name       varchar(200) not null,
    type       varchar(20)  not null check (type in ('BRANCH', 'DEPARTMENT')),
    -- materialized path of ids, root first, ends with the unit itself: /<root>/.../<id>/ (ADR-0003)
    unit_path  text         not null,
    created_at timestamptz  not null,
    created_by uuid,
    updated_at timestamptz  not null,
    updated_by uuid,
    version    bigint       not null default 0
);
create unique index uq_org_unit_code on org_unit (company_id, lower(code));
create index ix_org_unit_parent on org_unit (parent_id);
create index ix_org_unit_path on org_unit (company_id, unit_path text_pattern_ops);

-- unit_path is owned by the database: computed from the parent on insert.
create function org_unit_set_path() returns trigger language plpgsql as $$
declare
    parent_path text;
begin
    if new.parent_id is null then
        new.unit_path := '/' || new.id || '/';
    else
        select unit_path into parent_path from org_unit
         where id = new.parent_id and company_id = new.company_id;
        if parent_path is null then
            raise exception 'parent unit % not found in company %', new.parent_id, new.company_id
                using errcode = 'foreign_key_violation';
        end if;
        new.unit_path := parent_path || new.id || '/';
    end if;
    return new;
end
$$;
create trigger trg_org_unit_path before insert on org_unit
    for each row execute function org_unit_set_path();

-- Per-transaction context set by the application on every connection (TenantAwareDataSource):
-- app.group_id, app.company_ids (comma separated), app.all_companies ('true' for group-wide access).
-- No context = no rows (fail closed).
-- '' or null -> empty array; also used by the application-level Hibernate filter.
create function app_uuid_list(p_csv text) returns uuid[] language sql immutable as $$
    select coalesce(string_to_array(nullif(p_csv, ''), ',')::uuid[], '{}'::uuid[])
$$;

create function app_company_visible(p_group_id uuid, p_company_id uuid) returns boolean
    language sql stable as $$
    select p_group_id::text = coalesce(current_setting('app.group_id', true), '')
       and (coalesce(current_setting('app.all_companies', true), '') = 'true'
            or p_company_id = any (app_uuid_list(current_setting('app.company_ids', true))))
$$;

alter table org_company enable row level security;
create policy p_org_company_tenant on org_company
    using (app_company_visible(group_id, id))
    with check (app_company_visible(group_id, id));

alter table org_unit enable row level security;
create policy p_org_unit_tenant on org_unit
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

-- Accounts: the first administrator manages the organization until roles exist (TASK-013 Q3).
alter table iam_account add column system_admin boolean not null default false;
update iam_account set system_admin = true
 where id = (select id from iam_account order by created_at limit 1);

grant usage on schema public to hrm_app;
grant execute on all functions in schema public to hrm_app;
grant select, insert, update, delete on all tables in schema public to hrm_app;
grant usage, select on all sequences in schema public to hrm_app;
revoke all on flyway_schema_history from hrm_app;
alter default privileges in schema public grant select, insert, update, delete on tables to hrm_app;
alter default privileges in schema public grant usage, select on sequences to hrm_app;
