-- TASK-015: roles (per company), permissions, role assignments, one-time tokens and the event outbox.
-- BR-02: a role = permissions (feature x action) + one data scope; a person's rights = union of their roles.

create table iam_role (
    id             uuid         primary key,
    group_id       uuid         not null references org_group (id),
    company_id     uuid         not null references org_company (id),
    name           varchar(100) not null,
    scope          varchar(10)  not null check (scope in ('SELF', 'UNIT', 'COMPANY', 'GROUP')),
    view_sensitive boolean      not null default false,
    -- set on the four template roles (Q1); null on roles created by users
    template_code  varchar(20)  check (template_code in ('ADMIN', 'HR', 'MANAGER', 'EMPLOYEE')),
    created_at     timestamptz  not null,
    created_by     uuid,
    updated_at     timestamptz  not null,
    updated_by     uuid,
    version        bigint       not null default 0
);
create unique index uq_iam_role_name on iam_role (company_id, lower(name));
create unique index uq_iam_role_template on iam_role (company_id, template_code);

create table iam_role_permission (
    role_id uuid        not null references iam_role (id) on delete cascade,
    feature varchar(30) not null,
    action  varchar(10) not null check (action in ('VIEW', 'CREATE', 'UPDATE', 'DELETE', 'APPROVE')),
    primary key (role_id, feature, action)
);

create table iam_role_assignment (
    id         uuid        primary key,
    group_id   uuid        not null references org_group (id),
    company_id uuid        not null references org_company (id),
    account_id uuid        not null references iam_account (id),
    role_id    uuid        not null references iam_role (id),
    -- root of a UNIT-scoped role; the scope covers this unit and its sub-units
    unit_id    uuid        references org_unit (id),
    created_at timestamptz not null,
    created_by uuid,
    updated_at timestamptz not null,
    updated_by uuid,
    version    bigint      not null default 0
);
create unique index uq_iam_role_assignment on iam_role_assignment (account_id, role_id, unit_id) nulls not distinct;
create index ix_iam_role_assignment_role on iam_role_assignment (role_id);

-- ADR-0013: only the SHA-256 of a one-time token is stored; invitations live 72 hours.
create table iam_one_time_token (
    id         uuid        primary key,
    account_id uuid        not null references iam_account (id),
    purpose    varchar(20) not null check (purpose in ('INVITE')),
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    used_at    timestamptz,
    created_at timestamptz not null,
    created_by uuid,
    updated_at timestamptz not null,
    updated_by uuid,
    version    bigint      not null default 0
);
create unique index uq_iam_one_time_token_hash on iam_one_time_token (token_hash);
create index ix_iam_one_time_token_account on iam_one_time_token (account_id);

alter table iam_role enable row level security;
create policy p_iam_role_tenant on iam_role
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

-- permissions follow their role: visible only when the role is (RLS of iam_role applies inside)
alter table iam_role_permission enable row level security;
create policy p_iam_role_permission_tenant on iam_role_permission
    using (exists (select 1 from iam_role r where r.id = role_id))
    with check (exists (select 1 from iam_role r where r.id = role_id));

alter table iam_role_assignment enable row level security;
create policy p_iam_role_assignment_tenant on iam_role_assignment
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

-- Spring Modulith event publication registry = the outbox of ADR-0005 (schema of spring-modulith 2.2).
create table event_publication (
    id                     uuid        primary key,
    listener_id            text        not null,
    event_type             text        not null,
    serialized_event       text        not null,
    publication_date       timestamptz not null,
    completion_date        timestamptz,
    status                 varchar(20),
    completion_attempts    integer     not null default 0,
    last_resubmission_date timestamptz
);
create index ix_event_publication_open on event_publication (completion_date) where completion_date is null;
