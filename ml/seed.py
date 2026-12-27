"""The hand-written starting list. The same rules as in the backend: longest first, a short word must be a whole word."""

import csv
from pathlib import Path

from ml.text import clean

SEED_FILE = Path(__file__).with_name("seed_rules.csv")


def load(path: Path = SEED_FILE) -> list[tuple[str, str]]:
    with path.open(encoding="utf-8", newline="") as f:
        rules = [(clean(row["pattern"]), row["category"]) for row in csv.DictReader(f)]
    return sorted(rules, key=lambda r: -len(r[0]))


def match(text: str, rules: list[tuple[str, str]]) -> str | None:
    shop = clean(text)
    for pattern, category in rules:
        if (pattern in shop) if len(pattern) >= 6 else (f" {pattern} " in f" {shop} "):
            return category
    return None
