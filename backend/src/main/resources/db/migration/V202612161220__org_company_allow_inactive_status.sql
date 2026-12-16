-- TASK-025 (US-23): allow INACTIVE company status so historical headcount reports can include
-- deactivated companies that had employees during past periods (matches OpenAPI CompanyStatus).

alter table org_company drop constraint if exists org_company_status_check;
alter table org_company
    add constraint org_company_status_check check (status in ('ACTIVE', 'INACTIVE'));
