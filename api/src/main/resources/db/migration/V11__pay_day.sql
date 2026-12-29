-- How he likes to split a salary. Goals and big costs are parts by themselves; a row here changes one of them, or is a part of his own.
create table split_part (
  id bigint generated always as identity primary key,
  kind text not null check (kind in ('GOAL','COST','SAVE','INVEST')),
  goal_id bigint unique references goal on delete cascade,
  cost_id bigint unique references planned_cost on delete cascade,
  name text,
  amount bigint check (amount >= 0),
  percent int check (percent between 0 and 100), -- of the salary
  check (num_nonnulls(amount, percent) = 1),
  check (case kind when 'GOAL' then goal_id is not null when 'COST' then cost_id is not null else name is not null end)
);

-- One salary and what he decided to do with it.
create table pay_month (
  id bigint generated always as identity primary key,
  starts date not null,
  until date not null, -- the day before the next salary
  ended_on date, -- when it ended early
  started_at timestamptz not null,
  salary bigint not null check (salary > 0),
  gone bigint not null default 0 check (gone >= 0), -- already paid from it before he started
  pool bigint not null check (pool >= 0), -- for daily spending, all days together
  next_days boolean not null default false, -- what he does not spend stays for the next days, else it goes into the pot
  txn_id bigint references txn on delete set null, -- the salary itself
  paid_bill bigint references bill on delete set null, -- the regular income that starting this marked as arrived
  old_limit bigint, -- a limit he had already set on the same day
  check (until >= starts)
);
create index pay_month_starts on pay_month (starts);

-- What the salary is for, as it was on that day. ref: the bill, loan, card, fund, goal or cost.
create table pay_month_part (
  id bigint generated always as identity primary key,
  month_id bigint not null references pay_month on delete cascade,
  kind text not null check (kind in ('BILL','EMI','CARD','SIP','GOAL','COST','SAVE','INVEST')),
  ref bigint,
  name text not null,
  icon text not null,
  due date,
  amount bigint not null check (amount >= 0),
  done_on date, -- only for goals, costs, savings and investing. The others know it themselves
  goal_entry_id bigint references goal_entry on delete set null
);
create index pay_month_part_month on pay_month_part (month_id);

-- One amount for many days: the limit of a day is what is left, shared by the days that are left.
create table daily_pool (
  starts date primary key,
  until date not null,
  ends date not null, -- the last day it was used, earlier than until when something replaced it
  amount bigint not null check (amount >= 0)
);

-- What he has already put aside for a big cost.
alter table planned_cost add column set_aside bigint not null default 0 check (set_aside >= 0);
