# 9. Phases

Run in order. A phase is done only when every line under "Done when" is true and you have seen it yourself in a browser. Then update `PROGRESS.md`, commit, and start the next phase without asking.

## Phase 0: Setup
- Read all the docs. Look at the design picture
- Check the machine: Java, Node, Python, Docker, Postgres, a Playwright browser. Install what is missing
- Make the folders, pin versions, start empty apps, add lint and tests, add one run command
- Look in `bank-sms/`. If it is empty, mention once that he can fill it any time before Phase 5, and carry on

**Done when:** one command starts web, backend and database; the web page shows the backend's health; all test commands run.

## Phase 1: Home screen, exact copy
- Build Home from `ui-reference/home.html` with `reference-data/home.json`
- The eye button works

**Done when:** `compare.mjs home` prints PASS; all 8 budgets and the "Add budget" tile are there; the eye matches `home-amounts-hidden@2x.png`; it looks right at 360, 390 and 430 px wide in Chromium and WebKit; nothing scrolls sideways. Show him the screenshot.

## Phase 2: Backend core
- Tables, login, accounts, categories, transactions, balances
- Money rules for spending, income, transfers and refunds, with tests first

**Done when:** all rows in the spending and income table in `04-money-rules.md` have a passing test; wrong password, no login and missing CSRF are refused.

## Phase 3: Add, History, live Home
- Add, edit, delete with undo, split, transfer, favourites
- Home and History use real data. The reference route still passes the comparison

**Done when:** a browser test logs in, adds ₹15 for tea in cash, and sees today's amount, the cash balance and Recent change by the right amounts, and Undo puts them back.

## Phase 4: Daily limit and Undiyal
- Limit with history, pot calculation, midnight job, pot screen, move to savings

**Done when:** every test case in `04-money-rules.md` passes; a browser test with a controlled clock crosses midnight and sees the pot grow.

## Phase 5: Bank SMS
- **Get the samples** (`06-banks-and-sms.md`). Stop and ask if they are missing
- Token, SMS address, OTP check, one parser per bank, duplicates, transfer matching, Payments to check, setup page

**Done when:** every real sample is read correctly; the same message sent twice makes one entry; an OTP message leaves no trace in the database or logs; an unknown message lands in Payments to check.

## Phase 6: Plan
- Budgets with alerts, bills with reminders, goals, lent and borrowed, yearly planner

**Done when:** each can be added, changed and removed in the browser, and Home shows the right budget numbers.

## Phase 7: Investments
- Investments and Add FD, exact copies of `ui-reference/investments.html` and `add-fd.html`
- FD sums and reminders, stocks, funds with SIP, gold, daily prices, typing a price by hand. Rules: `12-investments.md`

**Done when:** `compare.mjs investments` and `compare.mjs add-fd` print PASS; every FD test row passes; a real AMFI file is read correctly, or the reason it could not be fetched here is written down; with the price source switched off, the last price and its date stay on screen.

## Phase 8: Reports, import, export
- Reports, CSV and Excel export
- Import: ask for one statement from each bank with private details changed. Also import a simple sheet (date, amount, category, account, note), because he may log in a sheet from 1 January, and the "Spends 2027" note
- Always preview before saving

**Done when:** report totals equal the sum of the transactions in a test; importing the same file twice adds nothing; export then import gives the same totals.

## Phase 9: Python
- Service, seed rules, training command, forecast, unusual spending, "Can I afford this?"

**Done when:** tests pass; the app still works with the Python service stopped; the model is off until there is enough real data, and the screen says how much more is needed.

## Phase 10: Phone app and safety
- Install to the Home Screen, icon, splash, offline view of the last data, saving entries offline and sending them later without duplicates
- Notifications, only after he turns them on: they need the installed app
- Passkey, session list, backup and restore, security check, speed check

**Done when:** offline add works once and only once; a backup restores into an empty database; there are no high-risk dependency warnings; the first load is quick on a slow phone setting.

## Phase 11: Ready to host
- Production compose file, Caddy, ARM64 and x86 images, backup job, update and roll back steps, a short guide

**Done when:** the production setup runs locally with a clean database and passes the browser tests. Then stop. Tell him what he must do himself (accounts, domain) and ask before anything goes online.
