-- TASK-036 §3 E: the monthly draft timesheet and its days; legal reduced hours (Q16).
-- Month totals are summed from the days when read, so a hand-set day always shows in them.

create table att_timesheet (
    id               uuid         primary key,
    group_id         uuid         not null references org_group (id),
    company_id       uuid         not null references org_company (id),
    -- first day of the month
    month            date         not null check (extract(day from month) = 1),
    status           varchar(10)  not null check (status in ('DRAFT', 'CLOSED')),
    computed_at      timestamptz,
    computed_by_name varchar(200),
    created_at       timestamptz  not null,
    created_by       uuid,
    updated_at       timestamptz  not null,
    updated_by       uuid,
    version          bigint       not null default 0,
    constraint uq_att_timesheet_month unique (company_id, month)
);

alter table att_timesheet enable row level security;
alter table att_timesheet force row level security;
create policy att_timesheet_isolation on att_timesheet
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

create table att_timesheet_day (
    id                uuid          primary key,
    group_id          uuid          not null references org_group (id),
    company_id        uuid          not null references org_company (id),
    timesheet_id      uuid          not null references att_timesheet (id) on delete cascade,
    employee_id       uuid          not null references emp_employee (id),
    work_date         date          not null,
    symbol            varchar(20)   not null,
    standard_units    numeric(4, 2) not null,
    work_units        numeric(4, 2) not null,
    absent_units      numeric(4, 2) not null,
    -- units by kind of absence, e.g. {"ANNUAL": 0.5}
    absence_units     jsonb         not null default '{}',
    late_minutes      int           not null default 0,
    early_minutes     int           not null default 0,
    late_stay_minutes int           not null default 0,
    -- index into the rule's late buckets, -1 when not late
    late_bucket       int           not null default -1,
    ot_hours          numeric(5, 2) not null default 0,
    missing_data      boolean       not null default false,
    flags             varchar(20)[] not null default '{}',
    -- set by hand (AC17): kept through recomputes
    manual_codes      varchar(20)[],
    manual_late       int,
    manual_early      int,
    manual_reason     varchar(500),
    manual_by_name    varchar(200),
    manual_at         timestamptz,
    constraint uq_att_timesheet_day unique (timesheet_id, employee_id, work_date),
    check ((manual_codes is null) = (manual_reason is null))
);

create index ix_att_timesheet_day_employee on att_timesheet_day (employee_id, work_date);

alter table att_timesheet_day enable row level security;
alter table att_timesheet_day force row level security;
create policy att_timesheet_day_isolation on att_timesheet_day
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

create table att_reduced_hours (
    id          uuid         primary key,
    group_id    uuid         not null references org_group (id),
    company_id  uuid         not null references org_company (id),
    employee_id uuid         not null references emp_employee (id),
    kind        varchar(15)  not null check (kind in ('NURSING', 'MENSTRUATION')),
    from_date   date         not null,
    to_date     date         not null,
    minutes     int          not null check (minutes between 1 and 120),
    note        varchar(500),
    created_at  timestamptz  not null,
    created_by  uuid,
    updated_at  timestamptz  not null,
    updated_by  uuid,
    version     bigint       not null default 0,
    check (to_date >= from_date)
);

create index ix_att_reduced_hours_employee on att_reduced_hours (employee_id, from_date);

alter table att_reduced_hours enable row level security;
alter table att_reduced_hours force row level security;
create policy att_reduced_hours_isolation on att_reduced_hours
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
