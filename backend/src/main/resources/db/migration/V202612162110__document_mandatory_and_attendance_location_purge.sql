-- TASK-073 (BR-43, ADR-0015): mandatory document flag (>2y retention rule) and partial index
-- for monthly attendance punch IP/GPS purge (>12m after timesheet close).

alter table doc_type
    add column mandatory boolean not null default false;

update doc_type
set mandatory = true
where code in ('CONTRACT_SCAN', 'DECISION');

create index ix_att_punch_location_present
    on att_punch (company_id, work_date)
    where client_ip is not null or latitude is not null or longitude is not null;
