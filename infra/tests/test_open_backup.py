"""The sample was made by the real app with made-up entries, so this shows that a backup opens without the app."""

import csv
import io
import pathlib
import sys

import pytest

from infra import open_backup

SAMPLE = pathlib.Path(__file__).with_name("sample.moneybackup")
PASSWORD = "sample-password-1"


def test_every_row_comes_out_with_whole_paise():
    found = open_backup.tables(open_backup.unlock(SAMPLE.read_bytes(), PASSWORD))
    amounts = sorted((row["note"], row["amount"]) for row in found["txn"])
    assert amounts == [("Lunch, with\nfriends", 15050), ("தேநீர்", 1500)]
    assert {"account", "category", "bill"} <= found.keys()


def test_a_wrong_password_or_a_changed_file_says_so():
    file = SAMPLE.read_bytes()
    with pytest.raises(ValueError, match="does not open it"):
        open_backup.unlock(file, "another-password")
    with pytest.raises(ValueError, match="does not open it"):
        open_backup.unlock(file[:-1] + bytes([file[-1] ^ 1]), PASSWORD)
    with pytest.raises(ValueError, match="not a backup"):
        open_backup.unlock(b"PK\x03\x04 something else, long enough to be a file", PASSWORD)


def test_it_writes_one_table_in_each_file(tmp_path, monkeypatch, capsys):
    monkeypatch.setattr(sys, "argv", ["open_backup.py", str(SAMPLE), str(tmp_path / "out")])
    monkeypatch.setattr(open_backup.getpass, "getpass", lambda _: PASSWORD)
    open_backup.main()
    rows = list(csv.DictReader(io.StringIO((tmp_path / "out" / "txn.csv").read_text(encoding="utf-8-sig"), newline="")))
    assert sorted(r["note"] for r in rows) == ["Lunch, with\nfriends", "தேநீர்"]
    assert "not locked any more" in capsys.readouterr().out
