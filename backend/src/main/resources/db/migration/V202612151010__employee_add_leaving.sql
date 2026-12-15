-- TASK-023 (BR-41, TASK-058): last working day and reason once leaving is recorded.
-- The record stays ACTIVE until that day ends, then the daily job sets TERMINATED.
alter table emp_employee
    add column leaving_on     date,
    add column leaving_reason varchar(500);
create index ix_emp_employee_leaving on emp_employee (leaving_on) where status = 'ACTIVE' and leaving_on is not null;
