-- TASK-026 review: Hibernate rewrites @OrderColumn rows one position at a time, so removing or reordering fields briefly
-- holds the same field_id on two rows. Check uniqueness at commit instead of per row.
drop index uq_wf_request_field_id;
alter table wf_request_field
    add constraint uq_wf_request_field_id unique (request_type_id, field_id) deferrable initially deferred;
