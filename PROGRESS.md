# Progress

Keep this file true. Update it at the end of every phase, and before you stop for any reason.

**Current phase:** 2.0 is complete, all five steps. Next: his feedback from the iPhone
**Before 27 January 2027:** move the data out of Render's free database. The steps are in the app: Settings, Backup, "Your free database ends on 27 January"
**The data on Render is only for testing** (he said so on 29 December 2026): losing it is no problem, so the move to Neon can start empty, without a backup. Still ask before deleting anything, and ask again once he enters his real numbers
**Waiting for the user:** a server and a domain if they want it online. One masked statement per bank, one masked slice email, and SMS for card, ATM and failed payments

| Phase | Status | Proof (test run, screenshot, commit) |
|---|---|---|
| 0. Setup | Done | Images built and the full Docker stack used in a browser: login, tea, undo. All test commands run |
| 1. Home screen, exact copy | Done | `compare.mjs home` PASS, 0.007%. `e2e/screenshots/phase-1/` at 360, 390, 430 in Chromium and WebKit |
| 2. Backend core | Done | 54 backend tests, on real Postgres. Every row of the spending and income table is in `MoneyRulesTest` |
| 3. Add, History, live Home | Done | `e2e/main.spec.ts`, `e2e/screenshots/phase-3/` |
| 4. Daily limit and Undiyal | Done | `UndiyalTest`, `UndiyalApiTest`, midnight browser test, `e2e/screenshots/phase-4/` |
| 5. Bank SMS | Done for ICICI and Union Bank | `ParserTest`, `SmsApiTest`, `e2e/sms.spec.ts`. All 5 real messages read correctly (checked outside git) |
| 6. Plan | Done | `PlanTest`, `PlanRulesTest`, `e2e/plan.spec.ts`. The real, logged-in Home with typed-in sample numbers differs 0.003% from the approved picture (`e2e/real-home.spec.ts`) |
| 7. Investments | Done. Live fund prices work on Render, seen in his screenshot of 29 December | `compare.mjs` investments 0.025%, add-fd 0.000%. `InvestmentRulesTest`, `InvestmentTest`, `e2e/invest.spec.ts` |
| 8. Reports, import, export | Done, real statements not checked | `SheetRowsTest`, `ReportsTest`, `e2e/reports.spec.ts`. A statement read twice adds nothing |
| 9. Python | Done, category model off until there is enough real data | 12 Python tests, `InsightTest`, `e2e/insight.spec.ts`. Settings shows how many payments are missing |
| 10. Phone app and safety | Done | `SafetyTest`, `PushCryptoTest` (the example in the standard), `e2e/phone.spec.ts`: offline entries and a lost answer both give one entry. Backup restored into an empty database. 0 package warnings from `npm audit`. First load on slow 4G with a 4x slower processor: 1.4 s, again: 0.3 s |
| 11. Ready to host | Done, nothing is online | Production compose with HTTPS and a clean database passes the browser tests (24, the other 5 need development-only screens). Update, automatic rollback, password change, backup and restore scripts were run |
| 12. Credit card, FD card version | Done, only on sample data | `CardBillTest`, `CardTest`, `e2e/card.spec.ts`, `e2e/screenshots/phase-12/`. Card SMS and email are not read: no real sample yet |

