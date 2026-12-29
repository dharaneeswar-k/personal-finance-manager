#!/usr/bin/env bash
# The backend for browser tests: an empty throwaway database, a clock the tests can set, a made-up user.
set -euo pipefail
cd "$(dirname "$0")/../api"
docker rm -f money-e2e-db >/dev/null 2>&1 || true
docker run -d --rm --name money-e2e-db -p 127.0.0.1:5434:5432 --tmpfs /var/lib/postgresql \
  -e POSTGRES_DB=money -e POSTGRES_USER=money -e POSTGRES_PASSWORD=e2e postgres:18-alpine >/dev/null
trap 'docker rm -f money-e2e-db >/dev/null 2>&1; kill $(jobs -p) 2>/dev/null' EXIT
# The Python service too, when it is installed here. The app must also work without it.
[ -x ../ml/.venv/bin/uvicorn ] && (cd .. && MODEL_DIR=/nowhere exec ml/.venv/bin/uvicorn ml.service:app --port 8099 --no-access-log --log-level warning) &
until docker exec money-e2e-db pg_isready -h 127.0.0.1 -U money >/dev/null 2>&1; do sleep 0.3; done
[ -f target/money-api.jar ] && [ -z "$(find src pom.xml -newer target/money-api.jar -print -quit)" ] || mvn -q -B -DskipTests package
WORLD_BANK_ON=false AMFI_HISTORY_ON=false SPRING_PROFILES_ACTIVE=e2e PORT=8082 DB_URL=jdbc:postgresql://127.0.0.1:5434/money DB_PASSWORD=e2e COOKIE_SECURE=false APP_URL=http://localhost:5174 ML_URL=http://127.0.0.1:8099 \
  APP_USERNAME=ravi APP_PASSWORD=test-password-1 APP_NAME=Ravi java -jar target/money-api.jar &
wait $!
