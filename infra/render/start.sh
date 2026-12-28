#!/usr/bin/env bash
# Render gives PORT, RENDER_EXTERNAL_URL and DATABASE_URL (postgresql://user:password@host/name).
set -euo pipefail
rest=${DATABASE_URL#*://}
login=${rest%@*}
export DB_USER=${login%%:*} DB_PASSWORD=${login#*:} DB_URL="jdbc:postgresql://${rest##*@}"
export APP_URL=${APP_URL:-$RENDER_EXTERNAL_URL} SERVER_FORWARD_HEADERS_STRATEGY=native
SITE=":${PORT:-10000}" caddy run --config /etc/caddy/Caddyfile --adapter caddyfile &
PORT=8081 java -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=35 -Xss512k -jar /app.jar &
# If one of the two stops, stop: Render then starts the container again.
wait -n
exit 1
