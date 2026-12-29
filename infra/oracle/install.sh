#!/usr/bin/env bash
# From an empty Ubuntu to the running app. Can be run again at any time: it goes on where it stopped.
# While it works, http://THE-SERVER shows how far it is. There is no SSH, so that page is the only window.
set -Eeuo pipefail
cd "$(dirname "$0")/../.."
. /etc/money/settings
export DEBIAN_FRONTEND=noninteractive
page=/run/money-progress; log=/var/log/money-install.log
mkdir -p "$page"; touch "$log"; chmod 600 "$log"
exec > >(tee -a "$log") 2>&1

# Nothing secret is printed below, but this page is open to everyone, so both secrets are cut out anyway.
show() {
  python3 - "$1" "$log" "$page/index.html" <<'PY'
import html, os, re, sys
said, log, page = sys.argv[1:]
text = open(log, errors="replace").read()[-6000:]
for name in ("APP_PASSWORD", "DUCKDNS_TOKEN"):
    value = os.environ.get(name)
    if value: text = text.replace(value, "***")
text = re.sub(r"\x1b\[[0-9;?]*[A-Za-z]", "", text)
lines = "\n".join(text.splitlines()[-15:])
with open(page + ".new", "w") as f:
    f.write(f'<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><meta http-equiv="refresh" content="10"><title>Money app</title><h1>{html.escape(said)}</h1><p>This page looks again by itself.</p><pre>{html.escape(lines)}</pre>')
os.replace(page + ".new", page)
PY
}
step() { echo "== $1"; APP_PASSWORD=$APP_PASSWORD DUCKDNS_TOKEN=${DUCKDNS_TOKEN:-} show "$1"; }
# Waits until the page is really gone, so that the app can have its port.
stop_page() { [ -z "${web:-}" ] || { kill "$web" 2>/dev/null || true; wait "$web" 2>/dev/null || true; }; web=; }
trap 'APP_PASSWORD=$APP_PASSWORD DUCKDNS_TOKEN=${DUCKDNS_TOKEN:-} show "Stopped at line $LINENO. I try again in a minute."; sleep 45; stop_page' ERR
trap stop_page EXIT

# Oracle's Ubuntu also has its own firewall. Docker opens the ports of the app itself; this one is for the page.
iptables -C INPUT -p tcp --dport 80 -j ACCEPT 2>/dev/null || iptables -I INPUT -p tcp --dport 80 -j ACCEPT
step "Starting"
python3 -m http.server 80 --directory "$page" >/dev/null 2>&1 & web=$!

step "1 of 5. Preparing the server"
if [ ! -f /swapfile ]; then fallocate -l 3G /swapfile && chmod 600 /swapfile && mkswap /swapfile >/dev/null; echo '/swapfile none swap sw 0 0' >> /etc/fstab; fi
swapon -a
apt-get -qq -o DPkg::Lock::Timeout=900 update
apt-get -qq -y -o DPkg::Lock::Timeout=900 install curl git openssl unattended-upgrades >/dev/null
printf 'APT::Periodic::Update-Package-Lists "1";\nAPT::Periodic::Unattended-Upgrade "1";\nUnattended-Upgrade::Automatic-Reboot "true";\nUnattended-Upgrade::Automatic-Reboot-Time "22:00";\n' > /etc/apt/apt.conf.d/52money

step "2 of 5. Installing Docker"
command -v docker >/dev/null || apt-get -qq -y -o DPkg::Lock::Timeout=900 install docker.io docker-compose-v2 docker-buildx >/dev/null
systemctl enable --now docker >/dev/null 2>&1

step "3 of 5. Your address"
infra/oracle/address.sh

step "4 of 5. Building the app. This takes the longest"
# The database password and the backup key are made once and stay. The rest comes from his form.
[ -f .env ] || ./setup-env.sh
sed -i -E '/^(APP_NAME|APP_USERNAME|APP_PASSWORD|SITE)=/d' .env
printf 'APP_NAME="%s"\nAPP_USERNAME=%s\nAPP_PASSWORD=%s\nSITE=%s\n' "$APP_NAME" "$APP_USERNAME" "$APP_PASSWORD" "$SITE" >> .env
. infra/common.sh
mkdir -p ml/models
infra/oracle/build.sh

step "5 of 5. Starting the app"
stop_page
# A front door made while its port was still taken stays closed for ever, even when it starts later. So always a new one.
compose rm -sf web
compose up -d --wait
infra/oracle/address.sh
systemctl enable --now money-tick.timer money-backup.timer
touch /etc/money/done
echo "== Done. https://$SITE"
