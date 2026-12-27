# Shared by the scripts in this folder. Not started by itself.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
[ -f .env ] || { echo "There is no .env file yet. Run ./start.sh or see docs/13-server-guide.md." >&2; exit 1; }
set -a; . ./.env; set +a
FILES=(-f infra/docker-compose.yml)
[ -z "${SITE:-}" ] || FILES+=(-f infra/docker-compose.prod.yml)
[ -z "${EXTRA_COMPOSE:-}" ] || FILES+=(-f "$EXTRA_COMPOSE")
compose() { docker compose --env-file .env "${FILES[@]}" "$@"; }
