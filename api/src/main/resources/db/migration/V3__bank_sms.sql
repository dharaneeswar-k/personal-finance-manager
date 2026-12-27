create table sms_inbox (
  id bigint generated always as identity primary key,
  content_hash text not null,
  bank_code text not null,
  status text not null check (status in ('PARSED','UNKNOWN','IGNORED','DUPLICATE')),
  masked_text text,          -- only for UNKNOWN, removed after 30 days
  parser_version int not null,
  txn_id bigint references txn on delete set null,
  received_at timestamptz not null
);
create index sms_inbox_hash on sms_inbox (content_hash, received_at);

create table merchant_rule (
  id bigint generated always as identity primary key,
  pattern text not null,
  merchant text,
  category_id bigint not null references category,
  source text not null check (source in ('SEED','USER')),
  hits bigint not null default 0
);

create table category_feedback (
  id bigint generated always as identity primary key,
  txn_id bigint not null references txn on delete cascade,
  merchant_raw text,
  amount bigint not null,
  guessed_category bigint references category,
  final_category bigint not null references category,
  created_at timestamptz not null
);

create table ingest_token (
  id bigint generated always as identity primary key,
  token_hash text not null unique,
  created_at timestamptz not null,
  last_used_at timestamptz,
  last_result text,
  revoked_at timestamptz
);

-- What the bank itself said, to compare with the app's own balance.
alter table account add column bank_balance bigint, add column bank_balance_at timestamptz;

-- From ml/seed_rules.csv
insert into merchant_rule (pattern, merchant, category_id, source)
select v.pattern, v.merchant, c.id, 'SEED' from (values
  ('swiggy', 'Swiggy', 'Food'),
  ('zomato', 'Zomato', 'Food'),
  ('eatclub', 'EatClub', 'Food'),
  ('dominos', 'Domino''s', 'Food'),
  ('kfc', 'KFC', 'Food'),
  ('mcdonald', 'McDonald''s', 'Food'),
  ('starbucks', 'Starbucks', 'Food'),
  ('zepto', 'Zepto', 'Food'),
  ('blinkit', 'Blinkit', 'Food'),
  ('bigbasket', 'BigBasket', 'Food'),
  ('uber', 'Uber', 'Travel'),
  ('olacabs', 'Ola', 'Travel'),
  ('rapido', 'Rapido', 'Travel'),
  ('redbus', 'redBus', 'Travel'),
  ('irctc', 'IRCTC', 'Travel'),
  ('cmrl', 'Chennai Metro', 'Travel'),
  ('chennai metro', 'Chennai Metro', 'Travel'),
  ('fastag', 'FASTag', 'Travel'),
  ('indian oil', 'Indian Oil', 'Travel'),
  ('hpcl', 'HP Petrol', 'Travel'),
  ('amazon', 'Amazon', 'Shopping'),
  ('flipkart', 'Flipkart', 'Shopping'),
  ('myntra', 'Myntra', 'Shopping'),
  ('ajio', 'AJIO', 'Shopping'),
  ('meesho', 'Meesho', 'Shopping'),
  ('airtel', 'Airtel', 'Bills'),
  ('jio', 'Jio', 'Bills'),
  ('tneb', 'TNEB', 'Bills'),
  ('tangedco', 'TNEB', 'Bills'),
  ('bookmyshow', 'BookMyShow', 'Fun'),
  ('netflix', 'Netflix', 'Fun'),
  ('spotify', 'Spotify', 'Fun'),
  ('hotstar', 'Hotstar', 'Fun'),
  ('pvr', 'PVR', 'Fun'),
  ('inox', 'INOX', 'Fun'),
  ('apollo', 'Apollo Pharmacy', 'Health'),
  ('medplus', 'MedPlus', 'Health'),
  ('netmeds', 'Netmeds', 'Health'),
  ('pharmeasy', 'PharmEasy', 'Health'),
  ('cult.fit', 'Cult.fit', 'Gym'),
  ('cultfit', 'Cult.fit', 'Gym'),
  ('gold''s gym', 'Gold''s Gym', 'Gym')
) as v (pattern, merchant, category) join category c on c.name = v.category and c.kind = 'EXPENSE';
