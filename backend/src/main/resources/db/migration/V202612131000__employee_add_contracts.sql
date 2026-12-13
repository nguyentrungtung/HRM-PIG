-- TASK-021 (US-07, BR-06): labour contracts of an employee. Status is derived from the dates when
-- read; expiry_notified_at marks the one HR reminder of the 30-day window (BR-19).

create table emp_contract (
    id                 uuid          primary key,
    group_id           uuid          not null references org_group (id),
    company_id         uuid          not null references org_company (id),
    employee_id        uuid          not null references emp_employee (id),
    number             varchar(50)   not null,
    type               varchar(12)   not null check (type in ('PROBATION', 'FIXED_TERM', 'INDEFINITE')),
    start_date         date          not null,
    end_date           date,
    scan_document_id   uuid,
    note               varchar(1000),
    terminated_on      date,
    termination_reason varchar(500),
    expiry_notified_at timestamptz,
    created_at         timestamptz   not null,
    created_by         uuid,
    updated_at         timestamptz   not null,
    updated_by         uuid,
    version            bigint        not null default 0,
    check (end_date is null or end_date > start_date),
    check ((type = 'INDEFINITE') = (end_date is null)),
    check (terminated_on is null or terminated_on >= start_date),
    check ((terminated_on is null) = (termination_reason is null))
);
create unique index uq_emp_contract_number on emp_contract (company_id, lower(number));
create index ix_emp_contract_employee on emp_contract (employee_id, start_date);
create index ix_emp_contract_end on emp_contract (end_date) where end_date is not null and terminated_on is null;

alter table emp_contract enable row level security;
create policy p_emp_contract_tenant on emp_contract
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
