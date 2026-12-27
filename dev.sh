#!/usr/bin/env bash
# For working on the code: database, backend and web together, with live reload. Ctrl+C stops all.
set -euo pipefail
cd "$(dirname "$0")"
./setup-env.sh
set -a; . ./.env; set +a
docker start money-dev-db >/dev/null 2>&1 || docker run -d --name money-dev-db -p 127.0.0.1:5433:5432 -v money-dev:/var/lib/postgresql \
  -e POSTGRES_DB=money -e POSTGRES_USER=money -e POSTGRES_PASSWORD="$DB_PASSWORD" postgres:18-alpine >/dev/null
until docker exec money-dev-db pg_isready -h 127.0.0.1 -U money >/dev/null 2>&1; do sleep 0.3; done
[ -d node_modules ] || npm ci
trap 'kill 0' EXIT
(cd api && COOKIE_SECURE=false APP_URL=http://localhost:5173 mvn -q spring-boot:run) &
npm run dev &
wait
