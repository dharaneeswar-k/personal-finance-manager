-- Money is always whole paise in BIGINT. txn_date is the day in India.
create table app_user (
  id bigint generated always as identity primary key,
  username text not null unique,
  password_hash text not null,
  display_name text not null,
  month_start_day int not null default 1 check (month_start_day between 1 and 31),
  overspend_uses_undiyal boolean not null default true,
  undiyal_start date
);

create table account (
  id bigint generated always as identity primary key,
  name text not null,
  type text not null check (type in ('BANK','CASH','CARD','WALLET','INVESTMENT')),
  bank_code text check (bank_code in ('SLICE','UNION','ICICI')),
  last4 text,
  opening_balance bigint not null default 0,
  opening_date date,
  sort int not null default 0,
  active boolean not null default true
);

create table category (
  id bigint generated always as identity primary key,
  name text not null,
  kind text not null check (kind in ('EXPENSE','INCOME')),
  icon text not null,
  colour text not null,
  counts_in_daily_limit boolean not null default true,
  sort int not null default 0,
  active boolean not null default true,
  unique (kind, name)
);

create table txn (
  id bigint generated always as identity primary key,
  account_id bigint not null references account,
  type text not null check (type in ('EXPENSE','INCOME','TRANSFER_OUT','TRANSFER_IN','REFUND','LENT','BORROWED','REPAYMENT_IN','REPAYMENT_OUT')),
  amount bigint not null check (amount > 0),
  txn_at timestamptz not null,
  txn_date date not null,
  merchant_raw text,
  merchant text,
  category_id bigint references category,
  note text,
  ref_no text,
  status text not null default 'OK' check (status in ('OK','NEEDS_CHECK','REVERSED')),
  transfer_group uuid,
  refund_of bigint references txn,
  deleted_at timestamptz
);
create unique index txn_ref on txn (account_id, ref_no, type) where ref_no is not null;
create index txn_by_date on txn (txn_date desc, txn_at desc) where deleted_at is null;
create index txn_by_group on txn (transfer_group) where transfer_group is not null;
create index txn_by_refund on txn (refund_of) where refund_of is not null;

create table txn_split (
  id bigint generated always as identity primary key,
  txn_id bigint not null references txn on delete cascade,
  category_id bigint not null references category,
  amount bigint not null check (amount > 0)
);
create index txn_split_txn on txn_split (txn_id);

create table txn_source (
  id bigint generated always as identity primary key,
  txn_id bigint not null references txn on delete cascade,
  source text not null check (source in ('SMS','IMPORT','MANUAL','RECURRING')),
  external_key text,
  received_at timestamptz not null
);
create unique index txn_source_key on txn_source (source, external_key) where external_key is not null;
create index txn_source_txn on txn_source (txn_id);

create table budget (
  id bigint generated always as identity primary key,
  category_id bigint not null references category,
  amount bigint not null check (amount >= 0),
  valid_from date not null,
  unique (category_id, valid_from)
);

create table favourite (
  id bigint generated always as identity primary key,
  name text not null,
  amount bigint not null check (amount > 0),
  category_id bigint not null references category,
  account_id bigint not null references account
);

insert into account (name, type, bank_code, sort) values
  ('ICICI', 'BANK', 'ICICI', 1),
  ('slice', 'BANK', 'SLICE', 2),
  ('Union Bank', 'BANK', 'UNION', 3),
  ('Cash', 'CASH', null, 4);

insert into category (name, kind, icon, colour, counts_in_daily_limit, sort) values
  ('Food', 'EXPENSE', 'food', '#CF4328', true, 1),
  ('Travel', 'EXPENSE', 'travel', '#C98306', true, 2),
  ('Shopping', 'EXPENSE', 'shopping', '#6A44D6', true, 3),
  ('Bills', 'EXPENSE', 'bills', '#2467D6', false, 4),
  ('Fun', 'EXPENSE', 'fun', '#C9357F', true, 5),
  ('Health', 'EXPENSE', 'health', '#178A54', true, 6),
  ('Gym', 'EXPENSE', 'gym', '#3D5A99', false, 7),
  ('Family', 'EXPENSE', 'family', '#0B7F7A', false, 8),
  ('Other', 'EXPENSE', 'other', '#514E78', true, 9),
  ('Salary', 'INCOME', 'income', '#0B6B3F', false, 1),
  ('Freelance', 'INCOME', 'income', '#0B6B3F', false, 2),
  ('Cashback', 'INCOME', 'income', '#0B6B3F', false, 3),
  ('Interest', 'INCOME', 'income', '#0B6B3F', false, 4),
  ('Gift', 'INCOME', 'income', '#0B6B3F', false, 5),
  ('Other', 'INCOME', 'income', '#0B6B3F', false, 6);

insert into favourite (name, amount, category_id, account_id)
select 'Tea', 1500, c.id, a.id from category c, account a
where c.name = 'Food' and a.name = 'Cash';
