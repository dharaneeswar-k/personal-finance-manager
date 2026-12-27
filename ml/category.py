"""Model 1: which category a payment belongs to. Small on purpose, see docs/07-python-models.md."""

from dataclasses import dataclass
from datetime import datetime

from sklearn.compose import ColumnTransformer
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder

from ml.text import amount_band, clean


@dataclass(frozen=True)
class Payment:
    text: str
    amount_paise: int
    at: datetime
    account: str = ""


def _part_of_day(hour: int) -> str:
    return "morning" if 5 <= hour < 12 else "afternoon" if hour < 17 and hour >= 12 else "evening" if hour >= 17 else "night"


def features(payments: list[Payment]) -> list[list[str]]:
    return [
        [clean(p.text), amount_band(p.amount_paise), _part_of_day(p.at.hour), "weekend" if p.at.weekday() >= 5 else "weekday", p.account.lower()]
        for p in payments
    ]


def new_model() -> Pipeline:
    return Pipeline([
        ("columns", ColumnTransformer([
            # No warning-prone words: an empty shop simply gives no pieces.
            ("shop", TfidfVectorizer(analyzer="char_wb", ngram_range=(3, 5), sublinear_tf=True), 0),
            ("rest", OneHotEncoder(handle_unknown="ignore"), [1, 2, 3, 4]),
        ], transformer_weights={"shop": 1.0, "rest": 0.3})),
        ("guess", LogisticRegression(alpha=0.05, max_iter=2000, class_weight="balanced")),
    ])


def guess(model: Pipeline, payments: list[Payment]) -> list[tuple[str, float]]:
    import numpy as np

    chances = model.predict_proba(np.array(features(payments), dtype=object))
    best = chances.argmax(axis=1)
    return [(str(model.classes_[b]), float(row[b])) for row, b in zip(chances, best, strict=True)]
