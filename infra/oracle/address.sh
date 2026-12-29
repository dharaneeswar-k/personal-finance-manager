#!/usr/bin/env bash
# Tells DuckDNS where this server is, and keeps the containers away from Oracle's page with the server's settings.
set -euo pipefail
. "${MONEY_SETTINGS:-/etc/money/settings}"
if [ -n "${DUCKDNS_TOKEN:-}" ]; then
  # The token goes in through a file handle, so it is in no list of processes.
  answer=$(curl -4 -fsS --retry 5 --retry-all-errors --max-time 30 -K <(printf 'url = "https://www.duckdns.org/update?domains=%s&token=%s&ip="\n' "$DUCKDNS_NAME" "$DUCKDNS_TOKEN"))
  [ "$answer" = OK ] || { echo "DuckDNS did not accept the name or the token. Is the name in your DuckDNS account?" >&2; exit 1; }
fi
rule=(DOCKER-USER -d 169.254.169.254 -p tcp --dport 80 -j DROP)
iptables -C "${rule[@]}" 2>/dev/null || iptables -I "${rule[@]}"
