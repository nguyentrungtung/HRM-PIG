-- TASK-032: shifts, company holidays and shift assignments with date-range overlap protection (US-19, BR-14, BR-15).

create table att_shift (
    id                        uuid         primary key,
    group_id                  uuid         not null references org_group (id),
    company_id                uuid         not null references org_company (id),
    name                      varchar(120) not null,
    start_time                time         not null,
    end_time                  time         not null,
    break_minutes             int          not null default 0 check (break_minutes between 0 and 720),
    late_grace_minutes        int          not null default 0 check (late_grace_minutes between 0 and 120),
    early_leave_grace_minutes int          not null default 0 check (early_leave_grace_minutes between 0 and 120),
    created_at                timestamptz  not null,
    created_by                uuid,
    updated_at                timestamptz  not null,
    updated_by                uuid,
    version                   bigint       not null default 0,
    constraint ck_att_shift_non_zero check (start_time <> end_time)
);
create unique index uq_att_shift_company_name on att_shift (company_id, lower(name));

create table att_holiday (
    id           uuid         primary key,
    group_id     uuid         not null references org_group (id),
    company_id   uuid         not null references org_company (id),
    holiday_date date         not null,
    name         varchar(200) not null,
    created_at   timestamptz  not null,
    created_by   uuid,
    updated_at   timestamptz  not null,
    updated_by   uuid,
    version      bigint       not null default 0
);
create unique index uq_att_holiday_company_date on att_holiday (company_id, holiday_date);

create table att_shift_assignment (
    id          uuid        primary key,
    group_id    uuid        not null references org_group (id),
    company_id  uuid        not null references org_company (id),
    shift_id    uuid        not null references att_shift (id),
    target_type varchar(20) not null check (target_type in ('UNIT', 'EMPLOYEE')),
    unit_id     uuid,
    employee_id uuid,
    from_date   date        not null,
    to_date     date,
    created_at  timestamptz not null,
    created_by  uuid,
    updated_at  timestamptz not null,
    updated_by  uuid,
    version     bigint      not null default 0,
    constraint ck_att_assignment_target check (
        (target_type = 'UNIT' and unit_id is not null and employee_id is null)
        or (target_type = 'EMPLOYEE' and employee_id is not null and unit_id is null)
    ),
    constraint ck_att_assignment_dates check (to_date is null or to_date >= from_date),
    constraint ex_att_assignment_unit_overlap exclude using gist (
        unit_id with =,
        daterange(from_date, coalesce(to_date, '9999-12-31'::date), '[]') with &&
    ) where (unit_id is not null),
    constraint ex_att_assignment_emp_overlap exclude using gist (
        employee_id with =,
        daterange(from_date, coalesce(to_date, '9999-12-31'::date), '[]') with &&
    ) where (employee_id is not null)
);
create index ix_att_assignment_company_dates on att_shift_assignment (company_id, from_date);
create index ix_att_assignment_shift on att_shift_assignment (shift_id);

alter table att_shift enable row level security;
create policy p_att_shift_tenant on att_shift
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table att_holiday enable row level security;
create policy p_att_holiday_tenant on att_holiday
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table att_shift_assignment enable row level security;
create policy p_att_shift_assignment_tenant on att_shift_assignment
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
