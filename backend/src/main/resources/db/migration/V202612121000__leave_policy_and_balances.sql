-- TASK-032: annual leave policy per company, employee yearly leave balances and manual adjustments (US-18, BR-13).

create table lv_policy (
    id                      uuid          primary key,
    group_id                uuid          not null references org_group (id),
    company_id              uuid          not null references org_company (id),
    base_days               numeric(5, 1) not null check (base_days >= 0),
    seniority_bonus_days    numeric(5, 1) not null check (seniority_bonus_days >= 0),
    seniority_step_years    int           not null check (seniority_step_years >= 1),
    accrue_monthly          boolean       not null default true,
    carry_over_expiry_month int           not null check (carry_over_expiry_month between 1 and 12),
    carry_over_expiry_day   int           not null check (carry_over_expiry_day between 1 and 31),
    created_at              timestamptz   not null,
    created_by              uuid,
    updated_at              timestamptz   not null,
    updated_by              uuid,
    version                 bigint        not null default 0
);
create unique index uq_lv_policy_company on lv_policy (company_id);

create table lv_balance (
    id                uuid          primary key,
    group_id          uuid          not null references org_group (id),
    company_id        uuid          not null references org_company (id),
    employee_id       uuid          not null,
    year              int           not null,
    carried_over      numeric(6, 1) not null default 0 check (carried_over >= 0),
    carried_over_used numeric(6, 1) not null default 0 check (carried_over_used >= 0 and carried_over_used <= carried_over),
    adjusted          numeric(6, 1) not null default 0,
    used              numeric(6, 1) not null default 0 check (used >= 0),
    created_at        timestamptz   not null,
    created_by        uuid,
    updated_at        timestamptz   not null,
    updated_by        uuid,
    version           bigint        not null default 0
);
create unique index uq_lv_balance_emp_year on lv_balance (employee_id, year);
create index ix_lv_balance_company_year on lv_balance (company_id, year);

create table lv_adjustment (
    id          uuid          primary key,
    group_id    uuid          not null references org_group (id),
    company_id  uuid          not null references org_company (id),
    employee_id uuid          not null,
    year        int           not null,
    delta_days  numeric(6, 1) not null check (delta_days <> 0),
    reason      varchar(500)  not null,
    created_at  timestamptz   not null,
    created_by  uuid,
    updated_at  timestamptz   not null,
    updated_by  uuid,
    version     bigint        not null default 0
);
create index ix_lv_adjustment_emp_year on lv_adjustment (company_id, employee_id, year, created_at desc);

-- Carry across any balance rows created by TASK-028's temporary wf_leave_balance table.
insert into lv_balance (
    id, group_id, company_id, employee_id, year,
    carried_over, carried_over_used, adjusted, used,
    created_at, created_by, updated_at, updated_by, version
)
select
    id, group_id, company_id, employee_id, year,
    0, 0, entitled - 12.0, used,
    created_at, created_by, updated_at, updated_by, version
from wf_leave_balance
on conflict (employee_id, year) do nothing;

alter table lv_policy enable row level security;
create policy p_lv_policy_tenant on lv_policy
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table lv_balance enable row level security;
create policy p_lv_balance_tenant on lv_balance
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table lv_adjustment enable row level security;
create policy p_lv_adjustment_tenant on lv_adjustment
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
