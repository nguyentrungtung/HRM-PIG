-- TASK-057 (BR-02): an account holds at most one role per company; its rights follow the working company.
-- Rows beyond the first per (account, company) are dropped, keeping the earliest (dev had none, no prod data yet).
delete from iam_role_assignment extra
using iam_role_assignment kept
where extra.account_id = kept.account_id
  and extra.company_id = kept.company_id
  and (extra.created_at, extra.id) > (kept.created_at, kept.id);

create unique index uq_iam_role_assignment_company on iam_role_assignment (account_id, company_id);
