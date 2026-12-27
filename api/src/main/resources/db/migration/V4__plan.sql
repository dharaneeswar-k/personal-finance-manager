-- A bill, or money that comes in regularly: the category decides which.
create table bill (
  id bigint generated always as identity primary key,
  name text not null,
  amount bigint not null check (amount > 0),
  category_id bigint not null references category,
  account_id bigint not null references account,
  repeats text not null check (repeats in ('ONCE','WEEKLY','MONTHLY','QUARTERLY','YEARLY')),
  due_day int not null check (due_day between 1 and 31), -- so the 31st comes back after a short month
  next_due date not null,
  remind_days int not null default 3 check (remind_days between 0 and 30),
  active boolean not null default true
);

create table bill_payment (
  id bigint generated always as identity primary key,
  bill_id bigint not null references bill on delete cascade,
  due date not null,
  txn_id bigint references txn on delete set null, -- null: skipped this time
  made_entry boolean not null
);
create index bill_payment_bill on bill_payment (bill_id, id desc);
create index bill_payment_txn on bill_payment (txn_id);

create table goal (
  id bigint generated always as identity primary key,
  name text not null,
  target bigint not null check (target > 0),
  target_date date not null,
  emergency boolean not null default false
);

create table goal_entry (
  id bigint generated always as identity primary key,
  goal_id bigint not null references goal on delete cascade,
  amount bigint not null check (amount <> 0), -- minus: taken out
  day date not null
);
create index goal_entry_goal on goal_entry (goal_id);

-- Big costs of the year: festivals, insurance, trips.
create table planned_cost (
  id bigint generated always as identity primary key,
  name text not null,
  amount bigint not null check (amount > 0),
  due_on date not null,
  done boolean not null default false
);

create table person (
  id bigint generated always as identity primary key,
  name text not null,
  opening bigint not null default 0, -- plus: they owe him from before the app
  active boolean not null default true
);
create unique index person_name on person (lower(name)) where active;
alter table txn add column person_id bigint references person;
create index txn_by_person on txn (person_id) where person_id is not null;

create table notice (
  id bigint generated always as identity primary key,
  notice_key text not null unique, -- the same thing is told once
  title text not null,
  body text not null,
  link text not null,
  created_at timestamptz not null,
  read_at timestamptz,
  pushed_at timestamptz
);
