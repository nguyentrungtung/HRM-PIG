-- TASK-025 (T-10 / SEC-15, US-51, US-23):
-- 1. Record caller IP on every audit_log row.
-- 2. Allow nullable company_id for whole-group operations (e.g. group-wide audit VIEW/EXPORT) and
--    let RLS expose company_id IS NULL rows only when app.all_companies = 'true'.
-- 3. Expand allowed actions to include DELETE, VIEW, EXPORT and index actor/group queries (NFR-01).

alter table audit_log add column ip_address varchar(45);
alter table audit_log alter column company_id drop not null;

alter table audit_log drop constraint if exists audit_log_action_check;
alter table audit_log
    add constraint audit_log_action_check
        check (action in ('VIEW_SENSITIVE', 'CREATE', 'UPDATE', 'DELETE', 'VIEW', 'EXPORT'));

create index ix_audit_log_actor on audit_log (company_id, actor_id, occurred_at desc);
create index ix_audit_log_group_occurred on audit_log (group_id, occurred_at desc);

drop policy p_audit_log_tenant on audit_log;
create policy p_audit_log_tenant on audit_log
    using (
        group_id::text = coalesce(current_setting('app.group_id', true), '')
        and (
            (company_id is null and coalesce(current_setting('app.all_companies', true), 'false') = 'true')
            or app_company_visible(group_id, company_id)
        )
    )
    with check (
        group_id::text = coalesce(current_setting('app.group_id', true), '')
        and (
            (company_id is null and coalesce(current_setting('app.all_companies', true), 'false') = 'true')
            or app_company_visible(group_id, company_id)
        )
    );
