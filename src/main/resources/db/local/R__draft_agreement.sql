insert into agreement_template values (
    'local-draft', 'Local seller agreement. Lorem ipsum dolor sit amet. For demonstration only.',
    'local-draft', 'Refund annex. Lorem ipsum dolor sit amet.',
    'local-draft', 'Offers and promotion annex. Lorem ipsum dolor sit amet.',
    '2026-01-01T00:00:00Z'
) on conflict do nothing;
