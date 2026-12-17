-- TASK-071 (US-43, BR-35): allow OUTGOING_LETTER in wf_request_type.template_code.
do $$
declare
    cname text;
begin
    select conname into cname
    from pg_constraint
    where conrelid = 'wf_request_type'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) like '%template_code%';
    if cname is not null then
        execute format('alter table wf_request_type drop constraint %I', cname);
    end if;
end $$;

alter table wf_request_type
    add constraint ck_wf_request_type_template_code
        check (template_code in ('ANNUAL_LEAVE', 'UNPAID_LEAVE', 'STATUTORY_LEAVE',
                                 'LATE_EARLY', 'ATTENDANCE_EXPLANATION', 'OVERTIME',
                                 'BUSINESS_TRIP', 'ADVANCE_PURCHASE', 'OUTGOING_LETTER'));
