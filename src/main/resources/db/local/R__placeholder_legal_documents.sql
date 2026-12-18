-- Placeholder text so sign-up works locally. Real documents must be added by a normal migration.
insert into legal_document (type, version, title, content_markdown, published_at)
values ('SELLER_TERMS', 'local-draft', 'Seller Terms & conditions', 'Local draft only. Lorem ipsum dolor sit amet, consectetur adipiscing elit.', '2026-01-01T00:00:00Z'),
       ('PRIVACY_POLICY', 'local-draft', 'Privacy Policy', 'Local draft only. Lorem ipsum dolor sit amet, consectetur adipiscing elit.', '2026-01-01T00:00:00Z')
on conflict (type, version) do update set content_markdown = excluded.content_markdown
where legal_document.content_markdown in ('Placeholder. Not a real agreement.', 'Placeholder. Not a real policy.');
