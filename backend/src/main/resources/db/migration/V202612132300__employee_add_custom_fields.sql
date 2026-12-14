-- TASK-018 (US-03, BR-07): custom fields of employee records, declared per company. A hidden field
-- (active = false) keeps the values already stored; values live on the record as a JSON object
-- {fieldId: "value"} (text, read and written only with the record).

create table emp_custom_field (
    id          uuid          primary key,
    group_id    uuid          not null references org_group (id),
    company_id  uuid          not null references org_company (id),
    name        varchar(100)  not null,
    type        varchar(10)   not null check (type in ('TEXT', 'NUMBER', 'DATE', 'SELECT')),
    options     text          not null default '[]',
    required    boolean       not null default false,
    position    integer       not null default 0,
    active      boolean       not null default true,
    created_at  timestamptz   not null,
    created_by  uuid,
    updated_at  timestamptz   not null,
    updated_by  uuid,
    version     bigint        not null default 0
);
create unique index uq_emp_custom_field_name on emp_custom_field (company_id, lower(name)) where active;
create index ix_emp_custom_field_company on emp_custom_field (company_id, position);

alter table emp_custom_field enable row level security;
create policy p_emp_custom_field_tenant on emp_custom_field
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table emp_employee add column custom_values text not null default '{}';
