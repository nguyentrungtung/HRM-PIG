-- TASK-069 (US-44, US-45, BR-36): company/personal calendar events and target attendees.

create table cal_event (
    id                           uuid          primary key,
    group_id                     uuid          not null references org_group (id),
    company_id                   uuid          not null references org_company (id),
    scope                        varchar(16)   not null check (scope in ('COMPANY', 'PERSONAL')),
    owner_account_id             uuid          not null,
    title                        varchar(200)  not null,
    description                  varchar(2000),
    location                     varchar(200),
    start_at                     timestamptz   not null,
    end_at                       timestamptz   not null,
    all_day                      boolean       not null default false,
    recurrence_rule              varchar(16)   not null default 'NONE'
        check (recurrence_rule in ('NONE', 'DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY')),
    recurrence_until             date,
    remind_minutes_before        integer       check (remind_minutes_before between 0 and 10080),
    audience_type                varchar(16)   not null check (audience_type in ('SELF', 'COMPANY', 'TARGETED')),
    last_reminded_occurrence_at  timestamptz,
    created_at                   timestamptz   not null,
    created_by                   uuid,
    updated_at                   timestamptz   not null,
    updated_by                   uuid,
    version                      bigint        not null default 0,
    constraint ck_cal_event_time check (end_at >= start_at),
    constraint ck_cal_event_audience check (
        (scope = 'PERSONAL' and audience_type = 'SELF')
        or (scope = 'COMPANY' and audience_type in ('COMPANY', 'TARGETED')))
);

create index ix_cal_event_company_scope_start
    on cal_event (company_id, scope, start_at);
create index ix_cal_event_owner_start
    on cal_event (company_id, owner_account_id, start_at);
create index ix_cal_event_reminder_scan
    on cal_event (start_at)
    where remind_minutes_before is not null;

create table cal_attendee (
    id          uuid         primary key,
    group_id    uuid         not null references org_group (id),
    company_id  uuid         not null references org_company (id),
    event_id    uuid         not null references cal_event (id) on delete cascade,
    target_type varchar(16)  not null check (target_type in ('UNIT', 'EMPLOYEE')),
    target_id   uuid         not null,
    constraint uq_cal_attendee_target unique (event_id, target_type, target_id)
);

create index ix_cal_attendee_event
    on cal_attendee (event_id);
create index ix_cal_attendee_target
    on cal_attendee (company_id, target_type, target_id);

alter table cal_event enable row level security;
create policy p_cal_event_tenant on cal_event
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table cal_attendee enable row level security;
create policy p_cal_attendee_tenant on cal_attendee
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
