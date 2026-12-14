-- TASK-060: asset types with a code prefix, assets with a holder or a location, and their append-only history
-- (US-37, US-39, BR-31; simple flow confirmed 2026-12-13: no handover record, no stocktake).

create table ast_asset_type (
    id          uuid          primary key,
    group_id    uuid          not null references org_group (id),
    company_id  uuid          not null references org_company (id),
    name        varchar(100)  not null,
    code_prefix varchar(6)    not null check (code_prefix ~ '^[A-Z0-9]{2,6}$'),
    next_seq    integer       not null default 1 check (next_seq > 0),
    active      boolean       not null default true,
    created_at  timestamptz   not null,
    created_by  uuid,
    updated_at  timestamptz   not null,
    updated_by  uuid,
    version     bigint        not null default 0
);
create unique index uq_ast_asset_type_prefix on ast_asset_type (company_id, code_prefix);

create table ast_asset (
    id                  uuid          primary key,
    group_id            uuid          not null references org_group (id),
    company_id          uuid          not null references org_company (id),
    type_id             uuid          not null references ast_asset_type (id),
    code                varchar(40)   not null,
    name                varchar(200)  not null,
    serial              varchar(100),
    value               bigint        check (value >= 0),
    purchase_date       date,
    supplier            varchar(200),
    status              varchar(12)   not null check (status in ('IN_STOCK', 'IN_USE', 'BROKEN', 'LOST', 'DISPOSED')),
    holder_employee_id  uuid          references emp_employee (id),
    location_unit_id    uuid          references org_unit (id),
    location_note       varchar(200),
    since               date,
    photo_attachment_id uuid          references doc_attachment (id),
    note                varchar(1000),
    source_ref          varchar(100),
    created_at          timestamptz   not null,
    created_by          uuid,
    updated_at          timestamptz   not null,
    updated_by          uuid,
    version             bigint        not null default 0,
    -- a holder or a location, never both; only an asset in use has one (BR-31)
    constraint ck_ast_asset_one_place check (holder_employee_id is null or location_unit_id is null),
    constraint ck_ast_asset_place_in_use check (
        (status = 'IN_USE') = (holder_employee_id is not null or location_unit_id is not null))
);
create unique index uq_ast_asset_code on ast_asset (company_id, upper(code));
create index ix_ast_asset_company_status on ast_asset (company_id, status);
create index ix_ast_asset_holder on ast_asset (holder_employee_id) where holder_employee_id is not null;
create index ix_ast_asset_location on ast_asset (company_id, location_unit_id) where location_unit_id is not null;

create table ast_asset_event (
    id                 uuid          primary key,
    group_id           uuid          not null references org_group (id),
    company_id         uuid          not null references org_company (id),
    asset_id           uuid          not null references ast_asset (id),
    action             varchar(16)   not null check (action in ('CREATED', 'ASSIGNED', 'RETURNED', 'STATUS_CHANGED')),
    status             varchar(12)   not null,
    holder_employee_id uuid,
    location_unit_id   uuid,
    location_note      varchar(200),
    condition          varchar(8)    check (condition in ('GOOD', 'BROKEN', 'LOST')),
    event_date         date          not null,
    actor_account_id   uuid          not null,
    actor_email        varchar(255)  not null,
    note               varchar(500),
    created_at         timestamptz   not null
);
create index ix_ast_asset_event_asset on ast_asset_event (asset_id, created_at desc);

-- history is never changed or deleted (BR-31)
create function ast_asset_event_append_only() returns trigger
    language plpgsql as $$
begin
    raise exception 'ast_asset_event is append-only';
end;
$$;
create trigger tg_ast_asset_event_append_only
    before update or delete on ast_asset_event
    for each row execute function ast_asset_event_append_only();

alter table ast_asset_type enable row level security;
create policy p_ast_asset_type_tenant on ast_asset_type
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table ast_asset enable row level security;
create policy p_ast_asset_tenant on ast_asset
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table ast_asset_event enable row level security;
create policy p_ast_asset_event_tenant on ast_asset_event
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
