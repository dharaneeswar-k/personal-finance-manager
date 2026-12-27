# Money app

A personal money app for one person: daily limit, Undiyal (savings pot), accounts, history. React, Spring Boot, Python, Postgres.

## Run it

You need only Docker.

```bash
./start.sh
```

Then open http://localhost:8080. The first run makes a `.env` file with your username and password. Open that file to see them. Your data stays in a Docker volume when you stop or update.

First time in: tap your name on Home to open Settings, then set your daily limit and what each account has now.

To stop:

```bash
docker compose --env-file .env -f infra/docker-compose.yml down
```

## Work on the code

You need Docker, Java 25, Maven and Node 22. This runs everything with live reload at http://localhost:5173.

```bash
./dev.sh
```

| Test | Command |
|---|---|
| Money rules, database, API | `cd api && mvn test` |
| Web units | `npm test` |
| Browser (starts its own empty app) | `npm run e2e` |
| Home against the design (with `./dev.sh` running) | `npm run compare` |
| Python | `pip install -r ml/requirements-dev.txt && python -m pytest ml` |

| Folder | What |
|---|---|
| `api/` | Spring Boot. The money rules are plain Java in `app.money.rules` |
| `web/` | React app |
| `ml/` | Python service (only a health check until Phase 9) |
| `infra/` | Docker Compose and Caddy |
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
