-- TASK-036 (Q11, Q14): weekly morning/afternoon sessions of a shift. A shift without rows keeps the
-- legacy behaviour (every day except the company's weekly days off, split at the break).

create table att_shift_session (
    shift_id   uuid        not null references att_shift (id) on delete cascade,
    iso_dow    smallint    not null check (iso_dow between 1 and 7),
    kind       varchar(10) not null check (kind in ('MORNING', 'AFTERNOON', 'FULL')),
    start_time time        not null,
    end_time   time        not null,
    primary key (shift_id, iso_dow, kind),
    constraint ck_att_shift_session_span check (start_time <> end_time)
);

-- children follow their shift (RLS of att_shift applies inside)
alter table att_shift_session enable row level security;
alter table att_shift_session force row level security;
create policy att_shift_session_isolation on att_shift_session
    using (exists (select 1 from att_shift s where s.id = shift_id))
    with check (exists (select 1 from att_shift s where s.id = shift_id));
