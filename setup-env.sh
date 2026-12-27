#!/usr/bin/env bash
# Makes .env with random passwords the first time. Never overwrites it.
set -euo pipefail
cd "$(dirname "$0")"
if [ ! -f .env ]; then
  secret() { head -c 64 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c "$1"; }
  umask 077
  printf 'APP_USERNAME=me\nAPP_PASSWORD=%s\nAPP_NAME=Dharaneeswar\nDB_PASSWORD=%s\nBACKUP_KEY=%s\n' "$(secret 16)" "$(secret 32)" "$(secret 40)" > .env
  echo "Made .env with your username and password. Open that file to see them."
fi
# An .env from before backups existed gets its key once.
if ! grep -q '^BACKUP_KEY=' .env; then printf 'BACKUP_KEY=%s\n' "$(head -c 64 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 40)" >> .env; fi