| 2.0, step 1. Menu and Home | Done, not seen on the iPhone yet | He keeps the look and wants it easier to use. Home, Spends, +, Dues, Net worth. `DuesTest`, `e2e/menu.spec.ts`, `e2e/screenshots/phase-13/`. The three approved pictures still match, `docs/02-ui-rules.md` says what is newer than them |
| 2.0, step 2. Net worth | Done, not seen on the iPhone yet | Change this month, own and owe side by side, the line till now, one year ahead with its sum. `AheadTest`, `NetWorthTest`, `e2e/worth.spec.ts`, `e2e/screenshots/phase-14/` |
| 2.0, his extra wish. Any bank, SIPs, calculator | Done, not seen on the iPhone yet | "Add another bank" in Add FD, "Add a SIP", one page with all SIPs, SIP calculator. SIPs are also in Dues, Net worth and "Can I afford this?". `SipTest`, `web/src/lib/sip.test.ts`, `e2e/sip.spec.ts`, `e2e/screenshots/phase-15/` |
| 2.0, his extra wish. Gold price | Done on sample data. The first real change shows after the next market day | He types the shop price once, then it moves with the gold funds in AMFI's file. Change since the last market day, in a week, in a month, a line, the sum, and a notification from 2%. Fund names no longer end in ";;": AMFI added two columns. `GoldMarketTest`, `AmfiPricesTest`, `InvestmentTest`, `e2e/gold.spec.ts`, `e2e/screenshots/phase-16/` |
| 2.0, step 3. Loans and EMIs | Done on sample data, not seen on the iPhone yet | Track, pay, pay early, close, new rate, all EMIs as a sheet. "Can I take this EMI?", no-cost EMI, which loan first. EMIs are in Dues, Home, Net worth, the year ahead, the month forecast and "Can I afford this?". `LoanPlanTest`, `LoanChoicesTest`, `LoanTest`, `e2e/loan.spec.ts`, `e2e/screenshots/phase-17/`. The new tables were put on a copy of the version 9 database |
| 2.0, step 4a. Seven places in the menu, Plan, Pay day | Done on sample data, not seen on the iPhone yet | The salary is split when it comes: must pay, save, invest, and an amount for each day. `SalarySplitTest`, `PayDayTest`, `web/src/lib/payday.test.ts`, `e2e/payday.spec.ts`, `e2e/screenshots/phase-18/`. Dues is now the page Plan, with goals and budgets |
| 2.0, step 4b. Money coach | Done on sample data, not seen on the iPhone yet | Looks ahead with chances and checks itself on his old weeks, tips with one button each, health check, habits, why more or less, where to save, what if, one week challenges, a question box, and what his funds did before. All in the app, no AI service. `docs/16-money-coach.md`, `rules/coach` tests, `CoachTest`, `OutsideNumbersTest`, `OldPricesTest`, `e2e/coach.spec.ts`, `e2e/screenshots/phase-19/` |
| 2.0, step 5. Settings and first setup | Done, not seen on the iPhone yet | Settings is one short page with a page for each topic. "Set up your app" in eight steps. `SetupTest`, `web/src/lib/setup.test.ts`, `e2e/settings.spec.ts`, `e2e/screenshots/phase-20/` |
| 2.0, ready for real use | Done, not tried on his Google account or on Neon | Backup and put back inside the app, nightly copy into Google Drive, move to another database, new password in the app, a way out when a screen breaks, five years of entries timed. `SafeTest`, `BackupTest`, `LedgerTest`, `web/src/lib/money-backup.test.ts`, `infra/tests`, `docs/14-architecture.md` "How fast it is" |

Browser tests, 29 December: 69 in Chromium, all pass. In Safari's engine (WebKit) 66 pass, 3 are skipped there because they need Chromium. In both, one or two tests were corrected after the full run and then passed alone. GitHub runs both engines on every push
Backend: 319 tests. Python: 23, with the start script and the backup opener. Web units: 27. The three approved pictures match: 0.007%, 0.025%, 0.000%
`compare.mjs investments` sometimes prints FAIL with 0.436%. The approved page itself draws one pixel lower in about one of three runs; the app's own picture is the same file each time. Run it again, do not change the limit
30 December 2026, on his Windows PC with his own Chrome: 68 of 70 browser tests pass. The other two fail there without the reset change too: `real-home` differs 0.077% or 0.280% from run to run (limit 0.1%), and the backup test waits for a download while real Chrome opens the share window
28 December 2026, on his Windows PC through a free ngrok link: offline mode fixed for ngrok's warning page. In Chrome, 6 of 7 `e2e/phone.spec.ts` tests pass on the containers (1 needs the development server). Not checked in WebKit or on the iPhone

## Versions pinned

Checked on 27 December 2026.

| Part | Version |
|---|---|
| Java, Spring Boot | 25 (LTS), 4.2.1 |
| Postgres | 18 |
| Node | 22 |
| React, React Router, TanStack Query | 19.3.1, 8.5.5, 5.108.11 |
| Vite, TypeScript, Vitest, Oxlint | 8.4.6, 7.1.2, 5.1.2, 1.99.0 |
| Playwright | 1.63.0, not the newest: it matches the browser already in the cloud workspace |
| scikit-learn, NumPy, joblib | 1.10.0, 2.5.5, 1.6.0 |
| fastexcel, ArchUnit | 0.20.4, 1.5.1 |
| vite-plugin-pwa, Workbox | 2.0.0, 7.4.1, with glob and minimatch raised to fixed versions in `package.json` |
| Python, FastAPI, Uvicorn, pytest, Ruff | 3.13, 0.169.0, 0.58.0, 9.2.0, 0.17.8 |

## Defaults taken

From `docs/01-product.md`: pot name Undiyal, overspending is taken from it (switch in Settings), month starts on the 1st (Settings), Gym and Family are outside the daily limit (switch per category), tapping the pot opens the day list.

