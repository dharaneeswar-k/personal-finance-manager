-- The money coach. It only keeps what he told it: which tips helped, new ways to ask, and his challenges. Everything else is counted from his entries.

create table coach_answer (
  id bigint generated always as identity primary key,
  tip_key text not null,
  kind text not null,
  answer text not null check (answer in ('USED', 'LATER', 'WRONG')),
  day date not null
);
create index coach_answer_by_key on coach_answer (tip_key, day desc);

create table coach_phrase (
  phrase text primary key,
  topic text not null,
  day date not null
);

create table challenge (
  id bigint generated always as identity primary key,
  kind text not null check (kind in ('LESS', 'QUIET', 'WITHOUT')),
  category_id bigint references category,
  shop text,
  -- LESS: the most he spends on the category. QUIET: how many days without daily spending.
  target bigint not null check (target >= 0),
  starts date not null,
  ends date not null check (ends >= starts),
  stopped boolean not null default false
);

-- Numbers from outside that are the same for everyone. Nothing about him is sent to get them.
create table outside_number (
  code text not null,
  day date not null,
  value numeric(18, 4) not null,
  source text not null,
  primary key (code, day)
);
-- How much prices rose in India in each year, in percent. Later years come from the World Bank by themselves.
insert into outside_number (code, day, value, source) values
  ('PRICE_RISE', '2020-12-31', 6.62, 'World Bank'), ('PRICE_RISE', '2021-12-31', 5.13, 'World Bank'), ('PRICE_RISE', '2022-12-31', 6.70, 'World Bank'),
  ('PRICE_RISE', '2023-12-31', 5.65, 'World Bank'), ('PRICE_RISE', '2024-12-31', 4.95, 'World Bank');

-- The price of his funds at the end of a month. nav is null when the fund was not in the file of that month, so it is not looked up again.
create table fund_month (
  code text not null,
  month date not null,
  nav numeric(18, 4),
  nav_date date,
  primary key (code, month)
);
