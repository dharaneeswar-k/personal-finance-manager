# 5. Data and API

A starting point. Improve names if needed, but keep the ideas.

## Tables

Money columns are `BIGINT` paise. Times are `TIMESTAMPTZ`; each transaction also stores its India date, `txn_date`.

| Table | Main columns |
|---|---|
| `app_user` | id, username, password_hash, settings (month_start_day, overspend_uses_undiyal, hide_amounts) |
| `account` | id, name, type (BANK, CASH, CARD, WALLET, INVESTMENT), bank_code (SLICE, UNION, ICICI, none), last4, opening_balance, opening_date, active |
| `category` | id, name, kind (EXPENSE, INCOME), icon, colour, counts_in_daily_limit, sort, active |
| `txn` | id, account_id, type (EXPENSE, INCOME, TRANSFER_OUT, TRANSFER_IN, REFUND, LENT, BORROWED, REPAYMENT), amount, txn_at, txn_date, merchant_raw, merchant, category_id, note, ref_no, status (OK, NEEDS_CHECK, REVERSED), transfer_group, refund_of, deleted_at |
| `txn_split` | id, txn_id, category_id, amount |
| `txn_source` | id, txn_id, source (SMS, IMPORT, MANUAL, RECURRING), external_key, received_at |
| `sms_inbox` | id, content_hash, bank_code, status (PARSED, UNKNOWN, IGNORED, DUPLICATE), masked_text, parser_version, received_at |
| `merchant_rule` | id, pattern, merchant, category_id, source (SEED, USER), hits |
| `category_feedback` | id, txn_id, merchant_raw, amount, guessed_category, final_category, created_at |
| `daily_limit` | id, amount, valid_from |
| `undiyal_day` | day, limit, spent, change, moved_out, total (cache only) |
| `undiyal_move` | id, day, amount, note |
| `budget` | id, category_id, amount, valid_from |
| `bill` | id, name, amount, category_id, account_id, repeat rule, next_due, remind_days |
| `credit_card` | account_id, credit_limit, statement_day, due_day, remind_days, investment_id (the FD behind it), the bill he typed. What he owes is the account's balance |
| `loan` | name, kind, amount, rate, floating, months, emi, first_due, paid before he added it, account_id, fee, closing charge, remind_days. What is left is always counted, never saved |
| `loan_payment` | loan_id, number (unique for a loan), paid_on, amount, txn_id |
| `loan_change` | loan_id, changed_on, kind (paid early, new rate, new EMI, amount from the bank, closed), its numbers, txn_id |
| `goal`, `goal_entry` | target, target date, saved amounts |
| `split_part` | His rule for a goal, a big cost, or a part of his own: kind, amount or percent. No row: the app works it out |
| `pay_month`, `pay_month_part` | One salary: its days, the money for daily spending, and each thing it is for, with the day it was done |
| `daily_pool` | Days that share one amount, so unused money stays for the next days |
| `person_balance`, `person_entry` | who, lent or borrowed, amounts |
| `investment` | id, type (FD, STOCK, FUND, GOLD), name, symbol or scheme_code, account_id, active |
| `investment_lot` | id, investment_id, bought_on, quantity or units or grams (`NUMERIC(18,4)`), cost, charges |
| `investment_sale` | id, investment_id, sold_on, quantity, received, profit |
| `fixed_deposit` | investment_id, amount, rate (`NUMERIC(6,3)`), months, start_date, maturity_date, bank_maturity_amount, interest_paid_out, remind, status |
| `sip` | id, investment_id, amount, day_of_month, account_id, next_due |
| `price` | symbol or scheme_code, price_date, price (`NUMERIC(18,4)`), source; unique by code, date and source |
| `gold_fund` | scheme_code, nav_date, nav: every gold fund on every market day. His gold follows them |
| `fund_month` | code, month, nav: his funds at the end of each month. Empty nav: not in the file of that month |
| `coach_answer`, `coach_phrase`, `challenge` | Tips he used or hid, new ways to ask, one week challenges |
| `outside_number` | code, day, value, source: how much prices rise in India |
| `favourite` | name, amount, category, account |
| `ingest_token` | token_hash, created_at, last_used_at, revoked_at |

Unique keys: `(account_id, ref_no, type)` where `ref_no` is present; `sms_inbox.content_hash`.

`masked_text` has account digits, names, UPI IDs and phone numbers replaced. Keep it only for UNKNOWN messages, so the parser can be improved, and delete it after 30 days. Never store the full SMS.

Starting categories: Food, Travel, Shopping, Bills, Fun, Health, Gym, Family, Other. Bills, Gym and Family start with "counts in daily limit" off.

## API

