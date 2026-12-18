-- Retain the original submission ID as the first review attempt.
create table application_round (
    attempt uuid primary key,
    seller_id uuid not null references seller_onboarding,
    queued_at timestamptz not null,
    submitted_at timestamptz not null,
    target_at timestamptz,
    second_used boolean not null,
    request_kind text not null,
    request_key text not null,
    request_version integer not null,
    decision_key text,
    unique (seller_id, request_kind, request_key)
);

insert into application_round (attempt, seller_id, queued_at, submitted_at, second_used, request_kind,
                               request_key, request_version)
select application_id, seller_id, submitted_at, submitted_at, false, 'submit', submission_key, version - 1
from seller_onboarding where submitted_at is not null;

alter table seller_onboarding add column review_attempt uuid references application_round,
                              add column review_outcome text;
update seller_onboarding set review_attempt = application_id, review_outcome = 'PENDING'
where submitted_at is not null;

create index application_queue_order on application_round(queued_at, attempt);
create table application_correction (
    attempt uuid not null references application_round,
    target text not null,
    reason text not null,
    addressed boolean not null default false,
    primary key (attempt, target)
);
