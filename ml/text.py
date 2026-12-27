"""Cleans a shop's text before anything looks at it."""

import re

_UPI_BANK = re.compile(r"@\S+")
_LONG_NUMBER = re.compile(r"\d{4,}")
_NOT_WORD = re.compile(r"[^\w]+", re.UNICODE)


def clean(text: str) -> str:
    """Lower case, no phone, card or reference numbers, single spaces."""
    text = _UPI_BANK.sub(" ", text.lower())
    text = _LONG_NUMBER.sub(" ", text)
    return " ".join(_NOT_WORD.sub(" ", text).replace("_", " ").split())


def amount_band(paise: int) -> str:
    for limit, name in ((5_000, "tiny"), (20_000, "small"), (100_000, "middle"), (500_000, "big")):
        if paise <= limit:
            return name
    return "huge"
