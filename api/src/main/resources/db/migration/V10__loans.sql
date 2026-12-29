-- Loans with a monthly EMI. What is left and every date are worked out from these rows, never saved.
create table loan (
  id bigint generated always as identity primary key,
  name text not null,
  kind text not null check (kind in ('PRODUCT','PERSONAL','VEHICLE','HOME','EDUCATION','GOLD','CARD','OTHER')),
  amount bigint not null check (amount > 0),
  rate numeric(6,3) not null check (rate >= 0 and rate <= 60), -- percent a year
  floating boolean not null default false,
  months int not null check (months between 1 and 480),
  emi bigint not null check (emi > 0),
  first_due date not null,
  paid_before int not null default 0 check (paid_before >= 0), -- EMIs he had paid when he added the loan
  account_id bigint not null references account,
  category_id bigint not null references category,
  fee bigint not null default 0 check (fee >= 0), -- one time, with GST
  close_charge numeric(5,2) check (close_charge >= 0 and close_charge <= 20), -- percent of what is left. null: he does not know it
  remind_days int not null default 3 check (remind_days between 0 and 15),
  -- The entry for the loan money, when it came to his own bank
  money_txn_id bigint references txn on delete set null,
  money_made boolean not null default false,
  money_amount bigint not null default 0,
  added_on date not null,
  active boolean not null default true
);

-- One EMI he paid. They go in order: number is paid_before + 1, + 2, ...
create table loan_payment (
  id bigint generated always as identity primary key,
  loan_id bigint not null references loan on delete cascade,
  number int not null,
  paid_on date not null,
  amount bigint not null check (amount > 0),
  txn_id bigint references txn on delete set null,
  made_entry boolean not null,
  unique (loan_id, number)
);
create index loan_payment_txn on loan_payment (txn_id) where txn_id is not null;

-- Everything else that happens to a loan: a part paid early, a new rate, a new EMI, the bank's own figure, or the end.
create table loan_change (
  id bigint generated always as identity primary key,
  loan_id bigint not null references loan on delete cascade,
  kind text not null check (kind in ('PART','RATE','EMI','LEFT','CLOSE')),
  on_date date not null,
  amount bigint not null default 0 check (amount >= 0),
  rate numeric(6,3) check (rate >= 0 and rate <= 60),
  keeps text not null default 'EMI' check (keeps in ('EMI','MONTHS')), -- what stays the same after it
  charge bigint not null default 0 check (charge >= 0), -- with GST
  txn_id bigint references txn on delete set null,
  made_entry boolean not null default false,
  check (kind <> 'RATE' or rate is not null)
);
create index loan_change_loan on loan_change (loan_id, on_date, id);
create index loan_change_txn on loan_change (txn_id) where txn_id is not null;
