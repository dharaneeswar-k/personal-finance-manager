# Progress

Keep this file true. Update it at the end of every phase, and before you stop for any reason.

**Current phase:** 5, waiting for bank SMS samples
**Waiting for the user:** real, masked SMS samples for slice, Union Bank and ICICI (message in `docs/06-banks-and-sms.md`)

| Phase | Status | Proof (test run, screenshot, commit) |
|---|---|---|
| 0. Setup | Done | Images built and the full Docker stack used in a browser: login, tea, undo. All test commands run |
| 1. Home screen, exact copy | Done | `compare.mjs home` PASS, 0.007%. `e2e/screenshots/phase-1/` at 360, 390, 430 in Chromium and WebKit |
| 2. Backend core | Done | 54 backend tests, on real Postgres. Every row of the spending and income table is in `MoneyRulesTest` |
| 3. Add, History, live Home | Done | `e2e/main.spec.ts`, `e2e/screenshots/phase-3/` |
| 4. Daily limit and Undiyal | Done | `UndiyalTest`, `UndiyalApiTest`, midnight browser test, `e2e/screenshots/phase-4/` |
| 5. Bank SMS | Waiting for samples | |
| 6. Plan | Not started | |
| 7. Investments | Not started | |
| 8. Reports, import, export | Not started | |
| 9. Python | Not started (only a `/health` stub) | |
| 10. Phone app and safety | Not started | |
| 11. Ready to host | Not started | |

Browser tests: 12 pass in Chromium and the same 12 in WebKit.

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
| Python, FastAPI, Uvicorn, pytest, Ruff | 3.13, 0.169.0, 0.58.0, 9.2.0, 0.17.8 |

## Defaults taken

From `docs/01-product.md`: pot name Undiyal, overspending is taken from it (switch in Settings), month starts on the 1st (Settings), Gym and Family are outside the daily limit (switch per category), tapping the pot opens the day list.

Chosen while building:

- The first daily limit he sets starts the Undiyal that same day
- A new limit always starts today, never in the past
- A refund he has not linked lowers that day's spending, so it can raise "left today" above the limit
- An entry with no category yet counts in the daily limit
- Changing "counts in my daily limit" for a category also changes old days in the pot
- A transfer shows as one line, except when the list is filtered to one account
- "I moved this to savings" only lowers the pot. It does not change account balances: the bank transfer itself is a separate entry
- An entry for an earlier day is saved at noon. Future dates are refused
- `REPAYMENT` in the docs is two types, `REPAYMENT_IN` and `REPAYMENT_OUT`, because the money can go either way
- After 5 wrong passwords, a wait of 30 seconds that doubles up to 15 minutes
- "Payments to check" is hidden on Home when there are none
- Two new icons in the same style: `other` and `income`
- Tea ₹15 (Food, Cash) is there as the first favourite

## Known problems

- Budgets cannot be added yet, so Home shows only "Add budget", which opens Plan (Phase 6)
- Plan, Reports and Notifications are placeholders
- Restarting the backend logs him out. Sessions move to the database with the session list in Phase 10
- `./start.sh` was checked here in parts (images built, then the stack started), because this workspace's network proxy needs special base images. `./dev.sh` was not run here
- Not tried on a real iPhone, only in WebKit
