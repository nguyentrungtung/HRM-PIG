-- TASK-023 (BR-41): lock the account of an employee who left.
-- deactivate_after = the employee's last working day; the account stops working the day after.
-- disabled_reason = 'LEFT' when the daily job locked it for leaving (null: locked by an administrator).
alter table iam_account
    add column deactivate_after date,
    add column disabled_reason  varchar(20) check (disabled_reason in ('LEFT'));
create index ix_iam_account_deactivate_after on iam_account (deactivate_after)
    where status = 'ACTIVE' and deactivate_after is not null;
