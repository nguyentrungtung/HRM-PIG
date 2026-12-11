-- TASK-026: head of a unit (DON_VI.truong_don_vi). An employee of the same company; the employee module
-- checks that through the UnitHeadValidator SPI, so there is no foreign key across module tables.
alter table org_unit add column head_employee_id uuid;
create index ix_org_unit_head on org_unit (head_employee_id) where head_employee_id is not null;
