alter table seller_onboarding
    add column application_id uuid not null unique default gen_random_uuid(),
    add column front_id uuid,
    add column front_key integer,
    add column back_id uuid,
    add column back_key integer,
    add column submitted_at timestamptz,
    add column submission_key text,
    add constraint front_complete check ((front_id is null) = (front_key is null)),
    add constraint back_complete check ((back_id is null) = (back_key is null)),
    add constraint submission_complete check (
        (submitted_at is null and submission_key is null) or
        (submitted_at is not null and submission_key is not null and front_id is not null and back_id is not null)
    );
