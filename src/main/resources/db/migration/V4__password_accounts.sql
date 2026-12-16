-- identity: accounts that sign in with email and password
alter table account add column password_hash text;
alter table account drop constraint account_check;
alter table account add constraint account_sign_in_method_check
    check (phone is not null or google_subject is not null or (email is not null and password_hash is not null));
-- Google accounts also carry an email, so only password accounts must be unique by it.
create unique index account_password_email_idx on account (email) where password_hash is not null;
