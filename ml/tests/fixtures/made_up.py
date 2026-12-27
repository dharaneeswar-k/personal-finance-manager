"""Made-up payments, for testing the code only."""

import csv
import random
from datetime import datetime, timedelta
from pathlib import Path

SHOPS = {
    "Food": ["SWIGGYBLR", "ZZ TIFFIN CENTRE", "QX BAKERY", "MADEUP MESS"], "Travel": ["ZZ CABS", "QX FUEL STATION", "MADEUP METRO"],
    "Shopping": ["ZZ TEXTILES", "QX SHOE MART"], "Bills": ["ZZ RECHARGE", "QX BROADBAND"], "Health": ["ZZ PHARMACY", "QX CLINIC"],
}


def export(path: Path, rows: int = 400) -> Path:
    rnd = random.Random(7)
    start = datetime(2027, 1, 1, 9)
    with path.open("w", encoding="utf-8-sig", newline="") as f:
        out = csv.writer(f)
        out.writerow(["Date", "Time", "Type", "Amount", "Account", "To account", "Category", "Shop", "Note", "Reference", "Person", "Status", "Id", "Refund of"])
        for i in range(rows):
            category = rnd.choice(list(SHOPS))
            at = start + timedelta(hours=i * 9)
            shop = f"{rnd.choice(SHOPS[category])} {rnd.randint(100000, 999999)}"
            out.writerow([at.date(), at.strftime("%H:%M"), "Expense", f"{rnd.randint(10, 900)}.50", "ICICI", "", category, shop, "", "", "", "", i, ""])
        out.writerow(["2027-02-01", "10:00", "Lent", "500.00", "Cash", "", "", "Somebody", "", "", "Somebody", "", rows, ""])
        out.writerow(["2027-02-01", "10:00", "Expense", "500.00", "Cash", "", "Food", "Unsure shop", "", "", "", "To check", rows + 1, ""])
    return path
