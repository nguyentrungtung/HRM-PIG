-- TASK-072 (US-46, US-47, UC-28, BR-37): onboarding & offboarding checklist templates,
-- generated employee checklists, and checklist items (including simple asset returns via AssetFacade).

create table onb_template (
    id                   uuid         primary key,
    group_id             uuid         not null references org_group (id),
    company_id           uuid         not null references org_company (id),
    kind                 varchar(12)  not null check (kind in ('ONBOARDING', 'OFFBOARDING')),
    name                 varchar(100) not null,
    description          varchar(500),
    active               boolean      not null default true,
    is_default           boolean      not null default false,
    asset_return_role_id uuid,
    items                jsonb        not null default '[]',
    created_at           timestamptz  not null,
    created_by           uuid,
    updated_at           timestamptz  not null,
    updated_by           uuid,
    version              bigint       not null default 0
);
create unique index uq_onb_template_name on onb_template (company_id, kind, lower(name));
create unique index uq_onb_template_default on onb_template (company_id, kind) where is_default and active;
create index ix_onb_template_company_kind on onb_template (company_id, kind, active);

create table onb_checklist (
    id                   uuid         primary key,
    group_id             uuid         not null references org_group (id),
    company_id           uuid         not null references org_company (id),
    employee_id          uuid         not null references emp_employee (id),
    template_id          uuid         references onb_template (id),
    kind                 varchar(12)  not null check (kind in ('ONBOARDING', 'OFFBOARDING')),
    reference_date       date         not null,
    status               varchar(12)  not null check (status in ('OPEN', 'CLOSED', 'CANCELLED')),
    closed_at            timestamptz,
    closed_by_account_id uuid,
    closed_by_email      varchar(255),
    created_at           timestamptz  not null,
    created_by           uuid,
    updated_at           timestamptz  not null,
    updated_by           uuid,
    version              bigint       not null default 0
);
create unique index uq_onb_checklist_active on onb_checklist (employee_id, kind) where status <> 'CANCELLED';
create index ix_onb_checklist_company_kind_status
    on onb_checklist (company_id, kind, status, reference_date desc);
create index ix_onb_checklist_employee on onb_checklist (employee_id, kind);

create table onb_item (
    id                      uuid         primary key,
    group_id                uuid         not null references org_group (id),
    company_id              uuid         not null references org_company (id),
    checklist_id            uuid         not null references onb_checklist (id) on delete cascade,
    position                integer      not null check (position >= 0),
    source_kind             varchar(16)  not null check (source_kind in ('TEMPLATE', 'ASSET_RETURN', 'MANUAL')),
    title                   varchar(200) not null,
    description             varchar(500),
    assignee_kind           varchar(10)  not null check (assignee_kind in ('ROLE', 'EMPLOYEE')),
    assignee_role_id        uuid,
    assignee_employee_id    uuid,
    asset_id                uuid,
    asset_code              varchar(40),
    due_date                date         not null,
    status                  varchar(10)  not null check (status in ('PENDING', 'DONE', 'SKIPPED')),
    completed_at            timestamptz,
    completed_by_account_id uuid,
    completed_by_email      varchar(255),
    note                    varchar(500),
    skip_reason             varchar(500),
    created_at              timestamptz  not null,
    created_by              uuid,
    updated_at              timestamptz  not null,
    updated_by              uuid,
    version                 bigint       not null default 0,
    constraint ck_onb_item_assignee check (
        (assignee_kind = 'ROLE' and assignee_role_id is not null and assignee_employee_id is null)
        or (assignee_kind = 'EMPLOYEE' and assignee_employee_id is not null and assignee_role_id is null)),
    constraint ck_onb_item_skip_reason check (
        (status = 'SKIPPED') = (skip_reason is not null and btrim(skip_reason) <> '')),
    constraint ck_onb_item_asset check (
        (source_kind = 'ASSET_RETURN') = (asset_id is not null))
);
create unique index uq_onb_item_checklist_asset
    on onb_item (checklist_id, asset_id) where asset_id is not null;
create index ix_onb_item_checklist_pos on onb_item (checklist_id, position);
create index ix_onb_item_assignee_emp
    on onb_item (company_id, assignee_employee_id, status) where assignee_employee_id is not null;
create index ix_onb_item_assignee_role
    on onb_item (company_id, assignee_role_id, status) where assignee_role_id is not null;

alter table onb_template enable row level security;
create policy p_onb_template_tenant on onb_template
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table onb_checklist enable row level security;
create policy p_onb_checklist_tenant on onb_checklist
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table onb_item enable row level security;
create policy p_onb_item_tenant on onb_item
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
