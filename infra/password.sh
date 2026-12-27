#!/usr/bin/env bash
# Changes the password and logs out everywhere. The password is typed here, never put in a command or a file.
. "$(dirname "$0")/common.sh"
read -rsp "New password (10 characters or more): " one; echo
read -rsp "Again: " two; echo
[ "$one" = "$two" ] || { echo "They are not the same. Nothing was changed." >&2; exit 1; }
[ "${#one}" -ge 10 ] || { echo "Too short. Nothing was changed." >&2; exit 1; }
hash=$(printf %s "$one" | docker run --rm -i caddy:2-alpine caddy hash-password --algorithm bcrypt --bcrypt-cost 12 | tr -d '\r\n')
case $hash in '$2'*) ;; *) echo "Could not make the password hash. Nothing was changed." >&2; exit 1 ;; esac
compose exec -T db psql -qU money -d money -v ON_ERROR_STOP=1 -v hash="{bcrypt}$hash" <<'SQL'
begin;
update app_user set password_hash = :'hash';
delete from spring_session;
commit;
SQL
echo "Changed. Log in again on every device."