Chosen while building:

- The first daily limit he sets starts the Undiyal that same day
- A new limit always starts today, never in the past
- A refund he has not linked lowers that day's spending, so it can raise "left today" above the limit
- An entry with no category yet counts in the daily limit
- An EMI "fits" when 10% of the income stays free and all EMIs are at most 40% of it. The page says so
- The app asks for the bank's charge for closing early only as a choice, and says when it is not known
- Changing "counts in my daily limit" for a category also changes old days in the pot
- A transfer shows as one line, except when the list is filtered to one account
- "I moved this to savings" only lowers the pot. It does not change account balances: the bank transfer itself is a separate entry
- An entry for an earlier day is saved at noon. Future dates are refused
- `REPAYMENT` in the docs is two types, `REPAYMENT_IN` and `REPAYMENT_OUT`, because the money can go either way
- After 5 wrong passwords, a wait of 30 seconds that doubles up to 15 minutes
- "Payments to check" is hidden on Home when there are none
- Two new icons in the same style: `other` and `income`
- Tea ₹15 (Food, Cash) is there as the first favourite

Bank SMS:

- He finds the design a little big. Settings, Screen, "Smaller text and cards" shows it at 90% on his phone only (`web/src/lib/size.ts`). Off by default, so the reference check stays the same. Tested in Chromium as a phone, not yet on his iPhone
- slice sends no SMS, only email. `SliceParser` reads its UPI debit and credit emails (styles taken from his 3 real ones). `infra/gmail/slice-mail.gs` sends them from his Google account. Works since 28 Dec: 3 real money-in emails were read. Money out not yet seen live
- Not covered yet, because there is no sample: card payment, ATM withdrawal, failed or reversed payment. They wait in "Payments to check"
- The first message from a bank teaches that account's last digits. Other digits are never guessed
- "Never share OTP" at the end of a normal payment is a warning, not an OTP. A message that carries an OTP is dropped before anything is saved
- A message no parser can read is kept with every unknown capitalised word hidden, for 30 days
- The words for the iPhone automations are `debited`, `Dr Rs`, `credited` and `Credited`
- On his iPhone 13 (iOS 26.2), 28 Dec: ICICI "credited" works with the phone unlocked. With it locked, 3 of 3 were missed, although "Allow Running When Locked" is on. A second shortcut that sends the copied SMS works

Plan, investments, reports, import:

- Unread notices change only what a screen reader says on the bell: the design has no dot
- Import of rows older than the account's first day keeps the balance he typed
- In an import, "maybe the same" rows start unticked. An unknown category name goes to "Payments to check"
- What you are worth: one point each month, saved at 23:55 and drawn from the last one
- A price he paid is replaced by the fund's own price when one is known

Python and "Can I afford this?":

- It counts up to the day before the next salary in Bills, or to the month's end when there is none
- The model never sees payments to people. Forecast is hidden when Python is stopped
- At most one unusual spending question a day, only above ₹500 and with 20 earlier payments in that category

Phone and safety:

- The last data and unsent entries stay on the phone. Logging out removes the data; unsent entries stay until they are sent
- Notifications hide amounts, come between 8:00 and 22:00, and only through Apple, Google, Mozilla or Microsoft
- Logins last 30 days and survive a restart. Backups leave them out
- The server's notification keys are made in the database the first time they are needed

Credit cards (asked for on 28 December):

- Works for a card backed by an FD and for normal cards. Rules in `docs/04-money-rules.md`
- The card icon is new, drawn in the style of the others
- When he does not know what is on the last bill, all he owes counts as this bill, so no payment is missed
- An unpaid bill moves into the next one when that is made. Interest and fees are entries he adds himself
- A payment the bank already reported, still in "Payments to check", is used instead of a second one
- Left for later: best card today, rewards, EMI, yearly fees, 30% limit warning, reading card messages

2.0 (asked for on 28 December):

