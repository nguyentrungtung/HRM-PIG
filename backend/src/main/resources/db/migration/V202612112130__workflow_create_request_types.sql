-- TASK-026 (US-11, US-12, BR-09, BR-10): request types of a company, their fields and their sequential approval route.

create table wf_request_type (
    id            uuid         primary key,
    group_id      uuid         not null references org_group (id),
    company_id    uuid         not null references org_company (id),
    -- one of the BR-09 templates, or null for a type HR defined; templates can be deactivated, never deleted
    template_code varchar(30)  check (template_code in ('ANNUAL_LEAVE', 'UNPAID_LEAVE', 'STATUTORY_LEAVE',
                                                        'LATE_EARLY', 'ATTENDANCE_EXPLANATION', 'OVERTIME',
                                                        'BUSINESS_TRIP')),
    name          varchar(100) not null,
    description   varchar(500),
    status        varchar(10)  not null check (status in ('ACTIVE', 'INACTIVE')),
    created_at    timestamptz  not null,
    created_by    uuid,
    updated_at    timestamptz  not null,
    updated_by    uuid,
    version       bigint       not null default 0
);
create unique index uq_wf_request_type_name on wf_request_type (company_id, lower(name));
create unique index uq_wf_request_type_template on wf_request_type (company_id, template_code);

create table wf_request_field (
    request_type_id uuid         not null references wf_request_type (id) on delete cascade,
    position        int          not null,
    -- stable id: conditions point at it, and requests (TASK-028) store their values by it
    field_id        uuid         not null,
    label           varchar(100) not null,
    type            varchar(12)  not null check (type in ('TEXT', 'NUMBER', 'DATE', 'DATE_RANGE', 'SELECT', 'FILE')),
    required        boolean      not null,
    options         text[]       not null default '{}',
    -- set on template fields other modules read (leave, attendance): locked for HR
    system_key      varchar(30),
    primary key (request_type_id, position)
);
create unique index uq_wf_request_field_id on wf_request_field (request_type_id, field_id);

create table wf_route_step (
    request_type_id      uuid         not null references wf_request_type (id) on delete cascade,
    position             int          not null,
    approver_kind        varchar(20)  not null check (approver_kind in ('DIRECT_MANAGER', 'UNIT_HEAD',
                                                                         'PARENT_UNIT_HEAD', 'COMPANY_HR', 'EMPLOYEE')),
    approver_employee_id uuid,
    condition_field_id   uuid,
    condition_operator   varchar(2)   check (condition_operator in ('EQ', 'NE', 'GT', 'GE', 'LT', 'LE')),
    condition_value      varchar(100),
    primary key (request_type_id, position),
    check ((approver_kind = 'EMPLOYEE') = (approver_employee_id is not null)),
    check ((condition_field_id is null) = (condition_operator is null)
           and (condition_operator is null) = (condition_value is null))
);

alter table wf_request_type enable row level security;
create policy p_wf_request_type_tenant on wf_request_type
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
-- children follow their type (RLS of wf_request_type applies inside)
alter table wf_request_field enable row level security;
create policy p_wf_request_field_tenant on wf_request_field
    using (exists (select 1 from wf_request_type t where t.id = request_type_id))
    with check (exists (select 1 from wf_request_type t where t.id = request_type_id));
alter table wf_route_step enable row level security;
create policy p_wf_route_step_tenant on wf_route_step
    using (exists (select 1 from wf_request_type t where t.id = request_type_id))
    with check (exists (select 1 from wf_request_type t where t.id = request_type_id));
