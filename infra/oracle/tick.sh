#!/usr/bin/env bash
# Every 15 minutes: the address stays right, and a new version comes by itself once all its tests passed on GitHub.
set -euo pipefail
cd "$(dirname "$0")/../.."
infra/oracle/address.sh || true
git fetch -q origin main
new=$(git rev-parse origin/main)
[ "$new" != "$(git rev-parse HEAD)" ] || exit 0
repo=$(git remote get-url origin | sed -E 's#^https://github.com/##; s#\.git$##')
result=$(curl -fsS --max-time 30 "https://api.github.com/repos/$repo/actions/workflows/tests.yml/runs?head_sha=$new&event=push&per_page=1" \
  | python3 -c 'import json, sys; runs = json.load(sys.stdin)["workflow_runs"]; print(runs[0]["conclusion"] if runs else "none")')
[ "$result" = success ] || { echo "Version ${new:0:7} waits: its tests say $result."; exit 0; }
git merge -q --ff-only "$new"
BUILD=infra/oracle/build.sh infra/update.sh --no-pull
docker builder prune -f --filter until=720h >/dev/null
