-- TASK-023: browsers an account has signed in from (BR-40). The HRM_DEVICE cookie holds a random
-- token; only its SHA-256 is stored. A sign-in from a browser not listed here sends an alert e-mail.
create table iam_known_device (
    id           uuid         primary key,
    account_id   uuid         not null references iam_account (id) on delete cascade,
    token_hash   varchar(64)  not null,
    user_agent   varchar(512) not null,
    last_seen_at timestamptz  not null,
    created_at   timestamptz  not null,
    created_by   uuid,
    updated_at   timestamptz  not null,
    updated_by   uuid,
    version      bigint       not null default 0
);
create unique index uq_iam_known_device_token on iam_known_device (account_id, token_hash);
