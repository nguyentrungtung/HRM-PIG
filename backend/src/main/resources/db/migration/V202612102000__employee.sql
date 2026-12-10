-- TASK-017 (US-02, US-05): employee records. Sensitive fields (BR-03) are bytea encrypted by the
-- application with AES-256-GCM (ADR-0013); national_id_hash is the HMAC blind index for BR-04.

create table emp_employee (
    id                  uuid          primary key,
    group_id            uuid          not null references org_group (id),
    company_id          uuid          not null references org_company (id),
    unit_id             uuid          not null references org_unit (id),
    code                varchar(20)   not null,
    full_name           varchar(150)  not null,
    date_of_birth       date          not null,
    gender              varchar(10)   not null check (gender in ('MALE', 'FEMALE', 'OTHER')),
    national_id         bytea         not null,
    national_id_hash    varchar(64)   not null,
    phone               varchar(10)   not null,
    email               varchar(254)  not null,
    hire_date           date          not null,
    job_title           varchar(100)  not null,
    address             varchar(500),
    tax_code            bytea,
    social_insurance_no bytea,
    bank_account        bytea,
    bank_name           varchar(100),
    emergency_name      varchar(150),
    emergency_relation  varchar(50),
    emergency_phone     varchar(10),
    status              varchar(12)   not null check (status in ('ACTIVE', 'TERMINATED')),
    account_id          uuid          references iam_account (id),
    created_at          timestamptz   not null,
    created_by          uuid,
    updated_at          timestamptz   not null,
    updated_by          uuid,
    version             bigint        not null default 0,
    check (date_of_birth < hire_date)
);
create unique index uq_emp_employee_code on emp_employee (company_id, code);
-- BR-04: one working record per person in the whole group
create unique index uq_emp_employee_national_id on emp_employee (national_id_hash) where status = 'ACTIVE';
create unique index uq_emp_employee_email on emp_employee (group_id, lower(email));
create unique index uq_emp_employee_account on emp_employee (account_id);
create index ix_emp_employee_unit on emp_employee (unit_id);
create index ix_emp_employee_company_code on emp_employee (company_id, code);

create table emp_dependent (
    employee_id   uuid          not null references emp_employee (id) on delete cascade,
    position      int           not null,
    full_name     varchar(150)  not null,
    relation      varchar(50)   not null,
    date_of_birth date,
    tax_code      bytea,
    primary key (employee_id, position)
);

create table emp_education (
    employee_id     uuid          not null references emp_employee (id) on delete cascade,
    position        int           not null,
    level           varchar(50)   not null,
    school          varchar(200)  not null,
    major           varchar(150),
    graduation_year int,
    primary key (employee_id, position)
);

-- BR-04: last number given per company; "insert … on conflict do update … returning" locks the row
create table emp_code_counter (
    company_id uuid   primary key references org_company (id),
    group_id   uuid   not null references org_group (id),
    last_value bigint not null
);

alter table emp_employee enable row level security;
create policy p_emp_employee_tenant on emp_employee
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table emp_code_counter enable row level security;
create policy p_emp_code_counter_tenant on emp_code_counter
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

-- children follow their employee (RLS of emp_employee applies inside)
alter table emp_dependent enable row level security;
create policy p_emp_dependent_tenant on emp_dependent
    using (exists (select 1 from emp_employee e where e.id = employee_id))
    with check (exists (select 1 from emp_employee e where e.id = employee_id));

alter table emp_education enable row level security;
create policy p_emp_education_tenant on emp_education
    using (exists (select 1 from emp_employee e where e.id = employee_id))
    with check (exists (select 1 from emp_employee e where e.id = employee_id));
