-- "Reset my data" in Settings: empties everything he typed and puts the first-day rows back.
-- Kept: the login, passkeys, notifications, the SMS key, the nightly backup with its log, and public prices.
-- No cascade: a new table that points here must be added to this list, or the reset fails and changes nothing.
truncate account, category, txn, txn_split, txn_source, budget, favourite, daily_limit, undiyal_move, undiyal_day,
  sms_inbox, merchant_rule, category_feedback, bill, bill_payment, goal, goal_entry, planned_cost, person, notice,
  investment, investment_lot, investment_sale, fixed_deposit, sip, price, net_worth, fund_month, credit_card, loan, loan_payment, loan_change,
  split_part, pay_month, pay_month_part, daily_pool, coach_answer, coach_phrase, challenge, setup_skip restart identity;
update app_user set month_start_day = 1, overspend_uses_undiyal = true, undiyal_start = null;
update ingest_token set last_used_at = null, last_result = null;

-- The same rows as in the migrations. ResetTest compares them with a new database.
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
insert into account (name, type, sort) values ('Investments', 'INVESTMENT', 90);
