-- TASK-071: new function group CORRESPONDENCE. Backfill existing template roles:
-- ADMIN all, HR VIEW/CREATE/UPDATE/DELETE, MANAGER VIEW/CREATE/UPDATE, EMPLOYEE VIEW/CREATE.
insert into iam_role_permission (role_id, feature, action)
select r.id, 'CORRESPONDENCE', a.action
from iam_role r
cross join (values ('VIEW'), ('CREATE'), ('UPDATE'), ('DELETE'), ('APPROVE')) as a (action)
where r.template_code = 'ADMIN'
   or (r.template_code = 'HR' and a.action <> 'APPROVE')
   or (r.template_code = 'MANAGER' and a.action in ('VIEW', 'CREATE', 'UPDATE'))
   or (r.template_code = 'EMPLOYEE' and a.action in ('VIEW', 'CREATE'))
on conflict do nothing;
