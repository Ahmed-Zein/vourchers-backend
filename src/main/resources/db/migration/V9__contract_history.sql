create table agreement_template (
    version text primary key,
    agreement text not null,
    refund_version text not null,
    refund_annex text not null,
    offers_version text not null,
    offers_annex text not null,
    published_at timestamptz not null
);

-- Append only. Receipts keep the exact text shown at signing.
create table contract_history (
    seller_id uuid not null references seller_onboarding,
    version integer not null,
    snapshot jsonb not null,
    command text,
    request_key text,
    recorded_at timestamptz not null,
    primary key (seller_id, version),
    unique (seller_id, command, request_key)
);
