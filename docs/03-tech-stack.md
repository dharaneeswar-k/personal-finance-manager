# 3. Tech stack

The user chose Spring Boot, React and Python. The rest is picked to stay light, because it will run on one small free server.

| Part | Use |
|---|---|
| Phone app | React with TypeScript, Vite, React Router, TanStack Query. Plain CSS or CSS modules with variables. No UI component library |
| Installable | `vite-plugin-pwa`: manifest, service worker, Apple touch icon |
| Backend | Java (current LTS), Spring Boot (current stable), Maven, Spring Web, Security, Data JPA, Validation, Actuator |
| Database | PostgreSQL, Flyway for table changes |
| Python service | FastAPI, scikit-learn, pandas, joblib. Private: only the backend may call it |
| Web server | Caddy: HTTPS, serves the React build, passes `/api` to Spring Boot |
| Running it | Docker Compose |
| Tests | JUnit 5, Testcontainers, pytest, Vitest, Playwright |

Check the current stable versions at the start and write them in `PROGRESS.md`. If a newest major version breaks something you need, use the one before and note why.

## Folders

```
CLAUDE.md  PROGRESS.md  README.md
docs/  ui-reference/  reference-data/  bank-sms/
web/        React app
api/        Spring Boot
ml/         Python service
infra/      docker-compose.yml, Caddyfile, backup script
e2e/        Playwright tests
```

## How the parts talk

```
iPhone app ---- HTTPS ----> Caddy ----> Spring Boot ----> Postgres
iPhone Shortcut -- token --> Caddy ----> Spring Boot ----> Python (private)
```

## Backend rules

- One Spring Boot app with clear packages: `auth`, `account`, `transaction`, `category`, `budget`, `undiyal`, `sms`, `plan`, `investment`, `price`, `report`, `importer`, `ml`. No microservices.
- Controllers stay thin. Money rules live in plain Java classes with unit tests.
- If the Python service is down, everything else keeps working and rules decide the category.
- Java must fit a small server: set `-XX:MaxRAMPercentage`, keep the connection pool small.
- Build images for both ARM64 and x86, since the planned free server is ARM.

## Login

- One user, created on first run from environment variables. No sign-up page.
- Password hashed with Argon2 or bcrypt. Session in an `HttpOnly`, `Secure`, `SameSite=Lax` cookie, with CSRF protection. No tokens in `localStorage`.
- Slow down after repeated wrong passwords.
- Add a passkey (Face ID) in Phase 10, using Spring Security's own support if the version has it. Keep the password as a fallback.
- The iPhone Shortcut uses its own long random token. It may only send SMS, and nothing else. Store only its hash. He can replace it in Settings.

## Local setup

- `docker compose up` starts everything when Docker is available.
- If Docker is not available where you run, install Postgres directly or use an embedded Postgres for tests. Do not switch to H2: it behaves differently.
- Give him one command to run it all, and write it in the main README.
