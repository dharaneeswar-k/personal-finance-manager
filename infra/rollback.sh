#!/usr/bin/env bash
# Goes back to the version before the last update. The data stays: tables are only ever added to, so the old version can read them.
. "$(dirname "$0")/common.sh"
for part in api ml web; do docker tag "money-$part:previous" "money-$part:latest"; done
compose up -d --wait
echo "Back on the previous version."
