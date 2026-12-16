-- Each table belongs to one module. No foreign keys cross module boundaries.

-- catalog
create table catalog_option (
    option_group text    not null,
    code         text    not null,
    label        text    not null,
    position     integer not null,
    primary key (option_group, code)
);

-- locations
create table country (
    code char(2) primary key,
    name text not null
);
create table governorate (
    id           text primary key,
    country_code char(2) not null references country,
    name         text    not null
);
create table city (
    id             text primary key,
    governorate_id text not null references governorate,
    name           text not null
);
create index city_governorate_idx on city (governorate_id);

-- legal
create table legal_document (
    type             text        not null,
    version          text        not null,
    title            text        not null,
    content_markdown text        not null,
    published_at     timestamptz not null,
    primary key (type, version)
);
create table terms_acceptance (
    seller_id   uuid        not null,
    version     text        not null,
    accepted_at timestamptz not null,
    primary key (seller_id, version)
);

-- identity
create table account (
    id             uuid primary key,
    phone          text unique,
    google_subject text unique,
    email          text,
    created_at     timestamptz not null,
    version        integer     not null,
    check (phone is not null or google_subject is not null)
);
create table otp_challenge (
    id                     uuid primary key,
    phone                  text        not null,
    purpose                text        not null,
    accepted_terms_version text,
    channel                text        not null,
    code_hash              text        not null,
    attempts_remaining     integer     not null,
    expires_at             timestamptz not null,
    resend_available_at    timestamptz not null,
    consumed               boolean     not null,
    version                integer     not null
);
create table otp_send (
    id      bigint generated always as identity primary key,
    phone   text        not null,
    sent_at timestamptz not null
);
create index otp_send_phone_idx on otp_send (phone, sent_at);
create table refresh_token (
    token_hash text primary key,
    seller_id  uuid        not null,
    family_id  uuid        not null,
    expires_at timestamptz not null,
    used_at    timestamptz
);
create index refresh_token_family_idx on refresh_token (family_id);

-- onboarding
create table seller_onboarding (
    seller_id                  uuid primary key,
    offering                   text,
    seller_type                text,
    shop_kind                  text,
    shop_name                  text,
    shop_sectors               text[],
    shop_formats               text[],
    shop_subjects              text[],
    shop_services              text[],
    shop_fields                text[],
    first_name                 text,
    last_name                  text,
    country_code               text,
    governorate_id             text,
    job_title                  text,
    social_media_url           text,
    branch_count               integer,
    tax_card_number            text,
    commercial_register_number text,
    branches_confirmed         boolean not null,
    version                    integer not null
);
create table seller_authorised_brand (
    seller_id             uuid    not null references seller_onboarding,
    position              integer not null,
    brand_name            text    not null,
    certificate_reference text    not null,
    primary key (seller_id, position)
);
create table seller_branch (
    seller_id       uuid             not null references seller_onboarding,
    slot            integer          not null,
    name            text,
    latitude        double precision not null,
    longitude       double precision not null,
    governorate_id  text             not null,
    city_id         text             not null,
    address_details text             not null,
    landmark        text,
    phone           text,
    primary key (seller_id, slot)
);
