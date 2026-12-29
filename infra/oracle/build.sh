#!/usr/bin/env bash
# One part after the other. All at once needs more memory than this small server has.
. "$(dirname "$0")/../common.sh"
for part in api ml web; do compose --progress plain build "$part"; done
