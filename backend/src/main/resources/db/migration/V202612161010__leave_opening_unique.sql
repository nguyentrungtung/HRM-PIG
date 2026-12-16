-- TASK-067 AC3: each employee may have at most one opening leave balance adjustment per year.
create unique index uq_lv_adjustment_opening
    on lv_adjustment (employee_id, year)
    where reason = 'Số dư đầu kỳ';

