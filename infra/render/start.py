"""Starts the web server, the backend and the Python helper in one container, and stops all when one of the first two stops."""

import os
import signal
import subprocess
import sys
import time
import urllib.request
from urllib.parse import parse_qsl, unquote, urlencode, urlsplit


def database(url: str) -> dict[str, str]:
    """postgresql://user:password@host/db?sslmode=require, as Neon shows it, in the form Java wants."""
    u = urlsplit(url.strip().strip("'\""))
    if u.scheme not in ("postgres", "postgresql") or not (u.hostname and u.username and u.password and u.path.strip("/")):
        sys.exit("DATABASE_URL is not right. It must start with postgresql:// and have a user, a password, a host and a name.")
    # Java spells this one differently.
    names = {"channel_binding": "channelBinding"}
    query = {names.get(k, k): v for k, v in parse_qsl(u.query)}
    # Neon also gives an address with a pool in front. The backend has its own pool, and updating the tables needs the plain address.
    first, dot, rest = u.hostname.partition(".")
    host = first.removesuffix("-pooler") + dot + rest
    # A name without a dot is a database in Render's own private network. Anything else crosses the internet.
    if dot:
        query.setdefault("sslmode", "require")
    return {
        "DB_URL": f"jdbc:postgresql://{host}:{u.port or 5432}{u.path}" + (f"?{urlencode(query)}" if query else ""),
        "DB_USER": unquote(u.username),
        "DB_PASSWORD": unquote(u.password),
    }


def around(env: dict[str, str]) -> dict[str, str]:
    """What the backend has to know about the place where the database is."""
    if "." not in urlsplit(env["DB_URL"].removeprefix("jdbc:")).hostname:
        return {}
    # Neon's free database sleeps when nobody uses it, and only the hours awake count. So no connection is kept for nothing,
    # and the search for new notifications runs twice an hour. The end date belongs to Render's own free database.
    return {
        "DATABASE_ENDS_ON": "",
        "SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE": "0",
        "SPRING_DATASOURCE_HIKARI_IDLE_TIMEOUT": "60000",
        "SPRING_DATASOURCE_HIKARI_KEEPALIVE_TIME": "0",
        "APP_PUSH_CRON": "0 5/30 8-21 * * *",
    }


def main() -> None:
    env = dict(os.environ)
    if len(env.get("APP_PASSWORD", "")) < 10:
        sys.exit("APP_PASSWORD must have 10 characters or more.")
    env.update(database(env.pop("DATABASE_URL", "")))
    env.update(around(env))
    env["APP_URL"] = (env.get("APP_URL") or env.get("RENDER_EXTERNAL_URL") or "http://localhost:10000").rstrip("/")
    env.update(ML_URL="http://127.0.0.1:8000", SERVER_ADDRESS="127.0.0.1", SERVER_FORWARD_HEADERS_STRATEGY="native", APP_SLEEPS="true", APP_USER_FOLLOW="true")
    plain = {k: os.environ[k] for k in ("PATH", "PORT", "XDG_DATA_HOME", "XDG_CONFIG_HOME", "LANG") if k in os.environ}
    backend = {**env, "PORT": "8081"}

    main_parts = [
        subprocess.Popen(["caddy", "run", "--config", "/app/Caddyfile", "--adapter", "caddyfile"], env=plain),
        subprocess.Popen(["/opt/java/bin/java", "@/app/java.options", "-XX:AOTCache=start.aot", "-jar", "money-api.jar"], cwd="/app/api", env=backend),
    ]
    helper: subprocess.Popen | None = None

    def stop(*_: object) -> None:
        for p in [*main_parts, *([helper] if helper else [])]:
            if p.poll() is None:
                p.terminate()

    signal.signal(signal.SIGTERM, stop)
    signal.signal(signal.SIGINT, stop)
    while all(p.poll() is None for p in main_parts):
        # The helper waits, so that the backend gets the whole small processor first.
        if helper is None and healthy():
            helper = subprocess.Popen(
                [sys.executable, "-m", "uvicorn", "ml.service:app", "--host", "127.0.0.1", "--port", "8000", "--no-access-log", "--log-level", "warning"],
                cwd="/app", env=plain)
        time.sleep(1)
    stop()
    sys.exit(max(abs(p.wait()) for p in main_parts))


def healthy() -> bool:
    try:
        with urllib.request.urlopen("http://127.0.0.1:8081/api/health", timeout=4) as r:
            return r.status == 200
    except OSError:
        return False


if __name__ == "__main__":
    main()
