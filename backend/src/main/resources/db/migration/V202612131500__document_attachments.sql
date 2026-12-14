-- TASK-060 (ADR-0022): files other modules own (asset photos, advance receipts), stored in Garage S3 after a
-- type check and a virus scan. The owning module checks who may read them; RLS keeps them inside the company.

create table doc_attachment (
    id             uuid          primary key,
    group_id       uuid          not null references org_group (id),
    company_id     uuid          not null references org_company (id),
    owner_module   varchar(40)   not null,
    storage_bucket varchar(120)  not null,
    storage_key    varchar(200)  not null,
    original_name  varchar(255)  not null,
    content_type   varchar(150)  not null,
    size_bytes     bigint        not null check (size_bytes > 0 and size_bytes <= 20971520),
    uploaded_by    uuid          not null,
    uploaded_at    timestamptz   not null,
    created_at     timestamptz   not null,
    created_by     uuid,
    updated_at     timestamptz   not null,
    updated_by     uuid,
    version        bigint        not null default 0
);
create unique index uq_doc_attachment_storage_key on doc_attachment (storage_bucket, storage_key);
create index ix_doc_attachment_company_owner on doc_attachment (company_id, owner_module);

alter table doc_attachment enable row level security;
create policy p_doc_attachment_tenant on doc_attachment
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
