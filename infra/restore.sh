#!/usr/bin/env bash
# Puts a backup into an EMPTY database. It refuses when there is already data.   infra/restore.sh backups/daily/FILE
. "$(dirname "$0")/common.sh"
file=${1:?Which file? Look in backups/daily}
: "${BACKUP_KEY:?Set BACKUP_KEY in .env, the one used for this backup}"
compose up -d --wait db
query() { compose exec -T db psql -U money -d money -Atc "$1"; }
if [ "$(query "select count(*) from information_schema.tables where table_schema = 'public'")" != 0 ]; then
  echo "This database is not empty, so nothing was changed. See 'Restore' in docs/13-server-guide.md." >&2
  exit 1
fi
openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -pass env:BACKUP_KEY -in "$file" | compose exec -T db pg_restore -U money -d money --no-owner --exit-on-error --single-transaction
echo "Restored $(query 'select count(*) from txn where deleted_at is null') entries. Now run: infra/up.sh"
