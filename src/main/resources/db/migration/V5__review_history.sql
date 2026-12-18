create table review_history (
    attempt uuid not null,
    version integer not null check (version > 0),
    seller_id uuid not null,
    kind text not null check (kind in ('APPLICATION', 'PAPER_SIGNATURE')),
    reviewer uuid,
    outcome text not null,
    reason text,
    recorded_at timestamptz not null,
    primary key (attempt, version),
    check (outcome = 'PENDING' or (reviewer is not null and reason is not null and
        ((kind = 'APPLICATION' and outcome in ('APPROVED', 'FIXES_NEEDED', 'REJECTED'))
        or (kind = 'PAPER_SIGNATURE' and outcome in ('SIGNED', 'COPY_REJECTED')))))
);
