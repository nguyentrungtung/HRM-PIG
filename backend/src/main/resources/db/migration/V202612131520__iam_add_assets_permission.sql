-- TASK-060: new function group ASSETS. The template roles that exist already get it like new ones do:
-- Admin every action, HR view/create/update/delete (same pattern as V202612112120).
insert into iam_role_permission (role_id, feature, action)
select r.id, 'ASSETS', a.action
from iam_role r
cross join (values ('VIEW'), ('CREATE'), ('UPDATE'), ('DELETE'), ('APPROVE')) as a (action)
where r.template_code = 'ADMIN'
   or (r.template_code = 'HR' and a.action <> 'APPROVE')
on conflict do nothing;
