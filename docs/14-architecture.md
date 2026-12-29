# 14. How it is built

One Spring Boot app, one database, one small Python helper. No microservices: one person uses it.

```mermaid
flowchart LR
  phone["iPhone app<br/>React, works offline"] -->|HTTPS| caddy["Caddy<br/>HTTPS, static files"]
  sms["iPhone Shortcut<br/>bank SMS"] -->|own key| caddy
  caddy --> api["Spring Boot<br/>all rules and data"]
  api --> db[("Postgres")]
  api -.->|300 ms at most| ml["Python<br/>forecast, categories"]
  api -.->|encrypted| push["Apple or Google<br/>notifications"]
  db --> backup["Encrypted backup<br/>every night, second place"]
```

Not in the picture: once a day the app downloads fund prices from AMFI, and once a month India's price rise from the World Bank. Nothing about him is sent. All three files are read through `common/Download`, which has a time limit until the last letter, so a server that stops in the middle cannot hold up the other daily jobs.

Dotted means the app works on when that part is down.

## The backend

Each folder in `api/src/main/java/app/money` is one part, with its own addresses, logic and tables.

| Part | What it does |
|---|---|
| `rules` | How money is counted. Plain Java, no Spring, no database, so every rule is tested in milliseconds |
| `account`, `category`, `transaction` | The ledger. Every number in the app comes from its entries; no total is typed or saved by hand |
| `loan` | Loans. `LoanBook` is its only door for the other parts: Dues, Net worth, the forecast and "Can I afford this?" ask it and never read its tables |
| `payday` | One salary: the split, the month and its daily amount. It tells `undiyal` the limit, and asks `plan`, `dues` and `loan` what there is to pay |
| `coach` | The money coach. It asks the other parts and never writes in their tables. Its maths is in `rules/coach`, see `docs/16-money-coach.md` |
| `undiyal`, `budget`, `plan`, `people`, `invest`, `report`, `home` | One feature each, on top of the ledger |
| `sms`, `exchange` | Ways in: bank messages, statements, sheets. Both use the same check for doubles |
| `insight` | The only part that talks to Python |
| `backup` | One locked file with every table, and back. A new table is in it by itself; `BackupTest` puts a row in every table and checks that each one comes back |
| `setup`, `problem` | What is left to set up; a screen that broke |
| `notice`, `push` | Each feature gives its own notices; `push` sends them |
| `auth`, `settings`, `common` | Login, passkeys, settings, shared small things |

`ArchitectureTest` fails the build when: the rules use anything but plain Java, money is stored as a fraction, a part goes in a circle with another, or anything calls a controller.

## Choices that keep it right

- **Money** is whole paise in `long` and `bigint`. **Days** are always India's, from one clock that tests can set
- **Nothing twice:** each entry has a key made on the phone, and a bank reference counts once. The database refuses a second one, so a lost answer, a repeated SMS or an old statement is safe
- **Totals are counted, not kept.** Changing an old entry corrects every later number. A loan saves only how it began and what happened; its table is counted again each time, so everything can be taken back
- **Undo:** a deleted entry is only marked as deleted
- **Tables only grow:** a new version adds, never drops, so going back to the old version works
- **Private:** no message text, amounts or names in logs; messages with an OTP are dropped before saving; only Caddy has an open port; the database and Python do not

## The web app

`lib/` holds the server calls, money and date helpers, and the offline queue. `components/` holds the few approved pieces. `screens/` holds one file per screen; Settings and the setup have their own folders. `components/Broken.tsx` stands around every screen. The three designed screens are split in two: a view that only draws, compared with the approved picture, and a small part that fetches the data.

## How fast it is

Measured on 29 December 2026 with the real container, 512 MB, and 11,084 made-up entries in five years. With one processor every page's data came in under 0.45 seconds. With a tenth of a processor, like Render's free one: Home 0.4, Pay day 0.5, Coach 1.4 to 1.8 seconds. The database adds up the plain payments of each day, so old years cost little (`Ledger.dailySpending`). The web app is one file of 190 KB, kept on the phone after the first time.

## Tests

| Where | What |
|---|---|
| `api/src/test` | Rules by hand-made numbers, everything else on a real Postgres |
| `ml/tests` | Models and service, on made-up payments |
| `web/src/lib/*.test.ts` | Money and dates |
| `e2e/` | The whole app in Chromium and WebKit, and the finished containers |
| `ui-reference/compare.mjs` | The designed screens against the approved pictures |
