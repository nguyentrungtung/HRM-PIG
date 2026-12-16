-- TASK-071 (US-42, US-43, UC-25, UC-26, BR-34, BR-35):
-- correspondence registers, incoming/outgoing letters, incoming assignments, and notification kinds.

create table cor_register (
    id             uuid         primary key,
    group_id       uuid         not null references org_group (id),
    company_id     uuid         not null references org_company (id),
    direction      varchar(10)  not null check (direction in ('INCOMING', 'OUTGOING')),
    name           varchar(100) not null,
    code           varchar(30),
    year           integer      not null check (year between 2000 and 2100),
    current_number integer      not null default 0 check (current_number >= 0),
    active         boolean      not null default true,
    is_default     boolean      not null default false,
    created_at     timestamptz  not null,
    created_by     uuid,
    updated_at     timestamptz  not null,
    updated_by     uuid,
    version        bigint       not null default 0
);
create unique index uq_cor_register_name
    on cor_register (company_id, direction, year, lower(name));
create unique index uq_cor_register_default
    on cor_register (company_id, direction, year) where is_default and active;
create index ix_cor_register_company_dir_year
    on cor_register (company_id, direction, year, active);

create table cor_letter (
    id                      uuid         primary key,
    group_id                uuid         not null references org_group (id),
    company_id              uuid         not null references org_company (id),
    register_id             uuid         not null references cor_register (id),
    direction               varchar(10)  not null check (direction in ('INCOMING', 'OUTGOING')),
    year                    integer      not null check (year between 2000 and 2100),
    number                  integer      check (number > 0),
    formatted_number        varchar(50),
    subject                 varchar(500) not null,
    content                 text,
    original_number         varchar(100),
    document_date           date,
    received_date           date,
    sender                  varchar(255),
    recipient               varchar(255),
    author_employee_id      uuid,
    author_account_id       uuid,
    author_unit_id          uuid,
    author_name             varchar(200),
    workflow_request_id     uuid,
    last_rejection_reason   varchar(500),
    numbered_at             timestamptz,
    published_at            timestamptz,
    published_by_account_id uuid,
    published_by_name       varchar(200),
    draft_attachment_id     uuid,
    draft_attachment_name   varchar(255),
    scan_attachment_id      uuid,
    scan_attachment_name    varchar(255),
    status                  varchar(20)  not null check (status in (
                                'NEW', 'IN_PROGRESS', 'COMPLETED',
                                'DRAFT', 'PENDING_APPROVAL', 'NUMBERED', 'PUBLISHED', 'CANCELLED')),
    created_at              timestamptz  not null,
    created_by              uuid,
    updated_at              timestamptz  not null,
    updated_by              uuid,
    version                 bigint       not null default 0,
    constraint ck_cor_letter_direction_state check (
        (direction = 'INCOMING' and status in ('NEW', 'IN_PROGRESS', 'COMPLETED') and number is not null)
        or (direction = 'OUTGOING' and (
            (status in ('DRAFT', 'PENDING_APPROVAL', 'CANCELLED') and number is null)
            or (status in ('NUMBERED', 'PUBLISHED') and number is not null))))
);
create unique index uq_cor_letter_register_year_number
    on cor_letter (register_id, year, number) where number is not null;
create unique index uq_cor_letter_workflow_request
    on cor_letter (workflow_request_id) where workflow_request_id is not null;
create index ix_cor_letter_company_dir_status
    on cor_letter (company_id, direction, year, status, created_at desc);
create index ix_cor_letter_author
    on cor_letter (company_id, author_account_id) where author_account_id is not null;

create table cor_assignment (
    id                      uuid          primary key,
    group_id                uuid          not null references org_group (id),
    company_id              uuid          not null references org_company (id),
    letter_id               uuid          not null references cor_letter (id) on delete cascade,
    position                integer       not null check (position >= 1),
    assigned_by_account_id  uuid          not null,
    assigned_by_name        varchar(200)  not null,
    assignee_employee_id    uuid          not null,
    assignee_account_id     uuid          not null,
    assignee_unit_id        uuid          not null,
    assignee_name           varchar(200)  not null,
    instruction             varchar(1000) not null,
    due_date                date          not null,
    status                  varchar(12)   not null check (status in ('PENDING', 'COMPLETED')),
    result_note             varchar(1000),
    completed_at            timestamptz,
    completed_by_account_id uuid,
    reminded_at             timestamptz,
    created_at              timestamptz   not null,
    created_by              uuid,
    updated_at              timestamptz   not null,
    updated_by              uuid,
    version                 bigint        not null default 0
);
create unique index uq_cor_assignment_letter_pos on cor_assignment (letter_id, position);
create index ix_cor_assignment_assignee
    on cor_assignment (company_id, assignee_account_id, status);
create index ix_cor_assignment_overdue
    on cor_assignment (due_date) where status = 'PENDING' and reminded_at is null;

alter table cor_register enable row level security;
create policy p_cor_register_tenant on cor_register
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table cor_letter enable row level security;
create policy p_cor_letter_tenant on cor_letter
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table cor_assignment enable row level security;
create policy p_cor_assignment_tenant on cor_assignment
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table ntf_notification
    drop constraint if exists ntf_notification_kind_check;

alter table ntf_notification
    add constraint ntf_notification_kind_check check (kind in (
        'REQUEST_ASSIGNED',
        'REQUEST_REMINDER',
        'REQUEST_APPROVED',
        'REQUEST_REJECTED',
        'ANNOUNCEMENT',
        'EVENT_REMINDER',
        'CORRESPONDENCE_ASSIGNED',
        'CORRESPONDENCE_REMINDER'));
