#!/usr/bin/env bash
# One encrypted backup: 7 daily and 4 weekly copies in backups/, and a second place if OFFSITE is set. For cron, every night.
. "$(dirname "$0")/common.sh"
: "${BACKUP_KEY:?Set BACKUP_KEY in .env}"
umask 077
mkdir -p backups/daily backups/weekly
now=$(TZ=Asia/Kolkata date +%Y-%m-%d_%H%M%S)
file=backups/daily/money-$now.dump.enc
trap 'rm -f "$file.part"' EXIT

# Saved logins are left out: a stolen backup should not open the app.
compose exec -T db pg_dump -U money -Fc --exclude-table-data='spring_session*' money \
  | openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass env:BACKUP_KEY -out "$file.part"
# Read it back before trusting it.
openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -pass env:BACKUP_KEY -in "$file.part" | compose exec -T db pg_restore --list >/dev/null
mv "$file.part" "$file"
[ "$(TZ=Asia/Kolkata date +%u)" != 7 ] || cp "$file" backups/weekly/
# The names start with the date, so the order of the names is the order in time.
keep() { find "$1" -name '*.enc' | sort -r | tail -n "+$(($2 + 1))" | while IFS= read -r old; do rm -- "$old"; done; }
keep backups/daily 7
keep backups/weekly 4

away=false
if [ -n "${OFFSITE:-}" ]; then
  # OFFSITE is an rclone address such as "b2:my-bucket/money". Its keys are in infra/rclone.conf, which is not in git.
  second() {
    docker run --rm --user "$(id -u):$(id -g)" -v "$PWD/infra/rclone.conf:/config/rclone/rclone.conf:ro" -v "$PWD/backups:/backups:ro" ${OFFSITE_DOCKER_ARGS:-} rclone/rclone "$@"
  }
  # Copy, never sync: a new, empty server must not empty the second place. Copies older than 90 days are removed there.
  if second copy /backups "$OFFSITE" && second delete --min-age 90d "$OFFSITE"; then away=true; else echo "The copy to the second place failed." >&2; fi
fi
compose exec -T db psql -qU money -d money -c "insert into backup_log (size_bytes, off_site) values ($(stat -c %s "$file" 2>/dev/null || stat -f %z "$file"), $away)"
echo "Saved $file"
[ -z "${OFFSITE:-}" ] || $away
