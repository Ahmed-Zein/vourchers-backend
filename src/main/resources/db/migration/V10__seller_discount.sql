create table seller_discount (
    seller_id uuid primary key references seller_onboarding,
    option_code text not null,
    percentage numeric,
    check ((option_code = 'COMBINED' and percentage is null) or
           (option_code in ('PERMANENT', 'FIXED') and percentage is not null and percentage > 0 and percentage <= 100))
);

-- Copy the last preference without changing existing agreement versions or signed receipts.
insert into seller_discount (seller_id, option_code, percentage)
select seller_id, upper(choice ->> 'optionCode'), (choice ->> 'percentage')::numeric
from (
    select distinct on (seller_id) seller_id, snapshot -> 'discount' as choice
    from contract_history order by seller_id, version desc
) latest
where choice ->> 'optionCode' is not null;
