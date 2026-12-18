-- TASK-095: trim over-broad HR/attendance/correspondence defaults from untouched EMPLOYEE template roles.
-- Only roles with version = 0 (never edited by an administrator) are touched so customized role definitions stay intact.
delete from iam_role_permission p
using iam_role r
where p.role_id = r.id
  and r.template_code = 'EMPLOYEE'
  and r.version = 0
  and (
    (p.feature = 'EMPLOYEES' and p.action = 'VIEW')
    or (p.feature = 'ATTENDANCE' and p.action in ('VIEW', 'CREATE'))
    or (p.feature = 'DOCUMENTS' and p.action = 'VIEW')
    or (p.feature = 'ONBOARDING' and p.action = 'VIEW')
    or (p.feature = 'CORRESPONDENCE' and p.action in ('VIEW', 'CREATE'))
  );
