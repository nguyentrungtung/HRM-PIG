-- TASK-036 AC7–AC10: Wise Eye On 39 statement imports keep their format and period, and the
-- totals the machine computed per employee (for comparison with the timesheet, never as its source).

alter table att_import_batch
    add column format      varchar(20) not null default 'COLUMNS'
        check (format in ('COLUMNS', 'WISE_EYE_ON39')),
    add column period_from date,
    add column period_to   date;

create table att_machine_total (
    id              uuid         primary key,
    group_id        uuid         not null references org_group (id),
    company_id      uuid         not null references org_company (id),
    import_batch_id uuid         not null references att_import_batch (id) on delete cascade,
    -- matched employee, null when the code is not linked yet (AC28)
    employee_id     uuid         references emp_employee (id) on delete set null,
    attendance_code varchar(50)  not null,
    employee_name   varchar(200) not null,
    unit_label      varchar(200) not null default '',
    period_from     date         not null,
    period_to       date         not null,
    totals          jsonb        not null,
    -- row order in the statement, so the totals read back in file order
    position        integer      not null,
    created_at      timestamptz  not null
);
create index ix_att_machine_total_emp on att_machine_total (company_id, employee_id, period_from);
create index ix_att_machine_total_batch on att_machine_total (import_batch_id);

alter table att_machine_total enable row level security;
alter table att_machine_total force row level security;
create policy att_machine_total_isolation on att_machine_total
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
