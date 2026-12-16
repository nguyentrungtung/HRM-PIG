-- TASK-025 (BR-42): separate AUDIT_LOGS:VIEW permission from REPORTS:VIEW.
-- Backfill template ADMIN roles; HR/MANAGER/EMPLOYEE do not receive AUDIT_LOGS:VIEW.

insert into iam_role_permission (role_id, feature, action)
select r.id, 'AUDIT_LOGS', 'VIEW'
from iam_role r
where r.template_code = 'ADMIN'
on conflict do nothing;
