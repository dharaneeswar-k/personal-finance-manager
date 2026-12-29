# 10. Testing

## At the end of every phase

1. Run all tests, not only the new ones
2. Start the whole app
3. Open it with Playwright at 390 x 844, with touch on
4. Do what a person would do: log in, tap, type, go back, reload
5. Take screenshots and **look at them**. Compare with the design pieces
6. Check the browser console and the backend log for errors, and for private data
7. Fix, and repeat until it is clean
8. Save screenshots in `e2e/screenshots/phase-N/` (sample data only) and write the proof in `PROGRESS.md`

If the browser cannot start here, try to fix it. If it still cannot, say so, mark the phase "built, not checked in a browser", and give him the command to check it himself.

## Kinds of tests

| Kind | For |
|---|---|
| Unit (JUnit) | Money rules, Undiyal, parsers, duplicates |
| Database (Testcontainers, real Postgres) | Queries, unique keys, table changes from empty |
| API | Login, refusals, bad input, the SMS address |
| Python (pytest) | Text cleaning, thresholds, a time-based test split |
| Browser (Playwright) | The main paths below |
| Picture | `ui-reference/compare.mjs` for `home`, `investments` and `add-fd`, on every run once built |

## Main paths for the browser

1. Log in, see Home, hide and show amounts, reload: the choice stays
2. Add an expense, see the numbers change, undo
3. Spend more than the limit: Home says how much over
4. Cross midnight: the pot changes, the day starts fresh
5. Send a sample SMS to the address: it appears on Home
6. Clear a payment in Payments to check, with "always" on; the next one from that shop is sorted by itself
7. Go over a budget: warning at 80%, then at 100%
8. Add an FD of ₹50,000 at 7% for 12 months: it shows ₹53,593, appears in Investments, and the daily limit and Undiyal do not move
9. Offline: add an expense, come back online, one entry exists
10. A new app: the setup from balances to the daily limit, which is the sum of Pay day
11. Make a backup, change everything, put it back: all is as before

## Rules

- Control the clock in tests. Do not wait for real midnight.
- Test data is made up. Never use his real balances or messages in screenshots.
- Never skip, weaken or delete a test to get a pass. Never raise the comparison limit.
- When you fix a bug, first write a test that shows it.
- `infra/tests/sample.moneybackup` was made by the app on 10 January 2027 (test clock) with made-up entries. It must always open, in Java and in Python. Never make it again because a test fails: then his old backups would fail too.