- The look stays. He saw three new styles and said the UI is fine, the way to use it is not
- Old addresses keep working: `/plan` opens Dues, `/plan/bills` and the others did not move, so old notifications still open
- Dues looks 30 days ahead. Income that is late counts only after he confirms it
- The salary question comes only when nothing came this month and no regular income is known
- `/api/reports` still sends the net worth, for phones that have not loaded the new version yet
- Bank and cash icons are new, drawn in the style of the others
- The net worth line is counted back from his entries, no longer saved each night. The table `net_worth` stays, unused, so going back to the old version works
- One year ahead uses plain sums, not a model, so he can check every part. Rules in `docs/04-money-rules.md`
- A deposit in a bank he adds by hand takes no money from that bank: he types what is in it now, after the deposit
- The bank is one he can use everywhere, like the first three. Undo hides it again
- The Mutual fund form is for one-time buys. A SIP has its own form, so there is one clear way
- SIP calculator starts with ₹5,000, 10 years, 12% and prices up 6%. Only a start, he changes them
- The browser tests now fail when any text runs out of its card, not only when the page moves sideways
- After a split or bonus, the old prices of that stock change with it, so the line does not jump
- The coach counts with plain Java in the app, not with an AI service and not in Python: free, private, and small enough for Render
- With less than 4 weeks of entries the coach counts with his daily limit and shows no chances
- "Good" and "Look here" in the health check use common rules of thumb: 3 months of money, 20% saved, EMIs under 40%, cards under 30%
- "Not now" hides a tip for 2 weeks, "Not useful" for a year. A payment that is not safe always comes back the next day
- The question box understands English only. It shows up to three meanings when it is not sure
- The app downloads old fund prices for all funds, 6 months every 6 hours, so AMFI does not learn which funds he has

Settings, setup and backup (step 5, 29 December):

- Home asks "Set up your app" while two or more of balances, salary, bills and limit are open. With only the salary open it asks the old question
- Accounts ask "What is in it now", not the balance before the first entry. He knows the first one
- The limit in the setup is the sum of Pay day, so both pages say the same number. He can type another
- A backup is one file, locked with his password of that day (PBKDF2 with 600,000 rounds, AES-256). It leaves out logins, the password and the list of all funds
- The nightly copy is fetched by a script in his own Google account, so this server never gets a key to his Drive. The script's key can only fetch a locked file
- "Also keep the app awake" is off at first: the 750 free hours a month are shared by all his Render apps
- Restore replaces everything or nothing. The password of now stays
- The web app stays one file of 190 KB. Split into parts, a phone that is offline or has the old version could miss one
- GitHub makes update requests for libraries once a month, in one bundle for each part. Nothing is merged by itself

Render (asked for on 28 December):

- One container with everything, `infra/render/`, and `render.yaml`. Browser tests pass on it with 512 MB (25, 5 need development-only screens). Start at a tenth of a processor: about 55 s
- The database is Render's free one, deleted after 30 days, so it is a demo. For real data: Neon, see `docs/15-render.md`
- Live on Render since 28 December: https://money-demo-7u9n.onrender.com, started in 39 s there. The first deploys failed because `APP_PASSWORD` was too short. The page itself was not opened from this workspace, its network blocks the address

Reset my data (Settings, asked for on 30 December 2026):

- Asks for the password, then empties everything he typed and puts the first-day accounts, categories, shops and Tea back. No undo, the page leads to Backup first
- The login, passkeys, notifications, SMS key, nightly backup with its log and public prices stay, so nothing has to be set up again
- It also clears unsent entries on the phone that is used. Another phone with unsent entries can still send them later
- A trained category model is a file, not in the database, so it stays
- A new table must be added to `api/src/main/resources/db/reset.sql` or to the kept list in `ResetTest`, else that test fails

## Known problems

- The nightly script was tested with stand-ins for Google's services, not in a real Google account
- The move of the database was tested with the real container and an encrypted Postgres 18, not on Neon
- The share sheet for a backup file, and the day list and date box, were not tried on a real iPhone
- `compare.mjs investments` sometimes says 0.436%. The app's picture is the same each time; the reference page sometimes draws one card edge half a pixel lower. Run it again
- AMFI's file with old fund prices was never read yet: this workspace's network blocks it, and Render reads it only when he has a fund with an AMFI number. The reader is tested on made-up rows in the published layout. The log line "Old fund prices of …" shows if it works. The World Bank address works, seen in the log on 29 December 2026: 12 years read
- The coach was only tried on made-up weeks. How well it looks ahead for him is shown on its own page, after about 6 weeks of entries
- Pongal and Deepavali are written in the app up to January 2028
- The live AMFI price file was never read here: this workspace's network blocks `portal.amfiindia.com`. The reader is tested on made-up rows in the published layout. The first evening online will show if it works
- Bank statement layouts are guessed from column names. Not checked with a real file from any of the three banks
- A real push from Apple was not tried. The encryption matches the example in the standard, and sending was tested against a stand-in
- Face ID was tested with Chromium's test passkey, not on an iPhone. Nothing was tried on a real iPhone
- The ARM images build (GitHub workflow, all three), but were not started on an ARM server
- `./start.sh` needs other base images in this workspace because of its proxy, so here the images were built with those
