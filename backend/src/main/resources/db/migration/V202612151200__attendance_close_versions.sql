-- TASK-036 slice 5: closing and reopening the month, its versions, "Áp dụng phép",
-- holiday units and compensatory holidays.

alter table att_timesheet
    add column closed_at      timestamptz,
    add column closed_by_name varchar(200),
    -- how many times the month was closed (AC32)
    add column versions       int not null default 0;

alter table att_timesheet_day
    -- units of a public or compensatory holiday: paid (AC31, AC40)
    add column holiday_units numeric(4, 2) not null default 0,
    -- HR ticked "Áp dụng phép": absent sessions become annual leave (AC18)
    add column apply_leave   boolean       not null default false,
    -- annual leave days taken from the balance when the month was closed; given back on reopen
    add column leave_applied numeric(4, 2) not null default 0;

-- One row per close (AC32): who closed and why, who reopened and why, and the whole sheet as read.
create table att_timesheet_version (
    id               uuid         primary key,
    group_id         uuid         not null references org_group (id),
    company_id       uuid         not null references org_company (id),
    timesheet_id     uuid         not null references att_timesheet (id) on delete cascade,
    number           int          not null check (number >= 1),
    closed_at        timestamptz  not null,
    closed_by_name   varchar(200) not null,
    -- closing although requests of the month were still waiting (AC34)
    close_reason     varchar(500),
    reopened_at      timestamptz,
    reopened_by_name varchar(200),
    reopen_reason    varchar(500),
    snapshot         jsonb        not null,
    constraint uq_att_timesheet_version unique (timesheet_id, number),
    check ((reopened_at is null) = (reopen_reason is null))
);

alter table att_timesheet_version enable row level security;
alter table att_timesheet_version force row level security;
create policy att_timesheet_version_isolation on att_timesheet_version
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

-- A compensatory day off for a holiday on a weekly day off (AC31): shown and paid as a holiday.
alter table att_holiday
    add column kind varchar(15) not null default 'HOLIDAY'
        check (kind in ('HOLIDAY', 'COMPENSATORY'));
