-- TASK-074 (US-30, US-31, US-32, BR-26, BR-27, BR-28, ADR-0007):
-- Versioned payroll formula sets (JSON AST), effective-dated insurance/PIT/deduction tables,
-- and company overtime multipliers.

create table pay_formula_set (
    id              uuid         primary key,
    group_id        uuid         not null references org_group (id),
    company_id      uuid         not null references org_company (id),
    version_number  integer      not null check (version_number >= 1),
    active          boolean      not null default true,
    schema_version  integer      not null default 1 check (schema_version >= 1),
    note            varchar(500),
    created_by_name varchar(200),
    items           jsonb        not null,
    created_at      timestamptz  not null,
    created_by      uuid,
    updated_at      timestamptz  not null,
    updated_by      uuid,
    version         bigint       not null default 0,
    constraint uq_pay_formula_set_version unique (company_id, version_number)
);

create unique index uq_pay_formula_set_active
    on pay_formula_set (company_id)
    where active = true;

create index ix_pay_formula_set_company_ver
    on pay_formula_set (company_id, version_number desc);

alter table pay_formula_set enable row level security;
alter table pay_formula_set force row level security;
create policy p_pay_formula_set_tenant on pay_formula_set
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

create table pay_tax_table (
    id             uuid         primary key,
    group_id       uuid         not null references org_group (id),
    company_id     uuid         not null references org_company (id),
    table_type     varchar(30)  not null check (table_type in ('INSURANCE', 'PIT_BRACKET', 'FAMILY_DEDUCTION')),
    effective_from date         not null,
    note           varchar(500),
    payload        jsonb        not null,
    created_at     timestamptz  not null,
    created_by     uuid,
    updated_at     timestamptz  not null,
    updated_by     uuid,
    version        bigint       not null default 0,
    constraint uq_pay_tax_table_effective unique (company_id, table_type, effective_from)
);

create index ix_pay_tax_table_lookup
    on pay_tax_table (company_id, table_type, effective_from desc);

alter table pay_tax_table enable row level security;
alter table pay_tax_table force row level security;
create policy p_pay_tax_table_tenant on pay_tax_table
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

create table pay_overtime_rate (
    id              uuid        primary key,
    group_id        uuid        not null references org_group (id),
    company_id      uuid        not null references org_company (id),
    weekday_rate    integer     not null default 150 check (weekday_rate between 100 and 1000),
    weekly_off_rate integer     not null default 200 check (weekly_off_rate between 100 and 1000),
    holiday_rate    integer     not null default 300 check (holiday_rate between 100 and 1000),
    created_at      timestamptz not null,
    created_by      uuid,
    updated_at      timestamptz not null,
    updated_by      uuid,
    version         bigint      not null default 0,
    constraint uq_pay_overtime_rate_company unique (company_id)
);

alter table pay_overtime_rate enable row level security;
alter table pay_overtime_rate force row level security;
create policy p_pay_overtime_rate_tenant on pay_overtime_rate
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
