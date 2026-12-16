-- Placeholder text so sign-up works locally. Real documents must be added by a normal migration.
insert into legal_document (type, version, title, content_markdown, published_at)
values ('SELLER_TERMS', 'local-draft', 'Seller Terms & conditions', 'Placeholder. Not a real agreement.', '2026-01-01T00:00:00Z'),
       ('PRIVACY_POLICY', 'local-draft', 'Privacy Policy', 'Placeholder. Not a real policy.', '2026-01-01T00:00:00Z')
on conflict (type, version) do nothing;
