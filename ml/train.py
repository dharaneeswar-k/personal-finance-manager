"""Trains the category model from the app's own CSV export, on his own computer.

    python -m ml.train money-2027-06-01.csv

Prints the scores against the seed rules. The model is switched on only when it is better than the rules on the newest payments.
"""

import argparse
import csv
import os
import sys
from collections import Counter
from datetime import datetime
from pathlib import Path

import numpy as np

from ml import seed, store
from ml.category import Payment, features, guess, new_model
from ml.text import clean

MODELS = Path(os.environ.get("MODEL_DIR", Path(__file__).with_name("models")))
NEED_ROWS, NEED_CATEGORIES, NEED_EACH = 300, 5, 15
LEAST_SURE, WANTED_RIGHT = 0.75, 0.95


def read_export(path: Path) -> list[tuple[Payment, str]]:
    """Checked expenses with a shop, oldest first. Payments to people are left out, so no friend's name is learned."""
    out = []
    with path.open(encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            usable = row["Type"] == "Expense" and not row["Status"] and not row["Person"] and row["Shop"] and row["Category"] and "=" not in row["Category"]
            if not usable or not clean(row["Shop"]):
                continue
            rupees, _, paise = row["Amount"].partition(".")
            at = datetime.fromisoformat(f"{row['Date']}T{row['Time'] or '12:00'}")
            out.append((Payment(row["Shop"].removeprefix("'"), int(rupees) * 100 + int(paise.ljust(2, "0")[:2] or 0), at, row["Account"]), row["Category"]))
    return sorted(out, key=lambda r: r[0].at)


def missing(rows: list[tuple[Payment, str]]) -> str | None:
    full = sum(1 for n in Counter(c for _, c in rows).values() if n >= NEED_EACH)
    if len(rows) >= NEED_ROWS and full >= NEED_CATEGORIES:
        return None
    return f"{len(rows)} of {NEED_ROWS} checked payments, and {full} of {NEED_CATEGORIES} categories with at least {NEED_EACH}"


def _model(rows: list[tuple[Payment, str]]):
    return new_model().fit(np.array(features([p for p, _ in rows]), dtype=object), [c for _, c in rows])


def _share(right: int, all_: int) -> float:
    return round(right / all_, 4) if all_ else 0.0


def least_sure(guesses: list[tuple[str, float]], truth: list[str]) -> float | None:
    """The lowest limit from 0.75 up where at least 95% of the automatic guesses are right. None when there is no such limit."""
    for limit in (x / 100 for x in range(int(LEAST_SURE * 100), 100)):
        taken = [(g == t) for (g, p), t in zip(guesses, truth, strict=True) if p >= limit]
        if taken and sum(taken) / len(taken) >= WANTED_RIGHT:
            return limit
    return None


def score(rows: list[tuple[Payment, str]]) -> dict:
    """Three parts by time: learn, choose the limit, and test on the newest 20%, which nothing else has seen."""
    a, b = int(len(rows) * 0.65), int(len(rows) * 0.8)
    limit = least_sure(guess(_model(rows[:a]), [p for p, _ in rows[a:b]]), [c for _, c in rows[a:b]])
    test = rows[b:]
    guesses = guess(_model(rows[:b]), [p for p, _ in test])
    rules = seed.load()
    seen = {clean(p.text) for p, _ in rows[:b]}
    by_rules = [seed.match(p.text, rules) for p, _ in test]
    auto = [g if limit is not None and sure >= limit else None for g, sure in guesses]
    together = [r or m for r, m in zip(by_rules, auto, strict=True)]
    new = [i for i, (p, _) in enumerate(test) if clean(p.text) not in seen]
    truth = [c for _, c in test]
    right = lambda answers, where: sum(answers[i] == truth[i] for i in where)
    every = range(len(test))
    taken = [i for i in every if auto[i]]
    return {
        "test_rows": len(test), "limit": limit,
        "rules_right": _share(right(by_rules, every), len(test)),
        "model_right": _share(right(auto, every), len(test)),
        "both_right": _share(right(together, every), len(test)),
        "model_answers": _share(len(taken), len(test)), "answers_right": _share(right(auto, taken), len(taken)),
        "new_shops": len(new), "new_shops_right": _share(right([g for g, _ in guesses], new), len(new)),
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="python -m ml.train")
    parser.add_argument("export", nargs="?", type=Path, help="the CSV file from Settings, Export to CSV")
    parser.add_argument("--use", metavar="VERSION", help="go back to an older model")
    args = parser.parse_args(argv)
    if args.use:
        store.use(MODELS, args.use)
        print(f"Using {args.use}. Restart the ml service.")
        return 0
    if args.export is None:
        parser.error("give the CSV file")
    rows = read_export(args.export)
    if short := missing(rows):
        print(f"Not enough yet: {short}. Nothing was trained.")
        return 1
    s = score(rows)
    on = s["limit"] is not None and s["model_right"] > s["rules_right"] and s["answers_right"] >= WANTED_RIGHT
    version = store.save(MODELS, _model(rows), {"on": on, "trained": datetime.now().date().isoformat(), "rows": len(rows), "limit": s["limit"], "scores": s})
    print(f"Tested on the newest {s['test_rows']} payments:")
    print(f"  Rules alone right:   {s['rules_right']:.0%}")
    print(f"  Model alone right:   {s['model_right']:.0%}  (it answered {s['model_answers']:.0%}, and {s['answers_right']:.0%} of those were right)")
    print(f"  Both together right: {s['both_right']:.0%}")
    print(f"  Shops never seen before: {s['new_shops_right']:.0%} right of {s['new_shops']}")
    print(f"Model {version} is {'ON. Restart the ml service.' if on else 'OFF: it is not better than the rules yet.'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
