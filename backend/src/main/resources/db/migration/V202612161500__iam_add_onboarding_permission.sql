-- TASK-072: new function group ONBOARDING. Backfill existing template roles
-- (ADMIN all, HR VIEW/CREATE/UPDATE/DELETE, MANAGER & EMPLOYEE VIEW).
insert into iam_role_permission (role_id, feature, action)
select r.id, 'ONBOARDING', a.action
from iam_role r
cross join (values ('VIEW'), ('CREATE'), ('UPDATE'), ('DELETE'), ('APPROVE')) as a (action)
where r.template_code = 'ADMIN'
   or (r.template_code = 'HR' and a.action <> 'APPROVE')
   or (r.template_code in ('MANAGER', 'EMPLOYEE') and a.action = 'VIEW')
on conflict do nothing;
