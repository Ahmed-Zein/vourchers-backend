alter table otp_challenge add column privacy_version text;

create table privacy_acknowledgement (
    seller_id uuid not null,
    version text not null,
    acknowledged_at timestamptz not null,
    primary key (seller_id, version)
);
