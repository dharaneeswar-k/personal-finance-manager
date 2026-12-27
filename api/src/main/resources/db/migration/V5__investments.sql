create table investment (
  id bigint generated always as identity primary key,
  type text not null check (type in ('FD','STOCK','FUND','GOLD')),
  name text not null,
  code text, -- exchange symbol, AMFI scheme code, or our own for gold
  purity int, -- gold: 24, 22 or 18
  active boolean not null default true
);

create table investment_lot (
  id bigint generated always as identity primary key,
  investment_id bigint not null references investment on delete cascade,
  bought_on date not null,
  quantity numeric(18,4) not null check (quantity > 0), -- what is left of it
  cost bigint not null check (cost >= 0),               -- cost of what is left, with charges
  txn_id bigint references txn on delete set null       -- the transfer that paid for it
);
create index investment_lot_of on investment_lot (investment_id, bought_on, id);

create table investment_sale (
  id bigint generated always as identity primary key,
  investment_id bigint not null references investment on delete cascade,
  sold_on date not null,
  quantity numeric(18,4) not null,
  received bigint not null,
  profit bigint not null,
  txn_id bigint references txn on delete set null
);

create table fixed_deposit (
  investment_id bigint primary key references investment on delete cascade,
  account_id bigint not null references account,
  amount bigint not null check (amount > 0),
  rate numeric(6,3) not null check (rate >= 0 and rate <= 20),
  months int not null check (months between 1 and 120),
  start_date date not null,
  maturity_date date not null,
  bank_maturity_amount bigint,
  interest_paid_out boolean not null default false,
  remind boolean not null default true,
  status text not null default 'OPEN' check (status in ('OPEN','CLOSED','RENEWED')),
  txn_id bigint references txn on delete set null
);

create table sip (
  investment_id bigint primary key references investment on delete cascade,
  amount bigint not null check (amount > 0),
  day_of_month int not null check (day_of_month between 1 and 31),
  account_id bigint not null references account,
  next_due date not null
);

create table price (
  id bigint generated always as identity primary key,
  code text not null,
  price_date date not null,
  price numeric(18,4) not null check (price > 0),
  source text not null check (source in ('AMFI','TYPED')),
  status text not null default 'OK' check (status in ('OK','ASK','NO')), -- ASK: a strange jump
  unique (code, price_date, source)
);

-- Every scheme in the AMFI file, for the search and for prices.
create table fund_scheme (
  code text primary key,
  name text not null,
  nav numeric(18,4) not null,
  nav_date date not null
);

insert into account (name, type, sort) values ('Investments', 'INVESTMENT', 90);
