-- TASK-036 AC16: monthly quota per request type; a request over it is tagged, never refused (Q4).
alter table wf_request_type
    add column monthly_quota int check (monthly_quota between 1 and 100);

-- position of the request among the submitter's requests of the type in its month, and the quota
-- at that moment (both null when the type has no quota or the request has no date)
alter table wf_request
    add column quota_seq       int,
    add column quota_limit     int,
    -- TASK-036 AC36: HR revokes an approved request with a reason
    add column revoke_reason   varchar(500),
    add column revoked_by_name varchar(200);

alter table wf_request drop constraint if exists wf_request_status_check;
alter table wf_request add constraint wf_request_status_check
    check (status in ('PENDING', 'IN_REVIEW', 'APPROVED', 'REJECTED', 'CANCELLED', 'REVOKED'));

-- TASK-036 Q17: the kinds of statutory leave the timesheet tells apart. Requests already sent keep
-- their value ("Hiếu hỷ" reads as personal paid leave).
update wf_request_field f
   set options = array['Ốm đau', 'Con ốm', 'Thai sản', 'Khám thai', 'Dưỡng sức', 'Kết hôn',
                       'Con kết hôn', 'Tang']
  from wf_request_type t
 where f.request_type_id = t.id
   and t.template_code = 'STATUTORY_LEAVE'
   and f.system_key = 'kind';
