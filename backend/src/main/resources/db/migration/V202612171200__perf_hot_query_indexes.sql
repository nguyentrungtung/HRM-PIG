-- TASK-093 (Wave 2A): Hot-query indexes for attendance timesheet aggregation, workflow
-- request queries, 15-minute approval reminder polling, and announcement recipient lookups.
-- Note: TASK-076 reserves V202612171100; this migration uses V202612171200.

create index if not exists ix_att_punch_company_work_date
    on att_punch (company_id, work_date);

create index if not exists ix_wf_request_company_status_from
    on wf_request (company_id, status, from_date, submitted_at);

create index if not exists ix_wf_request_step_pending_reminder
    on wf_request_step (opened_at) include (request_id)
    where state = 'PENDING' and reminded_at is null and opened_at is not null;

create index if not exists ix_ntf_notification_announcement_recipient
    on ntf_notification (announcement_id, recipient_account_id)
    where announcement_id is not null;
