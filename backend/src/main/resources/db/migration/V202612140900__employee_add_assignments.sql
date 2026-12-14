-- TASK-018 (US-04, FR-05): work history of an employee. PRIMARY rows follow each other without gaps
-- (one per transfer, the last one may start in the future = a pending transfer); CONCURRENT rows
-- record a second post in the same company and change nothing else. Status is derived from the
-- dates when read.

create table emp_assignment (
    id          uuid          primary key,
    group_id    uuid          not null references org_group (id),
    company_id  uuid          not null references org_company (id),
    employee_id uuid          not null references emp_employee (id),
    kind        varchar(10)   not null check (kind in ('PRIMARY', 'CONCURRENT')),
    unit_id     uuid          not null references org_unit (id),
    job_title   varchar(100)  not null,
    manager_id  uuid          references emp_employee (id),
    start_date  date          not null,
    end_date    date,
    created_at  timestamptz   not null,
    created_by  uuid,
    updated_at  timestamptz   not null,
    updated_by  uuid,
    version     bigint        not null default 0,
    check (end_date is null or end_date >= start_date)
);
create index ix_emp_assignment_employee on emp_assignment (employee_id, start_date);
create unique index uq_emp_assignment_primary_start on emp_assignment (employee_id, start_date)
    where kind = 'PRIMARY';
create index ix_emp_assignment_pending on emp_assignment (start_date) where kind = 'PRIMARY';

alter table emp_assignment enable row level security;
create policy p_emp_assignment_tenant on emp_assignment
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

-- Every existing record starts its history with its current post from the hire date.
insert into emp_assignment (
    id, group_id, company_id, employee_id, kind, unit_id, job_title, manager_id,
    start_date, end_date, created_at, created_by, updated_at, updated_by, version
)
select
    gen_random_uuid(), group_id, company_id, id, 'PRIMARY', unit_id, job_title, manager_id,
    hire_date, null, now(), null, now(), null, 0
from emp_employee;
