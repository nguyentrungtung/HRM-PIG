-- TASK-095: trim over-broad HR/attendance/correspondence defaults from untouched EMPLOYEE template roles.
-- Only roles with version = 0 (never edited by an administrator) are touched so customized role definitions stay intact,
-- and any trimmed role bumps version so stale open forms cannot silently restore removed grants.
with removed as (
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
    )
  returning p.role_id
)
update iam_role
set version = version + 1,
    updated_at = now()
where id in (select distinct role_id from removed);