All under `/api`. Session cookie for everything except the SMS address.

| Method and path | What |
|---|---|
| `POST /auth/login`, `POST /auth/logout`, `GET /auth/me` | Login |
| `GET /home` | Everything the Home screen needs, in one call. Same shape as `reference-data/home.json`, plus the salary question and the next three dues |
| `GET /transactions`, `POST`, `PATCH /{id}`, `DELETE /{id}` | List with filters and paging; delete can be undone |
| `POST /transactions/{id}/split`, `POST /transactions/link-transfer` | Split; mark as transfer |
| `GET /transactions/to-check` | Payments to check |
| `GET /accounts`, `/categories`, `/rules`, `/favourites` and changes | Settings data |
| `GET /undiyal`, `POST /undiyal/moves` | Total, days, move out |
| `PUT /daily-limit` | New limit from a date |
| `GET /budgets`, `/bills`, `/cards`, `/goals`, `/people` and changes | Plan |
| `GET /payday` | Before the salary, on its day, or the month that runs, with its sum |
| `GET /payday/split`, `PUT` | His split. `GET /payday/now?amountPaise=` shows it for the money he has now |
| `POST /payday/start`, `/undo`, `/again`, `/stop`, `POST` and `DELETE /payday/parts/{id}/done` | Start, take back on the same day, plan the days left again, stop, tick |
| `GET /payday/past` | How each month went |
| `GET /investments` | The Investments screen in one call. Same shape as `reference-data/investments.json` |
| `POST /investments/fd`, `/stock`, `/fund`, `/gold`; sell, close and edit | Holdings |
| `POST /investments/fd` with `newBank` | Adds a bank he types, with the money in it, and its deposit. The deposit takes no money from it. A hidden bank comes back the same way |
| `GET /investments/sips` | Every SIP: amount, day, bank, next date, worth, and if the bank has too little for it in the next 7 days |
| `POST /investments/fd/preview` | Maturity sum while he types |
| `GET /funds/search?q=`, `POST /prices/refresh`, `PUT /prices/manual` | Prices |
| `GET /dues` | Bills and card bills of the next 30 days in one list, what he has, and how much would be missing |
| `GET /net-worth` | What he owns minus what he owes, its parts, the change this month, and a line with a point for each day or week |
| `GET /net-worth/year` | One year ahead, with every part of the sum, or what is missing for it |
| `GET /coach`, `/coach/ahead`, `/tips`, `/health`, `/learned`, `/why`, `/save`, `/week?ago=`, `/goals` | The money coach, one call for each page |
| `GET /coach/what-if` | One year with another salary, spending, prices, EMI or buy |
| `POST /coach/ask` | `{"text": "swiggy last month"}`. The answer with its sum, or up to three meanings |
| `POST /coach/tips/answer`, `/tips/undo` | Used, not now, not useful |
| `GET /coach/challenges`, `POST`, `DELETE /{id}` | One week challenges |
| `GET /investments/{id}/past` | What a fund did: growth, every 12 months in a row, and what his SIP could have become |
| `GET /reports/summary?from&to`, `/reports/by-category`, `/reports/net-worth` | Reports |
| `POST /import/preview`, `POST /import/confirm` | Statement import, always shown before saving |
| `GET /export.csv`, `GET /export.xlsx` | Export |
| `GET /setup`, `POST` and `DELETE /setup/{step}/skip` | The eight setup steps: done, skipped or open. "Done" is read from his data, never ticked by hand |
| `PATCH /accounts/{id}` with `balancePaise` | "This is in it now". The app works out the balance before the first entry |
| `GET /backup` | The last backup, the nightly copy, the day the database ends |
| `POST /backup/file` | `{"password"}`. One locked file with every table |
| `POST /backup/look`, `POST /backup/put-back` | The file and its password. Look changes nothing. Put back replaces everything, in one go or not at all |
| `POST /backup/nightly`, `DELETE` | A key for the nightly script. It can only fetch a locked file |
| `GET /nightly-backup`, `POST /nightly-backup/done` | For that script, with `Authorization: Bearer <key>` |
| `POST /auth/password` | `{"now", "next"}`. Logs out all other devices |
| `POST /problems` | A screen broke: kind, page, place in the code. Only written to the log |
| `POST /ingest/sms` | Shortcut and email script only. `Authorization: Bearer <token>`, body `{"text": "..."}`, and for an email also `"at"`, when it arrived |

`POST /ingest/sms` always answers quickly with `202` and one word: `saved`, `duplicate`, `ignored` or `to-check`. It never repeats the SMS back. Limit it to 60 calls a minute and 2,000 characters.

Errors use one shape: `{"code": "...", "message": "plain words"}`.
