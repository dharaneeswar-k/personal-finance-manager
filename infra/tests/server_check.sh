#!/usr/bin/env bash
# The whole first start on a throwaway Ubuntu, as root, for GitHub. Never on a computer you use: it installs Docker and services.
set -Eeuo pipefail
[ "${GITHUB_ACTIONS:-}" = true ] || { echo "Only for GitHub's throwaway machines." >&2; exit 1; }
source=$(cd "$(dirname "$0")/../.." && pwd)
why() {
  echo "Failed at line $1"; docker ps -a || true; curl -sSk -m 5 https://localhost/api/health || true; echo; free -m; swapon --show || true
  for part in api web ml db; do echo "== $part"; docker logs --tail 25 "money-$part-1" 2>&1 | cut -c1-220 || true; done
  tail -45 /var/log/money-install.log | cut -c1-220; journalctl -u money-install --no-pager -o short-iso | tail -25 | cut -c1-200
  dmesg | grep -iE "out of memory|oom" | tail -5 || true
}
trap 'why $LINENO' ERR
systemctl stop docker.socket docker containerd 2>/dev/null || true
apt-get -qq -y purge 'docker-ce*' 'docker-buildx-plugin' 'docker-compose-plugin' 'containerd.io' 'moby-*' >/dev/null 2>&1 || true
hash -r; ! command -v docker || { echo "Docker is still here, so its installation would not be tested." >&2; exit 1; }

# As small as the real one: everything above 3 GB is locked away.
swapoff -a
all=$(awk '/^MemTotal/ { print int($2 / 1024) }' /proc/meminfo); locked=$(( (all - 3072) / 2 ))
sync; echo 3 > /proc/sys/vm/drop_caches; echo 1 > /proc/sys/vm/compact_memory
sysctl -qw vm.nr_hugepages=$locked
locked=$(awk '/^HugePages_Total/ { print $2 * 2 }' /proc/meminfo)
[ $((all - locked)) -le 3300 ] || { echo "Could only lock $locked of $all MB." >&2; exit 1; }

umask 077; mkdir -p /etc/money
printf "APP_NAME='Ravi'\nAPP_USERNAME='ravi'\nAPP_PASSWORD='Sample-password.1'\nSITE='localhost'\n" > /etc/money/settings
umask 022
git config --global --add safe.directory '*'
git clone -q "$source" /opt/money
/opt/money/infra/oracle/begin.sh
seen=no
for _ in $(seq 240); do
  [ ! -f /etc/money/done ] || break
  page=$(curl -s -m 5 http://localhost/ || true)
  case $page in *"of 5"*) seen=yes ;; esac
  case $page in *Sample-password*) echo "The progress page shows the password." >&2; exit 1 ;; esac
  case $page in *"Stopped at"*) tail -40 /var/log/money-install.log; exit 1 ;; esac
  sleep 5
done
[ -f /etc/money/done ] || { tail -60 /var/log/money-install.log; journalctl -u money-install --no-pager | tail -20; exit 1; }
[ $seen = yes ] || { echo "The progress page was never seen." >&2; exit 1; }

echo "Installed after $SECONDS seconds."
healthy() { for _ in $(seq 60); do [[ $(curl -fsSk -m 5 https://localhost/api/health 2>/dev/null) != *UP* ]] || return 0; sleep 2; done; return 1; }
healthy
jar=$(mktemp)
curl -fsSk -c "$jar" -o /dev/null https://localhost/api/health
try() { curl -sk -b "$jar" -c "$jar" -o /dev/null -w '%{http_code}' -H "X-XSRF-TOKEN: $(awk '$6 == "XSRF-TOKEN" { print $7 }' "$jar")" -H 'Content-Type: application/json' -d "{\"username\":\"ravi\",\"password\":\"$1\"}" https://localhost/api/auth/login; }
try x >/dev/null # the first answer brings the cookie
[ "$(try wrong-password-1)" = 401 ] && [[ "$(try Sample-password.1)" = 20* ]] || { echo "The login is wrong." >&2; exit 1; }
[ "$(curl -sk -b "$jar" -o /dev/null -w '%{http_code}' https://localhost/api/home)" = 200 ]
echo "Login and Home work."

/opt/money/infra/backup.sh
systemctl is-enabled money-tick.timer money-backup.timer
systemctl restart docker
healthy; echo "It comes back after a restart of Docker."
docker run --rm --network money_default caddy:2-alpine sh -c 'apk --version >/dev/null; ! nc -z -w 3 169.254.169.254 80'
echo "Containers cannot reach the settings of the server."
docker stats --no-stream --format 'table {{.Name}}\t{{.MemUsage}}'; free -m; uname -m
used=$(awk -v l="$locked" '/^MemTotal/ { t = $2 } /^MemAvailable/ { a = $2 } END { print int((t - a) / 1024 - l) }' /proc/meminfo)
echo "In use: $used MB, $((used * 100 / 3072))% of 3 GB."
[ $((used * 100 / 3072)) -ge 20 ] || { echo "Under 20%: Oracle could see the server as unused. Make it smaller." >&2; exit 1; }
