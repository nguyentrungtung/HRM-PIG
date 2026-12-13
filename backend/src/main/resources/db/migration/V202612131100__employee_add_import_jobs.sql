-- TASK-021 (US-06, NFR-06): background imports of employee records from the Excel template.
-- errors holds the JSON list of invalid cells {row, column, message} of a FAILED import.

create table emp_import_job (
    id             uuid          primary key,
    group_id       uuid          not null references org_group (id),
    company_id     uuid          not null references org_company (id),
    file_name      varchar(255)  not null,
    status         varchar(10)   not null check (status in ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED')),
    total_rows     int           not null check (total_rows >= 0),
    processed_rows int           not null default 0,
    created_count  int           not null default 0,
    errors         text,
    finished_at    timestamptz,
    created_at     timestamptz   not null,
    created_by     uuid,
    updated_at     timestamptz   not null,
    updated_by     uuid,
    version        bigint        not null default 0
);
create index ix_emp_import_job_company on emp_import_job (company_id, created_at desc);

alter table emp_import_job enable row level security;
create policy p_emp_import_job_tenant on emp_import_job
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
