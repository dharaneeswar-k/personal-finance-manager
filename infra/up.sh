#!/usr/bin/env bash
# Starts the app, or brings it to what is in this folder now.
. "$(dirname "$0")/common.sh"
mkdir -p ml/models
compose up -d --wait "$@"
