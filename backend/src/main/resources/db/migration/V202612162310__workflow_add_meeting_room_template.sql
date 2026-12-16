-- TASK-070 (US-41, BR-33): allow MEETING_ROOM_BOOKING in wf_request_type.template_code.
-- OUTGOING_LETTER (TASK-071) is kept in the list on purpose so that either merge order of the
-- two branches leaves both values allowed.
do $$
declare
    cname text;
begin
    for cname in
        select conname
        from pg_constraint
        where conrelid = 'wf_request_type'::regclass
          and contype = 'c'
          and pg_get_constraintdef(oid) like '%template_code%'
    loop
        execute format('alter table wf_request_type drop constraint %I', cname);
    end loop;
end $$;

alter table wf_request_type
    add constraint ck_wf_request_type_template_code
        check (template_code in ('ANNUAL_LEAVE', 'UNPAID_LEAVE', 'STATUTORY_LEAVE',
                                 'LATE_EARLY', 'ATTENDANCE_EXPLANATION', 'OVERTIME',
                                 'BUSINESS_TRIP', 'ADVANCE_PURCHASE', 'OUTGOING_LETTER',
                                 'MEETING_ROOM_BOOKING'));
