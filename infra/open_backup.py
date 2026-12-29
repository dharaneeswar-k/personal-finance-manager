"""Opens a .moneybackup file without the app and writes each table as a CSV file.

Only for the day when the app itself is gone. Needs Python and one library:  pip install cryptography
    python infra/open_backup.py money-2027-01-10.moneybackup my-money
"""

import csv
import getpass
import gzip
import json
import pathlib
import struct
import sys

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.pbkdf2 import PBKDF2HMAC

HEAD = struct.Struct(">8sI16s12s")  # name of the format, rounds, salt, nonce


def unlock(file: bytes, password: str) -> bytes:
    if len(file) < HEAD.size or not file.startswith(b"MONEYBK1"):
        raise ValueError("This file is not a backup of the money app.")
    _, rounds, salt, nonce = HEAD.unpack_from(file)
    key = PBKDF2HMAC(hashes.SHA256(), 32, salt, rounds).derive(password.encode())
    try:
        return gzip.decompress(AESGCM(key).decrypt(nonce, file[HEAD.size :], file[: HEAD.size]))
    except InvalidTag:
        raise ValueError("This password does not open it. Use the one you had when you made this backup.") from None


def tables(text: bytes) -> dict[str, list[dict]]:
    """Amounts are whole paise, as in the database: 12345 is ₹123.45."""
    found: dict[str, list[dict]] = {}
    rows: list[dict] = []
    for line in text.decode().split("\n"):  # not splitlines(): a note may hold other kinds of line ends
        if line.startswith("T"):
            rows = found[json.loads(line[1:])["name"]] = []
        elif line.startswith("R"):
            rows.append(json.loads(line[1:], parse_float=str))
    return found


def main() -> None:
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    try:
        found = tables(unlock(pathlib.Path(sys.argv[1]).read_bytes(), getpass.getpass("Password: ")))
    except (OSError, ValueError) as e:
        sys.exit(str(e))
    folder = pathlib.Path(sys.argv[2])
    folder.mkdir(mode=0o700)
    for name, rows in found.items():
        if rows:
            with (folder / f"{name}.csv").open("w", newline="", encoding="utf-8-sig") as f:
                out = csv.DictWriter(f, rows[0])
                out.writeheader()
                out.writerows(rows)
    print(f"{sum(map(len, found.values()))} rows are in {folder}. They are not locked any more, so keep them safe.")


if __name__ == "__main__":
    main()
