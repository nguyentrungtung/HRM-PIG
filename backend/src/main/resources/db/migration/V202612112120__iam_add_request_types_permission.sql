-- TASK-026: new function group REQUEST_TYPES (configure request types and approval routes). The template roles
-- that exist already get it like new ones do: Admin every action, HR view/create/update/delete.
insert into iam_role_permission (role_id, feature, action)
select r.id, 'REQUEST_TYPES', a.action
from iam_role r
cross join (values ('VIEW'), ('CREATE'), ('UPDATE'), ('DELETE'), ('APPROVE')) as a (action)
where r.template_code = 'ADMIN'
   or (r.template_code = 'HR' and a.action <> 'APPROVE')
on conflict do nothing;
