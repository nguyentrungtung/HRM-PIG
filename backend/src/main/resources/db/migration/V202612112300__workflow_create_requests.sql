-- TASK-028 (US-13, US-14, BR-10, BR-11, BR-13): requests with the route and values frozen when they are sent,
-- and the minimal annual-leave balance behind LeaveBalancePort (TASK-032 brings the real policy).

create table wf_request (
    id                    uuid          primary key,
    group_id              uuid          not null references org_group (id),
    company_id            uuid          not null references org_company (id),
    request_type_id       uuid          not null references wf_request_type (id),
    -- the type may be renamed or reconfigured later: the request keeps what it was sent as
    type_name             varchar(100)  not null,
    template_code         varchar(30),
    -- other modules own these rows: ids only, no foreign keys
    submitter_employee_id uuid          not null,
    submitter_account_id  uuid          not null,
    submitter_unit_id     uuid          not null,
    submitter_name        varchar(200)  not null,
    status                varchar(10)   not null check (status in ('PENDING', 'IN_REVIEW', 'APPROVED', 'REJECTED', 'CANCELLED')),
    -- position of the step waiting for a decision; null once the request is closed
    current_step          int,
    -- read from the system fields "period" / "date" and "days" of the type, for filters and the closed-period check
    from_date             date,
    to_date               date,
    days                  numeric(6, 1),
    submitted_at          timestamptz   not null,
    decided_at            timestamptz,
    created_at            timestamptz   not null,
    created_by            uuid,
    updated_at            timestamptz   not null,
    updated_by            uuid,
    version               bigint        not null default 0
);
create index ix_wf_request_submitter on wf_request (company_id, submitter_account_id, submitted_at desc);

create table wf_request_value (
    request_id uuid         not null references wf_request (id) on delete cascade,
    position   int          not null,
    field_id   uuid         not null,
    label      varchar(100) not null,
    type       varchar(12)  not null check (type in ('TEXT', 'NUMBER', 'DATE', 'DATE_RANGE', 'SELECT', 'FILE')),
    value      varchar(1000) not null,
    primary key (request_id, position)
);

create table wf_request_step (
    request_id             uuid        not null references wf_request (id) on delete cascade,
    position               int         not null,
    kind                   varchar(20) not null check (kind in ('DIRECT_MANAGER', 'UNIT_HEAD', 'PARENT_UNIT_HEAD',
                                                                'COMPANY_HR', 'EMPLOYEE')),
    state                  varchar(10) not null check (state in ('WAITING', 'PENDING', 'APPROVED', 'REJECTED', 'SKIPPED')),
    note                   varchar(30) not null,
    company_hr             boolean     not null,
    decided_by_account_id  uuid,
    decided_by_name        varchar(200),
    decided_at             timestamptz,
    reason                 varchar(500),
    primary key (request_id, position)
);

-- who may decide each step; the inbox "waiting for me" reads this by account
create table wf_request_approver (
    request_id  uuid         not null references wf_request (id) on delete cascade,
    position    int          not null,
    account_id  uuid         not null,
    employee_id uuid,
    name        varchar(200),
    primary key (request_id, position, account_id)
);
create index ix_wf_request_approver_account on wf_request_approver (account_id);

create table wf_leave_balance (
    id          uuid          primary key,
    group_id    uuid          not null references org_group (id),
    company_id  uuid          not null references org_company (id),
    employee_id uuid          not null,
    year        int           not null,
    entitled    numeric(6, 1) not null check (entitled >= 0),
    used        numeric(6, 1) not null check (used >= 0),
    created_at  timestamptz   not null,
    created_by  uuid,
    updated_at  timestamptz   not null,
    updated_by  uuid,
    version     bigint        not null default 0
);
create unique index uq_wf_leave_balance on wf_leave_balance (employee_id, year);

alter table wf_request enable row level security;
create policy p_wf_request_tenant on wf_request
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
-- children follow their request (RLS of wf_request applies inside)
alter table wf_request_value enable row level security;
create policy p_wf_request_value_tenant on wf_request_value
    using (exists (select 1 from wf_request r where r.id = request_id))
    with check (exists (select 1 from wf_request r where r.id = request_id));
alter table wf_request_step enable row level security;
create policy p_wf_request_step_tenant on wf_request_step
    using (exists (select 1 from wf_request r where r.id = request_id))
    with check (exists (select 1 from wf_request r where r.id = request_id));
alter table wf_request_approver enable row level security;
create policy p_wf_request_approver_tenant on wf_request_approver
    using (exists (select 1 from wf_request r where r.id = request_id))
    with check (exists (select 1 from wf_request r where r.id = request_id));
alter table wf_leave_balance enable row level security;
create policy p_wf_leave_balance_tenant on wf_leave_balance
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
