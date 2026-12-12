-- TASK-034: employee attendance_code, branch attendance locations (IP/GPS), import mappings/batches, and punches (US-20, US-21, BR-16, BR-18).

alter table emp_employee add column attendance_code varchar(50);
create unique index uq_emp_employee_attendance_code
    on emp_employee (company_id, lower(attendance_code))
    where attendance_code is not null;

create table att_location (
    id            uuid             primary key,
    group_id      uuid             not null references org_group (id),
    company_id    uuid             not null references org_company (id),
    unit_id       uuid             not null references org_unit (id) on delete cascade,
    allowed_cidrs text[]           not null default '{}'::text[],
    latitude      double precision,
    longitude     double precision,
    radius_meters int              check (radius_meters is null or radius_meters between 10 and 10000),
    created_at    timestamptz      not null,
    created_by    uuid,
    updated_at    timestamptz      not null,
    updated_by    uuid,
    version       bigint           not null default 0,
    constraint uq_att_location_unit unique (unit_id),
    constraint ck_att_location_gps check (
        (latitude is null and longitude is null and radius_meters is null)
        or (latitude between -90 and 90 and longitude between -180 and 180 and radius_meters is not null)
    )
);
create index ix_att_location_company on att_location (company_id);

create table att_import_mapping (
    id                     uuid         primary key,
    group_id               uuid         not null references org_group (id),
    company_id             uuid         not null references org_company (id),
    name                   varchar(120) not null,
    attendance_code_column varchar(100) not null,
    time_mode              varchar(10)  not null check (time_mode in ('SINGLE', 'SPLIT')),
    datetime_column        varchar(100),
    datetime_format        varchar(60),
    date_column            varchar(100),
    time_column            varchar(100),
    date_format            varchar(60),
    time_format            varchar(60),
    header_row             int          not null default 1 check (header_row >= 1),
    created_at             timestamptz  not null,
    created_by             uuid,
    updated_at             timestamptz  not null,
    updated_by             uuid,
    version                bigint       not null default 0
);
create unique index uq_att_import_mapping_name on att_import_mapping (company_id, lower(name));

create table att_import_batch (
    id                 uuid         primary key,
    group_id           uuid         not null references org_group (id),
    company_id         uuid         not null references org_company (id),
    mapping_id         uuid         references att_import_mapping (id) on delete set null,
    file_name          varchar(255) not null,
    total_rows         int          not null,
    inserted_count     int          not null,
    skipped_duplicates int          not null,
    error_count        int          not null,
    created_at         timestamptz  not null,
    created_by         uuid
);
create index ix_att_import_batch_company on att_import_batch (company_id, created_at desc);

create table att_punch (
    id              uuid             primary key,
    group_id        uuid             not null references org_group (id),
    company_id      uuid             not null references org_company (id),
    employee_id     uuid             not null references emp_employee (id) on delete cascade,
    punched_at      timestamptz      not null,
    work_date       date             not null,
    source          varchar(10)      not null check (source in ('WEB', 'FILE')),
    client_ip       varchar(64),
    latitude        double precision,
    longitude       double precision,
    import_batch_id uuid             references att_import_batch (id) on delete set null,
    created_at      timestamptz      not null,
    created_by      uuid,
    constraint uq_att_punch_emp_time unique (company_id, employee_id, punched_at)
);
create index ix_att_punch_emp_work_date on att_punch (company_id, employee_id, work_date);

alter table att_location enable row level security;
alter table att_location force row level security;
create policy att_location_isolation on att_location
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table att_import_mapping enable row level security;
alter table att_import_mapping force row level security;
create policy att_import_mapping_isolation on att_import_mapping
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table att_import_batch enable row level security;
alter table att_import_batch force row level security;
create policy att_import_batch_isolation on att_import_batch
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table att_punch enable row level security;
alter table att_punch force row level security;
create policy att_punch_isolation on att_punch
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
