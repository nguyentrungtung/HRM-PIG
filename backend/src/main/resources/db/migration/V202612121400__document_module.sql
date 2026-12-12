-- TASK-038: document types and employee documents stored in Garage S3 (US-24, US-25, BR-22, BR-23).

create table doc_type (
    id              uuid         primary key,
    group_id        uuid         not null references org_group (id),
    company_id      uuid         not null references org_company (id),
    code            varchar(64)  not null,
    name            varchar(200) not null,
    sensitive       boolean      not null default false,
    requires_expiry boolean      not null default false,
    active          boolean      not null default true,
    created_at      timestamptz  not null,
    created_by      uuid,
    updated_at      timestamptz  not null,
    updated_by      uuid,
    version         bigint       not null default 0
);
create unique index uq_doc_type_company_code on doc_type (company_id, code);
create index ix_doc_type_company_active on doc_type (company_id, active);

create table doc_file (
    id                 uuid          primary key,
    group_id           uuid          not null references org_group (id),
    company_id         uuid          not null references org_company (id),
    employee_id        uuid          not null,
    doc_type_id        uuid          not null references doc_type (id),
    storage_bucket     varchar(120)  not null,
    storage_key        varchar(200)  not null,
    original_name      varchar(255)  not null,
    content_type       varchar(150)  not null,
    size_bytes         bigint        not null check (size_bytes > 0 and size_bytes <= 20971520),
    issued_date        date,
    expires_at         date,
    note               varchar(1000),
    uploaded_by        uuid          not null,
    uploaded_at        timestamptz   not null,
    expiry_notified_at timestamptz,
    created_at         timestamptz   not null,
    created_by         uuid,
    updated_at         timestamptz   not null,
    updated_by         uuid,
    version            bigint        not null default 0
);
create unique index uq_doc_file_storage_key on doc_file (storage_bucket, storage_key);
create index ix_doc_file_employee on doc_file (company_id, employee_id, uploaded_at desc);
create index ix_doc_file_expires_at on doc_file (company_id, expires_at) where expires_at is not null;

alter table doc_type enable row level security;
create policy p_doc_type_tenant on doc_type
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table doc_file enable row level security;
create policy p_doc_file_tenant on doc_file
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
