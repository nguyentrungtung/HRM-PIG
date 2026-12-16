-- TASK-030 (US-17, BR-19): in-app notifications, email delivery state, and internal announcements.

create table ntf_announcement (
    id                uuid         primary key,
    group_id          uuid         not null references org_group (id),
    company_id        uuid         not null references org_company (id),
    title             varchar(200) not null,
    content           text         not null,
    target_type       varchar(12)  not null check (target_type in ('COMPANY', 'UNIT')),
    target_unit_id    uuid,
    target_unit_name  varchar(200),
    author_account_id uuid         not null,
    author_name       varchar(200) not null,
    published_at      timestamptz  not null,
    recipient_count   integer      not null check (recipient_count >= 0),
    created_at        timestamptz  not null,
    created_by        uuid,
    updated_at        timestamptz  not null,
    updated_by        uuid,
    version           bigint       not null default 0,
    constraint ck_ntf_announcement_target check (
        (target_type = 'COMPANY' and target_unit_id is null)
        or (target_type = 'UNIT' and target_unit_id is not null))
);

create index ix_ntf_announcement_company_published
    on ntf_announcement (company_id, published_at desc);

create table ntf_announcement_attachment (
    announcement_id uuid         not null references ntf_announcement (id) on delete cascade,
    attachment_id   uuid         not null,
    original_name   varchar(255) not null,
    content_type    varchar(100) not null,
    size_bytes      bigint       not null check (size_bytes > 0),
    primary key (announcement_id, attachment_id)
);

create table ntf_notification (
    id                   uuid         primary key,
    group_id             uuid         not null references org_group (id),
    company_id           uuid         not null references org_company (id),
    recipient_account_id uuid         not null,
    kind                 varchar(30)  not null check (kind in (
        'REQUEST_ASSIGNED', 'REQUEST_REMINDER', 'REQUEST_APPROVED', 'REQUEST_REJECTED', 'ANNOUNCEMENT')),
    title                varchar(200) not null,
    body                 varchar(500) not null,
    link                 varchar(300) not null,
    reference_id         uuid,
    announcement_id      uuid         references ntf_announcement (id) on delete cascade,
    read_at              timestamptz,
    email_sent_at        timestamptz,
    created_at           timestamptz  not null,
    created_by           uuid,
    updated_at           timestamptz  not null,
    updated_by           uuid,
    version              bigint       not null default 0
);

create index ix_ntf_notification_recipient
    on ntf_notification (company_id, recipient_account_id, created_at desc);
create index ix_ntf_notification_unread
    on ntf_notification (company_id, recipient_account_id)
    where read_at is null;
create index ix_ntf_notification_announcement_read
    on ntf_notification (announcement_id, read_at);

alter table ntf_announcement enable row level security;
create policy p_ntf_announcement_tenant on ntf_announcement
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table ntf_announcement_attachment enable row level security;
create policy p_ntf_announcement_attachment_tenant on ntf_announcement_attachment
    using (exists (select 1 from ntf_announcement a where a.id = announcement_id))
    with check (exists (select 1 from ntf_announcement a where a.id = announcement_id));

alter table ntf_notification enable row level security;
create policy p_ntf_notification_tenant on ntf_notification
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
