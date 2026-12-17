-- TASK-070 (US-40, US-41, UC-24, BR-33): meeting rooms and room bookings.
-- Two live bookings (PENDING holds the slot, CONFIRMED) of one room never overlap: the
-- exclusion constraint guards it even for concurrent requests (SOLUTION.md §7b).

create table cal_room (
    id                 uuid          primary key,
    group_id           uuid          not null references org_group (id),
    company_id         uuid          not null references org_company (id),
    name               varchar(120)  not null,
    capacity           integer       not null check (capacity between 1 and 1000),
    equipment          varchar(500),
    location           varchar(200),
    requires_approval  boolean       not null default false,
    active             boolean       not null default true,
    created_at         timestamptz   not null,
    created_by         uuid,
    updated_at         timestamptz   not null,
    updated_by         uuid,
    version            bigint        not null default 0
);

create unique index uq_cal_room_company_name on cal_room (company_id, lower(name));

create table cal_booking (
    id                  uuid          primary key,
    group_id            uuid          not null references org_group (id),
    company_id          uuid          not null references org_company (id),
    room_id             uuid          not null references cal_room (id),
    title               varchar(200)  not null,
    description         varchar(2000),
    booker_account_id   uuid          not null,
    booker_employee_id  uuid          not null,
    start_at            timestamptz   not null,
    end_at              timestamptz   not null,
    status              varchar(16)   not null
        check (status in ('PENDING', 'CONFIRMED', 'REJECTED', 'CANCELLED')),
    request_id          uuid,
    event_id            uuid          references cal_event (id) on delete set null,
    rejection_reason    varchar(1000),
    created_at          timestamptz   not null,
    created_by          uuid,
    updated_at          timestamptz   not null,
    updated_by          uuid,
    version             bigint        not null default 0,
    constraint ck_cal_booking_time check (end_at > start_at),
    constraint ex_cal_booking_room_overlap exclude using gist (
        room_id with =,
        tstzrange(start_at, end_at, '[)') with &&
    ) where (status in ('PENDING', 'CONFIRMED'))
);

create index ix_cal_booking_company_start on cal_booking (company_id, start_at);
create index ix_cal_booking_booker_start on cal_booking (company_id, booker_account_id, start_at);
create unique index uq_cal_booking_request on cal_booking (request_id) where request_id is not null;

create table cal_booking_attendee (
    id           uuid  primary key,
    group_id     uuid  not null references org_group (id),
    company_id   uuid  not null references org_company (id),
    booking_id   uuid  not null references cal_booking (id) on delete cascade,
    employee_id  uuid  not null,
    constraint uq_cal_booking_attendee unique (booking_id, employee_id)
);

create index ix_cal_booking_attendee_employee on cal_booking_attendee (company_id, employee_id);

alter table cal_event add column booking_id uuid;
create unique index uq_cal_event_booking on cal_event (booking_id) where booking_id is not null;

alter table cal_room enable row level security;
create policy p_cal_room_tenant on cal_room
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table cal_booking enable row level security;
create policy p_cal_booking_tenant on cal_booking
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table cal_booking_attendee enable row level security;
create policy p_cal_booking_attendee_tenant on cal_booking_attendee
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
