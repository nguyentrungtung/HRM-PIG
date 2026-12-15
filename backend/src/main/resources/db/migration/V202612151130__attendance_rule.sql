-- TASK-036 §3 B: one timesheet rule per company, parameters instead of editable queries.
-- A company without a row uses the defaults in TimesheetRule.defaults().

create table att_rule (
    id                         uuid         primary key,
    group_id                   uuid         not null references org_group (id),
    company_id                 uuid         not null references org_company (id),
    -- ascending thresholds in minutes: {10} = late under 10 / 10 or more (AC11)
    late_buckets               int[]        not null default '{10}',
    late_stay_from_minutes     int          not null default 0 check (late_stay_from_minutes between 0 and 240),
    -- late or early by more than this loses the session; null = off (Q15, AC27)
    lose_session_after_minutes int          check (lose_session_after_minutes between 1 and 480),
    explain_window_days        int          not null default 3 check (explain_window_days between 0 and 31),
    ot_rate_weekday            int          not null default 150 check (ot_rate_weekday between 100 and 1000),
    ot_rate_weekly_off         int          not null default 200 check (ot_rate_weekly_off between 100 and 1000),
    ot_rate_holiday            int          not null default 300 check (ot_rate_holiday between 100 and 1000),
    -- null = standard units from the shift calendar (AC39)
    standard_days_fixed        numeric(3, 1) check (standard_days_fixed between 1 and 31),
    -- the company's own symbol by code, over the defaults
    symbols                    jsonb        not null default '{}',
    created_at                 timestamptz  not null,
    created_by                 uuid,
    updated_at                 timestamptz  not null,
    updated_by                 uuid,
    version                    bigint       not null default 0,
    constraint uq_att_rule_company unique (company_id)
);

alter table att_rule enable row level security;
alter table att_rule force row level security;
create policy att_rule_isolation on att_rule
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));
