-- TASK-075 (US-33, BR-03, BR-28, ADR-0013):
-- Effective-dated employee salary profiles with AES-256-GCM encrypted sensitive monetary and bank columns.

create table pay_employee_salary (
    id                    uuid         primary key,
    group_id              uuid         not null references org_group (id),
    company_id            uuid         not null references org_company (id),
    employee_id           uuid         not null,
    effective_from        date         not null,
    base_salary           bytea        not null,
    insurance_salary      bytea        not null,
    taxable_allowance     bytea        not null,
    non_taxable_allowance bytea        not null,
    allowance_detail      bytea,
    dependents_count      integer      not null default 0 check (dependents_count >= 0 and dependents_count <= 50),
    bank_account          bytea,
    bank_name             varchar(120),
    bank_branch           varchar(120),
    note                  varchar(500),
    created_at            timestamptz  not null,
    created_by            uuid,
    updated_at            timestamptz  not null,
    updated_by            uuid,
    version               bigint       not null default 0,
    constraint uq_pay_employee_salary_effective unique (company_id, employee_id, effective_from)
);

create index ix_pay_employee_salary_lookup
    on pay_employee_salary (company_id, employee_id, effective_from desc);

alter table pay_employee_salary enable row level security;
alter table pay_employee_salary force row level security;
create policy p_pay_employee_salary_tenant on pay_employee_salary
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
