-- TASK-073 (US-52, BR-43, ADR-0015): company privacy retention settings, encrypted
-- re-identification table (APP_REID_KEY), and pseudonymization columns on emp_employee.

create table emp_privacy_settings (
    id                      uuid        primary key,
    group_id                uuid        not null references org_group (id),
    company_id              uuid        not null references org_company (id) on delete cascade,
    pseudonymize_after_years integer    not null default 10 check (pseudonymize_after_years between 1 and 100),
    created_at              timestamptz not null,
    created_by              uuid,
    updated_at              timestamptz not null,
    updated_by              uuid,
    version                 bigint      not null default 0
);
create unique index uq_emp_privacy_settings_company on emp_privacy_settings (company_id);

create table emp_reidentification (
    id          uuid        primary key,
    group_id    uuid        not null references org_group (id),
    company_id  uuid        not null references org_company (id),
    pseudonym   varchar(40) not null,
    employee_id uuid        not null references emp_employee (id),
    payload_enc bytea       not null,
    key_version integer     not null,
    created_at  timestamptz not null,
    created_by  uuid,
    updated_at  timestamptz not null,
    updated_by  uuid,
    version     bigint      not null default 0
);
create unique index uq_emp_reidentification_pseudonym on emp_reidentification (pseudonym);
create unique index uq_emp_reidentification_employee on emp_reidentification (employee_id);

alter table emp_privacy_settings enable row level security;
create policy p_emp_privacy_settings_tenant on emp_privacy_settings
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table emp_reidentification enable row level security;
create policy p_emp_reidentification_tenant on emp_reidentification
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

do $$
declare
    c_name text;
begin
    select conname into c_name
    from pg_constraint
    where conrelid = 'emp_employee'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) like '%date_of_birth%hire_date%';
    if c_name is not null then
        execute format('alter table emp_employee drop constraint %I', c_name);
    end if;
end $$;

alter table emp_employee
    add column pseudonym varchar(40),
    add column pseudonymized_at timestamptz,
    alter column date_of_birth drop not null,
    alter column phone type varchar(40),
    alter column emergency_phone type varchar(40),
    add constraint ck_emp_employee_dob_before_hire
        check (date_of_birth is null or date_of_birth < hire_date);

create unique index uq_emp_employee_pseudonym
    on emp_employee (pseudonym) where pseudonym is not null;

create index ix_emp_employee_pseudonym_due
    on emp_employee (company_id, leaving_on)
    where status = 'TERMINATED' and leaving_on is not null and pseudonymized_at is null;
