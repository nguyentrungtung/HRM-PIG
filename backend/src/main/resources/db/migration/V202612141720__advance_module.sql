-- TASK-061 (US-54, US-55, BR-45, ADR-0022): purchasing advance requests, disbursements,
-- settlements with receipts, and company settlement-deadline settings.

create table adv_settings (
    id              uuid        primary key,
    group_id        uuid        not null references org_group (id),
    company_id      uuid        not null references org_company (id),
    settlement_days integer     not null default 15 check (settlement_days between 1 and 365),
    created_at      timestamptz not null,
    created_by      uuid,
    updated_at      timestamptz not null,
    updated_by      uuid,
    version         bigint      not null default 0
);
create unique index uq_adv_settings_company on adv_settings (company_id);

create table adv_code_counter (
    company_id uuid    not null references org_company (id),
    year       integer not null,
    group_id   uuid    not null references org_group (id),
    last_value bigint  not null default 0,
    primary key (company_id, year)
);

create table adv_advance (
    id                      uuid          primary key,
    group_id                uuid          not null references org_group (id),
    company_id              uuid          not null references org_company (id),
    code                    varchar(30)   not null,
    workflow_request_id     uuid          not null,
    submitter_employee_id   uuid          not null,
    submitter_account_id    uuid          not null,
    submitter_unit_id       uuid          not null,
    submitter_name          varchar(200)  not null,
    category                varchar(20)   not null check (category in ('STATIONERY', 'SUPPLIES', 'FEES', 'EQUIPMENT', 'OTHER')),
    purpose                 varchar(500)  not null,
    requested_amount        bigint        not null check (requested_amount > 0),
    needed_date             date,
    note                    varchar(1000),
    status                  varchar(25)   not null check (status in (
                                'PENDING_APPROVAL', 'PENDING_DISBURSEMENT', 'DISBURSED',
                                'PENDING_CONFIRMATION', 'SETTLED', 'REJECTED', 'CANCELLED')),
    rejection_reason        varchar(500),
    disbursed_amount        bigint        check (disbursed_amount > 0),
    disbursed_date          date,
    disbursement_method     varchar(20)   check (disbursement_method in ('CASH', 'BANK_TRANSFER')),
    disbursed_by_account_id uuid,
    disbursed_by_name       varchar(200),
    disbursement_note       varchar(500),
    settlement_due_date     date,
    total_spent             bigint        check (total_spent >= 0),
    difference_amount       bigint,
    settlement_submitted_at timestamptz,
    return_reason           varchar(500),
    settled_at              timestamptz,
    settled_by_account_id   uuid,
    settled_by_name         varchar(200),
    settlement_method       varchar(20)   check (settlement_method in ('CASH', 'BANK_TRANSFER')),
    settlement_note         varchar(500),
    created_at              timestamptz   not null,
    created_by              uuid,
    updated_at              timestamptz   not null,
    updated_by              uuid,
    version                 bigint        not null default 0
);
create unique index uq_adv_advance_code on adv_advance (company_id, code);
create unique index uq_adv_advance_request on adv_advance (workflow_request_id);
create index ix_adv_advance_company_status on adv_advance (company_id, status, created_at desc);
create index ix_adv_advance_submitter on adv_advance (company_id, submitter_employee_id, status);

create table adv_settlement_line (
    id                    uuid         primary key,
    advance_id            uuid         not null references adv_advance (id) on delete cascade,
    position              integer      not null,
    description           varchar(300) not null,
    purchase_date         date         not null,
    amount                bigint       not null check (amount > 0),
    receipt_attachment_id uuid,
    receipt_name          varchar(255),
    no_receipt_reason     varchar(500),
    asset_id              uuid,
    asset_code            varchar(40),
    constraint ck_adv_line_receipt_or_reason check (
        receipt_attachment_id is not null
        or (no_receipt_reason is not null and btrim(no_receipt_reason) <> ''))
);
create unique index uq_adv_settlement_line_pos on adv_settlement_line (advance_id, position);

create table adv_receipt (
    id            uuid         primary key,
    group_id      uuid         not null references org_group (id),
    company_id    uuid         not null references org_company (id),
    advance_id    uuid         not null references adv_advance (id) on delete cascade,
    attachment_id uuid         not null unique,
    original_name varchar(255) not null,
    content_type  varchar(100) not null,
    size_bytes    bigint       not null check (size_bytes > 0),
    uploaded_by   uuid         not null,
    created_at    timestamptz  not null
);
create index ix_adv_receipt_advance on adv_receipt (advance_id);

alter table adv_settings enable row level security;
create policy p_adv_settings_tenant on adv_settings
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table adv_code_counter enable row level security;
create policy p_adv_code_counter_tenant on adv_code_counter
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table adv_advance enable row level security;
create policy p_adv_advance_tenant on adv_advance
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table adv_settlement_line enable row level security;
create policy p_adv_settlement_line_tenant on adv_settlement_line
    using (exists (select 1 from adv_advance a where a.id = advance_id))
    with check (exists (select 1 from adv_advance a where a.id = advance_id));

alter table adv_receipt enable row level security;
create policy p_adv_receipt_tenant on adv_receipt
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
