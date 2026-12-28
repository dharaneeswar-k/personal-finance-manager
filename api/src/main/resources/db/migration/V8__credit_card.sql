-- What the app needs to know about a credit card. What he owes is the balance of its account.
create table credit_card (
  account_id bigint primary key references account on delete cascade,
  credit_limit bigint not null check (credit_limit > 0),
  statement_day int not null check (statement_day between 1 and 31),
  due_day int not null check (due_day between 1 and 31),
  remind_days int not null default 3 check (remind_days between 0 and 15),
  investment_id bigint references investment on delete set null, -- the FD behind a secured card
  -- What he said is on one bill. Every other bill is worked out from the entries.
  bill_statement date,
  bill_amount bigint
);
create index credit_card_fd on credit_card (investment_id) where investment_id is not null;
