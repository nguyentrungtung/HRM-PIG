-- TASK-026 Q1: direct manager of an employee (optional; empty = the head of the employee's unit).
alter table emp_employee add column manager_id uuid references emp_employee (id);
create index ix_emp_employee_manager on emp_employee (manager_id) where manager_id is not null;
