#!/usr/bin/env bash
# New version: backup, build, start, check. If it does not become healthy, the old version comes back by itself.
#   infra/update.sh              get the newest code and use it
#   infra/update.sh --no-pull    use the code that is here now
. "$(dirname "$0")/common.sh"
[ "${1:-}" = --no-pull ] || git pull --ff-only
infra/backup.sh
for part in api ml web; do
  docker image inspect "money-$part:latest" >/dev/null 2>&1 && docker tag "money-$part:latest" "money-$part:previous"
done
if ! ${BUILD:-compose build}; then
  echo "The build failed. The running app was not touched." >&2
  exit 1
fi
if compose up -d --wait; then
  docker image prune -f >/dev/null
  echo "Updated."
else
  echo "The new version is not healthy. Going back." >&2
  infra/rollback.sh
  exit 1
fi
