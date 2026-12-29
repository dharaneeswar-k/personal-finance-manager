# Money app

A personal money app for one person: daily limit, Undiyal (savings pot), bank SMS, budgets, bills, goals, friends, investments and reports. It installs on the iPhone and works offline. React, Spring Boot, Python, Postgres.

How it is built: `docs/14-architecture.md`. Putting it on a server: `docs/13-server-guide.md`. Free on Oracle, always on, from one form: `docs/18-oracle.md`. Free on Render, from a phone: `docs/15-render.md`.

## Run it

You need only Docker.

```bash
./start.sh
```

Then open http://localhost:8080. The first run makes a `.env` file with your username and password. Open that file to see them. Your data stays in a Docker volume when you stop or update.

First time in: tap "Set up your app" on Home. It goes through balances, salary, bills and the daily limit, one page each.

How to use it, day by day: `docs/17-user-guide.md`.

To stop:

```bash
docker compose --env-file .env -f infra/docker-compose.yml down
```

Backups inside the app: Settings, Backup. One locked file with everything, which any copy of this app can put back. Without the app, `infra/open_backup.py` opens it.

Or a backup of the whole database in `backups/`, for a server. Keep `BACKUP_KEY` from `.env` in your password manager, without it a backup cannot be opened:

```bash
infra/backup.sh
```

## Work on the code

You need Docker, Java 25, Maven and Node 22. This runs everything with live reload at http://localhost:5173.

```bash
./dev.sh
```

| Test | Command |
|---|---|
| Money rules, database, API, architecture | `cd api && mvn test` |
| Web units | `npm test` |
| Browser (starts its own empty app) | `npm run e2e` |
| Home against the design (with `./dev.sh` running) | `npm run compare` |
| Python, start script, backup opener | `pip install -r ml/requirements-dev.txt && python -m pytest ml infra` |
| Browser, with Safari's engine | `npx playwright install --with-deps webkit && WEBKIT=1 npm run e2e` |

| Folder | What |
|---|---|
| `api/` | Spring Boot. The money rules are plain Java in `app.money.rules` |
| `web/` | React app |
| `ml/` | Python service for the forecast, unusual spending and the category model. How to train it: `ml/README.md` |
| `infra/` | Docker Compose, Caddy, backup, restore, update, rollback |
| `e2e/` | Browser tests and screenshots |

# Starter kit

For you, Dharaneeswar. The AI reads `CLAUDE.md`; you only need this page.

## Words to type in Claude Code

`CONTINUE` after a break or in a new session, `STATUS` to see where it is.

## Do this first if you can

Fill in the three files in `bank-sms/` with your real bank messages, with private details changed. Then the AI does not have to stop and ask you in Phase 5. `bank-sms/README.md` says what to change.

These files are kept out of git on purpose. If your workspace starts from a GitHub repo, they won't be there, so just paste the messages in the chat when the AI asks.

## What is inside

| Path | What |
|---|---|
| `CLAUDE.md` | Main instructions for the AI |
| `PROGRESS.md` | What is done and what is next |
| `docs/` | Features, money rules, investments, tech stack, phases, testing, hosting |
| `ui-reference/` | Exact copies of the approved screens (Home, Investments, Add FD), icons, fonts, and a script that checks the build against them |
| `reference-data/` | The sample numbers shown in the designs |
| `bank-sms/` | Where your sample messages go |
| `ml/` | First set of category rules for the Python part |

To see the design, open `home.html`, `investments.html` or `add-fd.html` from `ui-reference/` in any browser. Keep them in their folder so they find the fonts.

## What it will ask you for

- Bank SMS samples, and later one statement from each bank
- Hosting accounts, when you want it online. It will not sign up or pay for anything by itself.
