-- TASK-040: company document library folders, ACLs, documents, versions, and 30-day trash (US-26, US-27, BR-24).

create table doc_folder (
    id             uuid         primary key,
    group_id       uuid         not null references org_group (id),
    company_id     uuid         not null references org_company (id),
    parent_id      uuid         references doc_folder (id),
    name           varchar(120) not null,
    inherit_parent boolean      not null default true,
    created_at     timestamptz  not null,
    created_by     uuid,
    updated_at     timestamptz  not null,
    updated_by     uuid,
    version        bigint       not null default 0
);
create unique index uq_doc_folder_parent_name
    on doc_folder (company_id, coalesce(parent_id, '00000000-0000-0000-0000-000000000000'::uuid), lower(name));
create index ix_doc_folder_company_parent on doc_folder (company_id, parent_id);

create table doc_folder_acl (
    id          uuid        primary key,
    group_id    uuid        not null references org_group (id),
    company_id  uuid        not null references org_company (id),
    folder_id   uuid        not null references doc_folder (id) on delete cascade,
    target_type varchar(20) not null check (target_type in ('ALL_COMPANY', 'ROLE', 'UNIT')),
    target_id   uuid,
    permission  varchar(20) not null check (permission in ('VIEW', 'UPLOAD', 'MANAGE')),
    created_at  timestamptz not null,
    created_by  uuid,
    updated_at  timestamptz not null,
    updated_by  uuid,
    version     bigint      not null default 0
);
create unique index uq_doc_folder_acl_target
    on doc_folder_acl (folder_id, target_type, coalesce(target_id, '00000000-0000-0000-0000-000000000000'::uuid));
create index ix_doc_folder_acl_folder on doc_folder_acl (folder_id);

create table doc_library_document (
    id              uuid         primary key,
    group_id        uuid         not null references org_group (id),
    company_id      uuid         not null references org_company (id),
    folder_id       uuid         not null references doc_folder (id),
    name            varchar(255) not null,
    current_version int          not null default 1 check (current_version >= 1),
    deleted_at      timestamptz,
    deleted_by      uuid,
    created_at      timestamptz  not null,
    created_by      uuid,
    updated_at      timestamptz  not null,
    updated_by      uuid,
    version         bigint       not null default 0
);
create unique index uq_doc_library_active_name
    on doc_library_document (folder_id, lower(name)) where deleted_at is null;
create index ix_doc_library_folder on doc_library_document (company_id, folder_id, updated_at desc)
    where deleted_at is null;
create index ix_doc_library_trash on doc_library_document (company_id, deleted_at desc)
    where deleted_at is not null;

create table doc_library_version (
    id             uuid         primary key,
    group_id       uuid         not null references org_group (id),
    company_id     uuid         not null references org_company (id),
    document_id    uuid         not null references doc_library_document (id) on delete cascade,
    version_number int          not null check (version_number >= 1),
    storage_bucket varchar(120) not null,
    storage_key    varchar(200) not null,
    original_name  varchar(255) not null,
    content_type   varchar(150) not null,
    size_bytes     bigint       not null check (size_bytes > 0 and size_bytes <= 20971520),
    uploaded_by    uuid         not null,
    uploaded_at    timestamptz  not null,
    created_at     timestamptz  not null,
    created_by     uuid,
    updated_at     timestamptz  not null,
    updated_by     uuid,
    version        bigint       not null default 0
);
create unique index uq_doc_library_version_num on doc_library_version (document_id, version_number);
create index ix_doc_library_version_key on doc_library_version (storage_bucket, storage_key);

alter table doc_folder enable row level security;
create policy p_doc_folder_tenant on doc_folder
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table doc_folder_acl enable row level security;
create policy p_doc_folder_acl_tenant on doc_folder_acl
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table doc_library_document enable row level security;
create policy p_doc_library_document_tenant on doc_library_document
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table doc_library_version enable row level security;
create policy p_doc_library_version_tenant on doc_library_version
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
