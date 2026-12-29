# 12. Investments

Screens: `ui-reference/investments.html` and `ui-reference/add-fd.html`. Both are approved designs and must be copied exactly, like Home. Sample numbers: `reference-data/investments.json`.

The app does not connect to a bank's FD system or a stock broker. He enters what he owns; the app does the sums and fetches prices where it can.

## How investing is counted

- Buying is a transfer from the bank to investments. It is not spending, does not touch the daily limit or the Undiyal, and does not change net worth.
- Net worth uses today's value, not the amount put in.
- A bank SMS for an SIP, FD or broker debit is suggested as "Investment" and linked to the right holding when he confirms.
- Money from selling or a matured FD comes back as a transfer. FD interest is income, source Interest, on the day it is paid. Profit or loss on stocks, funds and gold shows only in Investments, not in monthly income.

## Fixed deposit

Input: bank, amount, yearly rate, months, start date, reminder on or off.

```
maturity = amount x (1 + rate/400) ^ (months / 3)
value on a day = amount x (1 + rate/400) ^ (4 x days passed / 365)
```

Never let the value go above the maturity amount. On and after the maturity date, show the maturity amount.

| Amount | Rate | Months | Result |
|---|---|---|---|
| ₹50,000 | 7% | 12 | ₹53,592.95, shown as ₹53,593 |
| ₹50,000 | 7% | after 183 days | ₹51,770.23, shown as ₹51,770 |
| ₹1,00,000 | 6.5% | 18 | ₹1,10,154.78, shown as ₹1,10,155 |
| ₹25,000 | 7.25% | 24 | ₹28,863.49, shown as ₹28,863 |

Use `BigDecimal` or carefully rounded doubles for the power, then store paise.

- Banks count interest in different ways. Let him type the bank's own maturity amount, and use it when he does.
- Some FDs pay interest out each month or quarter. Offer "Interest is paid to my account": then the value stays at the amount put in, and the interest is income when it arrives.
- The sum does not include tax deducted by the bank (TDS). Say so on the FD's own page.
- Start date on the 31st: the maturity month's last day, if it has no 31st.
- Remind him 7 days before, and on the day. After maturity ask: "Did the money come back, or was it renewed?" Never renew by itself.
- Closing early: he types the amount he received.

## Stocks

- Holding: name, exchange symbol, quantity, buy price, date, charges. Many buys of one stock are allowed.
- Average price = total cost divided by quantity. Selling uses the oldest buys first and records the profit.
- Bonus shares and splits: a manual "Change quantity" action that keeps the total cost the same.

## Mutual funds and SIP

- Holding: scheme (searched by name, saved by AMFI scheme code), units, amount put in.
- Direct or Regular, and Growth or IDCW, are different schemes. Show the full scheme name so he picks the right one.
- SIP: amount, day of month, account. When the debit arrives, suggest units = amount / that day's NAV. He confirms or types the units from his statement, because charges and the date can change them slightly.
- One SIP for each fund. A SIP can start before the first unit is bought. A fund without units and without a SIP leaves the list.
- All SIPs are on one page. A bank with too little money for the SIPs of the next 7 days is shown in red there, and a message comes 1 or 2 days before.

## Gold

Grams, purity, amount paid, and the shop price of one gram today.

He types the price once. After that it follows the gold funds in AMFI's file, which value their gold at Indian exchange prices since April 2026:

- price now = the price he typed x (fund price now / fund price on the day he typed it), with the middle change of all gold funds. One fund with a split or a wrong price changes nothing
- Only funds that hold gold themselves: "gold" and "ETF" or "exchange traded" in the name, without silver, funds of funds and payouts. Fewer than 3 funds: no change is shown
- A day counts when at least half of the funds have a new price. The file is sometimes fetched before all of them do
- AMFI's file only has the last price, so the app keeps its own days in `gold_fund`. The line and "in a month" grow from 28 December 2026
- A price from before the funds were followed, such as what he paid in 2023, never moves. The app asks for today's price once
- A typed price wins until the next market day. After 3 months the page asks to type it again, because fund charges make it drift
- 2% or more in one market day is a notification. It says what happened, never what to do
- Making charges and GST are not in it, and the page says so

## Prices

| For | Source | Notes |
|---|---|---|
| Mutual funds | AMFI's daily file, `https://portal.amfiindia.com/spages/NAVAll.txt` (also at `www.amfiindia.com/spages/NAVAll.txt`) | Free. Text split by `;`: scheme code, two ISIN columns, scheme name, NAV, date. Company names and headings sit between the rows, so skip lines that do not fit. Old schemes stay in it with old dates. In 2026 it got two more columns, Plan and Option, between the name and the NAV. Both layouts are read, the first line says which |
| Stocks | End-of-day file from NSE or BSE | Free tools exist, but they are unofficial, addresses change, and NSE also sells this data. Read the current terms before using one. If it is not clearly allowed or keeps failing, leave it off and let him type prices |
| Gold | Typed by him once, then the change of gold funds in the same AMFI file | Gold price APIs exist, but free limits and Indian prices could not be confirmed. IBJA has no free official one |

Checked on 27 December 2026. Check again when you build it.

- One price job a day, late evening India time, plus a "Refresh" button. Never fetch on each screen load.
- Put each source behind one interface, with a switch, so it can be replaced.
- Save price, date and source. Show the real date: "Prices from Thursday, 24 December". Markets close on weekends and holidays, so an older date is normal.
- If fetching fails, keep the last price and its date. Never show ₹0 and never guess. After 5 trading days without a new price, say so and offer to type it.
- A typed price stays until a newer fetched price arrives.
- Reject strange jumps, more than 40% in a day, and ask him. It may be a split.
- Send only what is needed: download the full file, and do not send his holdings to anyone.

- Old month-end prices of his funds come from AMFI's history file, for "What it did before". The whole file is downloaded and only his funds are kept.

## Investments screen

- Worth today = total of today's values. Profit = worth today minus put in. If it is a loss, say "Loss" and show a minus sign.
- The shares in the bar must add up to 100%. Round down, then give the spare points to the largest remainders.
- Coming up: next SIPs and maturities, soonest first.
- The + opens a choice: FD, Monthly SIP, Mutual fund, Stock, Gold. Only the FD form is designed. Build the other forms from the same pieces.
- Hidden amounts apply here too.
- No advice: never say buy, sell or hold.

## Tests

- Every FD row above; a leap year; the day before, on and after maturity; the bank's own amount used
- Several buys, part sold; a split; a loss
- NAV file with headings, blank lines, `-` for an ISIN, `N.A.` for a price, and an old scheme
- Price source down, empty, or a broken page: last price and date stay
- Buying an FD leaves daily limit, Undiyal and net worth unchanged
