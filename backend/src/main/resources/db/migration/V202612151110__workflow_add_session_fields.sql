-- TASK-036 AC25: leave and business-trip request types get optional "Từ buổi" / "Đến buổi" choices
-- right after their period, as new companies get them from RequestTypeTemplate.

create temporary table tmp_session_types as
select f.request_type_id, f.position as period_position
from wf_request_field f
join wf_request_type t on t.id = f.request_type_id
where t.template_code in ('ANNUAL_LEAVE', 'UNPAID_LEAVE', 'STATUTORY_LEAVE', 'BUSINESS_TRIP')
  and f.system_key = 'period'
  and not exists (select 1 from wf_request_field s
                  where s.request_type_id = f.request_type_id and s.system_key = 'from_session');

-- make room for two fields after the period (two steps: the primary key is checked per row)
update wf_request_field f set position = f.position + 1000
from tmp_session_types t
where f.request_type_id = t.request_type_id and f.position > t.period_position;

update wf_request_field f set position = f.position - 1000 + 2
from tmp_session_types t
where f.request_type_id = t.request_type_id and f.position > 1000;

insert into wf_request_field (request_type_id, position, field_id, label, type, required, options, system_key)
select request_type_id, period_position + 1, gen_random_uuid(), 'Từ buổi', 'SELECT', false,
       array['Sáng', 'Chiều'], 'from_session'
from tmp_session_types
union all
select request_type_id, period_position + 2, gen_random_uuid(), 'Đến buổi', 'SELECT', false,
       array['Sáng', 'Chiều'], 'to_session'
from tmp_session_types;

drop table tmp_session_types;
