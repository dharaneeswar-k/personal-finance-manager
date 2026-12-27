create table daily_limit (
  id bigint generated always as identity primary key,
  amount bigint not null check (amount >= 0),
  valid_from date not null unique
);

create table undiyal_move (
  id bigint generated always as identity primary key,
  day date not null,
  amount bigint not null check (amount > 0),
  account_id bigint references account,
  note text
);

-- A saved copy, rewritten every night. The app always works from the transactions.
create table undiyal_day (
  day date primary key,
  limit_amount bigint not null,
  spent bigint not null,
  change bigint not null,
  moved_out bigint not null,
  total bigint not null
);
