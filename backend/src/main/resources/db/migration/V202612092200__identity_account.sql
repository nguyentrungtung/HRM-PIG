-- TASK-012: login accounts (identity module, ADR-0004 / ADR-0013)
create table iam_account (
    id              uuid         primary key,
    email           varchar(254) not null,
    password_hash   varchar(255) not null,
    status          varchar(20)  not null check (status in ('PENDING', 'ACTIVE', 'DISABLED')),
    failed_attempts integer      not null default 0 check (failed_attempts >= 0),
    locked_until    timestamptz,
    created_at      timestamptz  not null,
    created_by      uuid,
    updated_at      timestamptz  not null,
    updated_by      uuid,
    version         bigint       not null default 0
);

create unique index uq_iam_account_email on iam_account (lower(email));
