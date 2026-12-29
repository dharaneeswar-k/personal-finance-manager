"""The self-update of the Oracle server, with stand-ins for GitHub, DuckDNS, Docker and the firewall."""

import os
import shutil
import subprocess
import zipfile

import pytest

from infra.oracle.pack import FILES, HERE, pack


def git(where, *words):
    who = ["-c", "user.name=t", "-c", "user.email=t@example.com", "-c", "commit.gpgsign=false"]
    return subprocess.run(["git", *who, *words], cwd=where, check=True, capture_output=True, text=True).stdout.strip()


def script(path, text):
    path.write_text("#!/usr/bin/env bash\n" + text)
    path.chmod(0o755)


@pytest.fixture
def server(tmp_path):
    source = tmp_path / "source"
    (source / "infra/oracle").mkdir(parents=True)
    for name in ("tick.sh", "address.sh"):
        shutil.copy(HERE / name, source / "infra/oracle" / name)
    script(source / "infra/update.sh", 'echo "$BUILD $*" >> "$SEEN/updates"\n')
    git(tmp_path, "init", "-q", "-b", "main", str(source))
    git(source, "add", "-A")
    git(source, "commit", "-qm", "one")
    here = tmp_path / "money"
    git(tmp_path, "clone", "-q", str(source), str(here))
    tools = tmp_path / "bin"
    tools.mkdir()
    script(tools / "docker", "exit 0\n")
    script(tools / "iptables", 'echo "$*" >> "$SEEN/firewall"\n[ "$1" != -C ]\n')
    script(
        tools / "curl",
        'case "$*" in *api.github.com*) echo "{\\"workflow_runs\\": $RUNS}";;\n'
        '  *) echo "$*" >> "$SEEN/curl"; while [ "$1" != -K ]; do shift; done; cat "$2" >> "$SEEN/duck"; printf %s "$DUCK";; esac\n',
    )
    settings = tmp_path / "settings"
    settings.write_text("DUCKDNS_NAME='sample-money'\nDUCKDNS_TOKEN='sample-token'\n")

    def tick(runs="[]", duck="OK", what="tick.sh"):
        env = {**os.environ, "PATH": f"{tools}:{os.environ['PATH']}", "SEEN": str(tmp_path), "MONEY_SETTINGS": str(settings), "RUNS": runs, "DUCK": duck}
        return subprocess.run([here / "infra/oracle" / what], check=False, env=env, capture_output=True, text=True, timeout=30)

    def new_version():
        (source / "new").write_text("x")
        git(source, "add", "-A")
        git(source, "commit", "-qm", "two")
        return git(source, "rev-parse", "HEAD")

    return tick, new_version, here, tmp_path


def test_nothing_new_changes_nothing(server):
    tick, _, _, seen = server
    assert tick().returncode == 0
    assert not (seen / "updates").exists()


@pytest.mark.parametrize("runs", ["[]", '[{"conclusion": null}]', '[{"conclusion": "failure"}]'])
def test_a_version_without_green_tests_waits(server, runs):
    tick, new_version, here, seen = server
    new = new_version()
    done = tick(runs)
    assert done.returncode == 0 and "waits" in done.stdout
    assert not (seen / "updates").exists()
    assert git(here, "rev-parse", "HEAD") != new


def test_a_tested_version_comes_once(server):
    tick, new_version, here, seen = server
    new = new_version()
    for _ in range(2):
        assert tick('[{"conclusion": "success"}]').returncode == 0
    assert (seen / "updates").read_text() == "infra/oracle/build.sh --no-pull\n"
    assert git(here, "rev-parse", "HEAD") == new


def test_the_address_is_told_without_showing_the_token(server):
    tick, _, _, seen = server
    assert tick(what="address.sh").returncode == 0
    assert "domains=sample-money&token=sample-token" in (seen / "duck").read_text()
    assert "sample-token" not in (seen / "curl").read_text()
    assert "-I DOCKER-USER -d 169.254.169.254 -p tcp --dport 80 -j DROP" in (seen / "firewall").read_text()


def test_a_wrong_token_says_what_to_check(server):
    tick, _, _, _ = server
    done = tick(duck="KO", what="address.sh")
    assert done.returncode == 1 and "DuckDNS did not accept" in done.stderr


def test_the_zip_is_the_newest(tmp_path):
    assert (HERE / "money-oracle.zip").read_bytes() == pack(tmp_path / "new.zip").read_bytes(), "Run python infra/oracle/pack.py"
    with zipfile.ZipFile(HERE / "money-oracle.zip") as z:
        assert z.namelist() == list(FILES)
