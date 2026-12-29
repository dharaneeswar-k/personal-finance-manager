#!/usr/bin/env bash
# Hands the work to systemd, so that it goes on after a restart and tries again by itself when something fails.
set -euo pipefail
cd "$(dirname "$0")"
cp units/* /etc/systemd/system/
systemctl daemon-reload
systemctl enable money-install.service
systemctl start --no-block money-install.service
