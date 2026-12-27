#!/usr/bin/env bash
# Starts the whole app at http://localhost:8080. Needs only Docker.
set -euo pipefail
cd "$(dirname "$0")"
./setup-env.sh
docker compose --env-file .env -f infra/docker-compose.yml up --build -d --wait
echo "Open http://localhost:8080. Your login is in the .env file."
