"""Models 2 and 3: the month-end forecast and unusual spending. Whole paise in, whole paise out."""

from datetime import date, timedelta
from statistics import median, quantiles

WEEKS_NEEDED, WEEKS_USED = 6, 8
PAST_NEEDED, ALWAYS_FINE, FAR = 20, 50_000, 3.5


def forecast(today: date, month_end: date, spent: int, bills_due: int, daily: dict[date, int]) -> dict:
    """daily: every finished day with its everyday spending, zero days too. The bills are counted on their own."""
    past = {d: a for d, a in daily.items() if today - timedelta(weeks=WEEKS_USED) <= d < today}
    weeks = (today - min(daily)).days // 7 if daily else 0
    if weeks < WEEKS_NEEDED:
        return {"ready": False, "weeksNeeded": WEEKS_NEEDED - weeks}
    low = usual = high = 0
    day = today + timedelta(days=1)
    while day <= month_end:
        same = [a for d, a in past.items() if d.weekday() == day.weekday()] or list(past.values())
        q1, _, q3 = quantiles(same, n=4, method="inclusive") if len(same) > 1 else (same[0],) * 3
        low, usual, high = low + round(q1), usual + round(median(same)), high + round(q3)
        day += timedelta(days=1)
    fixed = spent + bills_due
    return {"ready": True, "lowPaise": fixed + low, "usualPaise": fixed + usual, "highPaise": fixed + high}


def is_unusual(amount: int, past: list[int]) -> bool:
    """Far above the usual level of its category. The middle value is not moved by one big payment, an average is."""
    if len(past) < PAST_NEEDED or amount <= ALWAYS_FINE:
        return False
    middle = median(past)
    spread = 1.4826 * median(abs(a - middle) for a in past)
    # When every payment is the same, any small change would look far away.
    return amount > middle + FAR * max(spread, middle * 0.15)
