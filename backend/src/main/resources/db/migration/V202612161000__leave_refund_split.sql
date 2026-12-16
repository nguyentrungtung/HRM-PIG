-- TASK-036 review: remember how each annual-leave deduction was split between carry-over and the
-- current year, so a refund (revoke, reopen) gives back exactly what was taken.

-- Null on requests approved before this change: their refund keeps the old current-year-first rule.
alter table wf_request
    add column leave_from_carry_over numeric(6, 1);

alter table att_timesheet_day
    add column leave_applied_carry numeric(4, 2) not null default 0;
