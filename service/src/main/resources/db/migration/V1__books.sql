-- Amounts are in the currency's smallest unit: cents, yens or thousandths of a dinar.

create table wallet (
    customer_id uuid       not null,
    currency    varchar(3) not null,
    balance     bigint     not null,
    primary key (customer_id, currency),
    constraint never_below_zero check (balance >= 0)
);

-- The id is the quote's: a promise can only be used once.
create table exchange (
    id              uuid           primary key,
    customer_id     uuid           not null,
    gave            bigint         not null,
    gave_currency   varchar(3)     not null,
    got             bigint         not null,
    got_currency    varchar(3)     not null,
    rate            numeric(30, 15) not null,
    exchanged_at    timestamp with time zone not null
);

-- Double entry: for each currency, all the amounts add up to zero. Rows are only ever added.
create table entry (
    id          uuid       primary key,
    exchange_id uuid       references exchange (id),
    holder      varchar(10) not null,
    customer_id uuid,
    currency    varchar(3) not null,
    amount      bigint     not null,
    booked_at   timestamp with time zone not null,
    constraint only_customers_have_a_customer check ((holder = 'CUSTOMER') = (customer_id is not null))
);

create index entries_of_a_customer on entry (customer_id, currency);
