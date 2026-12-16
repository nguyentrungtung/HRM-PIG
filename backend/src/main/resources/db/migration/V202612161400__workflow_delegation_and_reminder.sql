-- TASK-030 (US-15, US-16, BR-12, BR-19): approval delegations, step reminder timestamps,
-- and delegated approver provenance on frozen workflow steps.

create table wf_delegation (
    id                    uuid         primary key,
    group_id              uuid         not null references org_group (id),
    company_id            uuid         not null references org_company (id),
    delegator_account_id  uuid         not null,
    delegator_employee_id uuid         not null,
    delegator_name        varchar(200) not null,
    delegate_account_id   uuid         not null,
    delegate_employee_id  uuid         not null,
    delegate_name         varchar(200) not null,
    from_date             date         not null,
    to_date               date         not null,
    status                varchar(12)  not null check (status in ('ACTIVE', 'REVOKED')),
    revoked_at            timestamptz,
    created_at            timestamptz  not null,
    created_by            uuid,
    updated_at            timestamptz  not null,
    updated_by            uuid,
    version               bigint       not null default 0,
    constraint ck_wf_delegation_dates check (to_date >= from_date),
    constraint ck_wf_delegation_distinct check (delegator_account_id <> delegate_account_id),
    constraint ex_wf_delegation_overlap exclude using gist (
        company_id with =,
        delegator_account_id with =,
        daterange(from_date, to_date, '[]') with &&
    ) where (status = 'ACTIVE')
);

create index ix_wf_delegation_delegator on wf_delegation (company_id, delegator_account_id, status);
create index ix_wf_delegation_delegate on wf_delegation (company_id, delegate_account_id, status);

alter table wf_delegation enable row level security;
create policy p_wf_delegation_tenant on wf_delegation
    using (app_company_visible(group_id, company_id))
    with check (app_company_visible(group_id, company_id));

alter table wf_request_step
    add column opened_at timestamptz,
    add column reminded_at timestamptz;

update wf_request_step s
set opened_at = coalesce(
    (select max(p.decided_at)
     from wf_request_step p
     where p.request_id = s.request_id and p.position < s.position),
    r.submitted_at)
from wf_request r
where r.id = s.request_id and s.state = 'PENDING' and s.opened_at is null;

alter table wf_request_approver
    add column delegated_from_account_id uuid,
    add column delegated_from_name varchar(200);
