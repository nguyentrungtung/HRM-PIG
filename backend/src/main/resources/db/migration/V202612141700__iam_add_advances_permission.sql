-- TASK-061: new function group ADVANCES. Backfill template roles (ADMIN all, HR VIEW/CREATE/UPDATE/DELETE,
-- MANAGER and EMPLOYEE VIEW/CREATE).
insert into iam_role_permission (role_id, feature, action)
select r.id, 'ADVANCES', a.action
from iam_role r
cross join (values ('VIEW'), ('CREATE'), ('UPDATE'), ('DELETE'), ('APPROVE')) as a (action)
where r.template_code = 'ADMIN'
   or (r.template_code = 'HR' and a.action <> 'APPROVE')
   or (r.template_code in ('MANAGER', 'EMPLOYEE') and a.action in ('VIEW', 'CREATE'))
on conflict do nothing;
