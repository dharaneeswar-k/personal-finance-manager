"""Makes money-oracle.zip, which Oracle's form reads from GitHub. Run it after every change in stack/. A test checks that it was not forgotten."""

import zipfile
from pathlib import Path

HERE = Path(__file__).parent
FILES = ("main.tf", "variables.tf", "schema.yaml", "first-start.sh.tftpl")


def pack(target: Path = HERE / "money-oracle.zip") -> Path:
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as z:
        for name in FILES:
            entry = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))  # the same files always make the same zip
            entry.compress_type = zipfile.ZIP_DEFLATED
            entry.external_attr = 0o644 << 16
            z.writestr(entry, (HERE / "stack" / name).read_bytes())
    return target


if __name__ == "__main__":
    print(pack())
