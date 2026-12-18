-- TASK-076 (US-34, US-35, US-36, UC-20, UC-21, BR-29, BR-30, ADR-0005, ADR-0013):
-- Payroll runs, AES-256-GCM encrypted payslips, flexible bank export templates,
-- plus PAYROLL_RUN workflow template and PAYSLIP_PUBLISHED notification kind.

do $$
declare
    cname text;
begin
    for cname in
        select conname
        from pg_constraint
        where conrelid = 'wf_request_type'::regclass
          and contype = 'c'
          and pg_get_constraintdef(oid) like '%template_code%'
    loop
        execute format('alter table wf_request_type drop constraint %I', cname);
    end loop;
end $$;

alter table wf_request_type
    add constraint ck_wf_request_type_template_code
        check (template_code in ('ANNUAL_LEAVE', 'UNPAID_LEAVE', 'STATUTORY_LEAVE',
                                 'LATE_EARLY', 'ATTENDANCE_EXPLANATION', 'OVERTIME',
                                 'BUSINESS_TRIP', 'ADVANCE_PURCHASE', 'OUTGOING_LETTER',
                                 'MEETING_ROOM_BOOKING', 'PAYROLL_RUN'));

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
        'CORRESPONDENCE_REMINDER',
        'PAYSLIP_PUBLISHED'));

create table pay_run (
    id                      uuid         primary key,
    group_id                uuid         not null references org_group (id),
    company_id              uuid         not null references org_company (id),
    month                   date         not null,
    status                  varchar(20)  not null check (status in ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'CLOSED')),
    calc_status             varchar(20)  not null check (calc_status in ('PENDING', 'CALCULATING', 'READY', 'FAILED')),
    calc_generation         integer      not null default 1 check (calc_generation >= 1),
    total_employees         integer      not null default 0 check (total_employees >= 0),
    processed_employees     integer      not null default 0 check (processed_employees >= 0),
    calc_error              varchar(500),
    timesheet_id            uuid         not null,
    timesheet_version       integer      not null check (timesheet_version >= 1),
    formula_set_id          uuid         not null references pay_formula_set (id),
    formula_version         integer      not null check (formula_version >= 1),
    insurance_table_id      uuid         references pay_tax_table (id),
    pit_table_id            uuid         references pay_tax_table (id),
    deduction_table_id      uuid         references pay_tax_table (id),
    config_snapshot         jsonb        not null,
    total_gross             bigint       not null default 0,
    total_insurance         bigint       not null default 0,
    total_pit               bigint       not null default 0,
    total_net               bigint       not null default 0,
    workflow_request_id     uuid,
    submitted_by_account_id uuid,
    submitted_by_name       varchar(200),
    submitted_at            timestamptz,
    approved_at             timestamptz,
    closed_at               timestamptz,
    closed_by_account_id    uuid,
    closed_by_name          varchar(200),
    last_rejection_reason   varchar(500),
    last_reopen_reason      varchar(500),
    reopened_at             timestamptz,
    reopened_by_name        varchar(200),
    reopen_count            integer      not null default 0 check (reopen_count >= 0),
    created_at              timestamptz  not null,
    created_by              uuid,
    updated_at              timestamptz  not null,
    updated_by              uuid,
    version                 bigint       not null default 0,
    constraint uq_pay_run_company_month unique (company_id, month)
);

create index ix_pay_run_company_month
    on pay_run (company_id, month desc);
create index ix_pay_run_workflow_request
    on pay_run (workflow_request_id)
    where workflow_request_id is not null;

alter table pay_run enable row level security;
alter table pay_run force row level security;
create policy p_pay_run_tenant on pay_run
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

create table pay_payslip (
    id                     uuid          primary key,
    group_id               uuid          not null references org_group (id),
    company_id             uuid          not null references org_company (id),
    pay_run_id             uuid          not null references pay_run (id) on delete cascade,
    employee_id            uuid          not null,
    account_id             uuid,
    unit_id                uuid          not null,
    employee_code          varchar(50)   not null,
    employee_name          varchar(200)  not null,
    unit_name              varchar(200),
    missing_salary_profile boolean       not null default false,
    work_units             numeric(6, 2) not null default 0,
    paid_units             numeric(6, 2) not null default 0,
    standard_units         numeric(6, 2) not null default 0,
    bank_name              varchar(120),
    bank_branch            varchar(120),
    adjustment_note        varchar(500),
    bonus_amount           bytea         not null,
    other_deduction_amount bytea         not null,
    gross_amount           bytea         not null,
    insurance_amount       bytea         not null,
    taxable_income_amount  bytea         not null,
    pit_amount             bytea         not null,
    net_amount             bytea         not null,
    bank_account           bytea,
    detail_payload         bytea         not null,
    created_at             timestamptz   not null,
    created_by             uuid,
    updated_at             timestamptz   not null,
    updated_by             uuid,
    version                bigint        not null default 0,
    constraint uq_pay_payslip_run_employee unique (pay_run_id, employee_id)
);

create index ix_pay_payslip_run_code
    on pay_payslip (pay_run_id, employee_code);
create index ix_pay_payslip_company_employee
    on pay_payslip (company_id, employee_id);

alter table pay_payslip enable row level security;
alter table pay_payslip force row level security;
create policy p_pay_payslip_tenant on pay_payslip
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

create table pay_bank_export_template (
    id                    uuid         primary key,
    group_id              uuid         not null references org_group (id),
    company_id            uuid         not null references org_company (id),
    name                  varchar(120) not null,
    bank_code             varchar(40),
    is_default            boolean      not null default false,
    transfer_note_pattern varchar(200) not null,
    columns               jsonb        not null,
    created_at            timestamptz  not null,
    created_by            uuid,
    updated_at            timestamptz  not null,
    updated_by            uuid,
    version               bigint       not null default 0
);

create unique index uq_pay_bank_export_template_name
    on pay_bank_export_template (company_id, lower(name));
create unique index uq_pay_bank_export_template_default
    on pay_bank_export_template (company_id)
    where is_default = true;

alter table pay_bank_export_template enable row level security;
alter table pay_bank_export_template force row level security;
create policy p_pay_bank_export_template_tenant on pay_bank_export_template
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
