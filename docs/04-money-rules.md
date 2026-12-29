# 4. Money rules

These decide how every number is counted. Write them as pure Java functions with tests first.

## Daily limit

- He sets one daily limit, such as ₹600. Keep a history of changes with a start date, so old days keep their old limit.
- `spent today` = expenses dated today in categories that count in the daily limit.
- `left today` = limit minus spent today, never shown below ₹0. If he went over, show "₹150 over today" in its place.
- Tomorrow starts fresh with the full limit. Unspent money does not raise tomorrow's limit.
- Rent, EMI, bills, investments and money lent do **not** count in the daily limit. Each category has a switch, `counts in daily limit`. Bills, Gym and Family start with it off.

## Undiyal

At the end of each day in India time, the unspent part of the daily limit goes into the pot.

```
total(day) = max(0, total(day before) + limit(day) - spent(day) - moved out(day))
```

- Today is not in the total until midnight.
- Overspending is taken from the pot. The pot never goes below ₹0. Any extra is shown as "over", and is not carried to the next day.
- Setting "Overspending takes from the Undiyal", on by default. When off, an overspent day adds ₹0 and takes nothing.
- It starts on the day he turns it on, at ₹0. Earlier days do not count.
- **Work it out from the transactions each time**, from the start day or a saved checkpoint. Do not only add to a stored number, because late SMS, edits and deletes change old days. A nightly job may save the result as a cache. Any change to an old day recalculates from that day on.
- "Moved out" is recorded when he tells the app he really moved the money to savings.
- The pot is only a count. The money is still in his bank. Say this once, on the pot's screen, and remind him at month end to move it.

### Test cases

Limit ₹400, his own example, days 1 and 2:

| Day | Limit | Spent | Change | Total |
|---|---|---|---|---|
| 1 | 400 | 100 | +300 | 300 |
| 2 | 400 | 200 | +200 | 500 |
| 3 | 400 | 550 | -150 | 350 |
| 4 | 400 | 900 | -350 (short by 150) | 0 |
| 5 | 400 | 400 | 0 | 0 |
| 6 | 400 | 0 | +400 | 400 |

Also test:
- A ₹50 expense added late to day 1 makes day 1 = 250, day 2 = 450, day 3 = 300, day 4 = 0
- Limit changes to ₹600 from day 5: day 5 = +200, day 6 = +600, total 800
- Overspending switch off: day 3 stays 500, day 4 stays 500, day 5 = 500, day 6 = 900
- An expense at 23:59 and one at 00:01 India time land on different days
- A transfer, a bill and an investment do not change the pot

## What counts as spending and income

| Event | Spending | Income |
|---|---|---|
| Expense | Yes | No |
| Moving money between his own accounts | No | No |
| ATM withdrawal | No. It is a transfer from bank to Cash | No |
| Refund | Reduces spending in the original category | No |
| Cashback | No | Yes, source Cashback |
| Friend pays him back | No | No. It closes a "lent" entry |
| He lends money | No | No. It opens a "lent" entry |
| Paying a credit card bill | No. The card purchases were already counted | No |
| SIP, FD, gold, stocks | No. It is a transfer to investments | No |
| FD interest paid | No | Yes, source Interest |
| Selling stocks, funds or gold | No | No. Profit shows in Investments |
| Failed or reversed payment | No | No |

- **Saved this month** = income minus spending.
- A refund linked to its purchase corrects the purchase's day and month. A refund he has not linked counts on the day it arrives.

## Transfers

A debit in one of his accounts and a credit in another are a transfer when the amount is equal and the times are within 2 hours. A shared reference number makes it certain: match it automatically. Without one, suggest it in "Payments to check" and let him confirm. ₹500 to a friend and ₹500 from someone else can look the same.

## Duplicates

The same payment can arrive by SMS, by statement and by hand.

1. Same account and same reference number: the same payment. Keep one.
2. Same account, amount and direction, and dates within 1 day, from different sources: suggest a match, do not delete.
3. Two equal payments from the same source with different reference numbers are two real payments. Two teas at ₹15 are normal.

Keep where each entry came from, and never lose a note or category he typed.

## Balances

- Balance = opening balance plus all movements. When an SMS shows the bank's own balance, compare. If they differ, show it in Settings and offer to correct it. Do not change it silently.
- A credit card balance is money owed. Take it away from net worth.

## Net worth over time

- An earlier day is counted back from today: take away what he earned and spent after that day, and what his investments grew after it. Nothing is saved, so a corrected balance or an old entry corrects the whole line. A balance he typed counts as always there.
- Growth of a stock, fund or gold on a day uses the last price known on that day. Before the first known price, that first price. Something he sold counts on the day he sold it.
- Moving money, paying a card, lending and buying an investment do not move the line.

## One year ahead

`in one year` = net worth today + regular income − bills − big costs he planned − other spending + interest of his FDs, all up to the same date next year. The page shows every part.

- Regular income counts after today. Late income counts after he confirms it. Late bills count.
- **Other spending** is his real spending in the last whole weeks, at least 4 and at most 12, for each day of the year. It needs 10 days with spending. Before that it is his daily limit for each day. A payment for a bill is left out: it is in the bills. The same name, or the same amount and category, means it is that bill.
- A one-time buy, such as a phone, is not repeated for the year: ₹2,000 or more, and more than 28 days of all smaller spending. The page names it.
- Stocks, funds and gold stay at today's price. An FD earns until it matures, then the money stays as it is.
- SIPs, card payments and goals move money and change nothing. The page says what the goals of this year cost.
- It is a calculation, not a promise and not advice.

## Credit cards

- A purchase is spending on its own day. Paying the bill is a transfer from the bank to the card, all of it or a part.
- **This bill** = what he owed at the end of the last statement day, minus all money that came to the card since then. Money pays the bill first. It is never more than what he owes.
- **Next bill** = everything else he owes.
- The due date is the first due day after the statement day. A short month uses its last day. Shopping on the statement day still goes on that bill.
- He can type what is open on the last bill. That is kept for that bill only. The next one is worked out from the entries.
- A card backed by an FD points to that FD. If the FD is renewed, the card points to the new one. If it is closed, the card page says so.

## Loans and EMIs

An EMI does not count in the daily limit. Code: `rules/LoanPlan`, `rules/PayOff`, `rules/NoCostEmi`, `plan/EmiCheckService`.

- `EMI = P x r x (1 + r)^n / ((1 + r)^n - 1)`, `r` = yearly rate / 12, rounded to whole rupees. ₹60,000 for 12 months at 14% is ₹5,387
- Each month: interest = what is left x r, in paise. The rest of the EMI pays back the loan. The last EMI is only what is left. His bank can differ by a few rupees, so he can type the amount his bank shows, and the plan goes on from there
- He types the EMI or the rate. The app works out the other. Banks round the EMI, so the shortest rate that gives exactly this EMI is used
- **Flat rate:** interest on the full amount for the whole time. The page shows the real rate. 10% flat for 3 years is really almost 18%
- **Paid early:** all of it goes to the loan itself on that day. The interest of that month is counted day by day, before and after it, and stays in the next EMI. He chooses to finish earlier or to pay a smaller EMI. The saving is the interest of the old plan minus the interest of the new one, minus the charge
- **Closing:** what is left + interest since the last EMI + the bank's charge + 18% GST on that charge. The charge is only used when he typed it. The bank's own amount counts
- **Which first:** the EMIs stay as they are, the extra money goes to one loan, and the EMI of a finished loan helps the next one. Highest rate first costs the least. Smallest first ends one loan sooner. The page shows both, he chooses
- **"No-cost" EMI:** the shop gives the interest back as a discount. What still costs: 18% GST on that interest, the fee, 18% GST on the fee, and the discount he loses by not paying at once
- **Does it fit?** money in each month − bills − EMIs − SIPs − goals and big costs − other spending − the new EMI. *Too much*: below zero. *Tight*: less than 10% of his income is left, or all EMIs are above 40% of it. *Fits*: everything else. 40% is our own careful line: there is no legal limit, and many banks stop at 40 to 50%
- **Net worth:** what is left of the loan is money owed. The loan coming in and the part that pays back do not change it, only the interest does. A year ahead counts only that interest
- Marking an EMI as paid makes one entry in the bank he chose. When the bank message made the entry already, that entry is used, so it never counts twice

## Pay day

One salary is split on the day it comes, and lasts until the day before the next one. Code: `rules/SalarySplit`, `payday/`.

- `for daily spending = salary − already gone − must pay − monthly SIPs − his parts`. `a day = for daily spending / days`, in whole rupees, down. The last day gets the rupees that are over
- **Must pay:** bills, EMIs and card bills that are due before the next salary. A weekly bill counts once for each week. The whole card bill counts
- **His parts:** every goal and big cost gets what it needs a month by itself. He can type an amount or a percent of the salary in its place, and add his own parts, to save or to invest. A part never takes more than its goal still needs
- **Already gone:** what left his accounts between the salary and the moment he starts, if he starts later
- **Too much:** when the parts are more than the salary, he cannot start. "Make it fit" makes his own parts smaller, all by the same share, until a day has what he usually spends
- **What he does not spend in a day** goes into the Undiyal, as always, or it stays for the next days: his choice, for each month. When it stays, `a day = money left / days left` is counted again each morning, also after a day with too much spending
- The daily limit is set by this for the days of the month. After it, his old limit comes back. "Stop this plan" does the same at once
- **Too much spent:** the page says how much a day is still safe, and one tap makes it the limit. It never changes by itself in Undiyal mode
- A bill that he adds later is shown as "New to pay", and one tap plans the days left again
- Ticking a goal adds the money to that goal, and taking the tick away takes it back. The app cannot move money, it says so
- Without a salary he can start with the money he has now: banks and cash, without the Undiyal and the goal money

## Budgets

- Limit per category per month. Left = limit minus spent. Warn at 80% and 100%.
- A split transaction counts each part in its own category.
- The month starts on the day in Settings. If that day does not exist, such as the 31st, use the last day of the month.

## What a SIP can become

- A SIP is paid at the start of each month: `worth = (worth + amount) x (1 + yearly return / 12)`. ₹5,000 for 10 years at 12% is ₹11,61,695
- One payment: `amount x (1 + yearly return) ^ years`. ₹1,00,000 for 10 years at 12% is ₹3,10,585
- "Raise it each year" changes the amount after every 12 months, in whole rupees
- A goal: the smallest whole amount a month that reaches it, with the same sum
- In today's money: `amount / (1 + price rise) ^ years`
- The return is what he types. The page says it is a guess, that he can lose money, and that tax and charges are not counted. It never names a fund. Code and tests: `web/src/lib/sip.ts`

## Money coach

All its rules are in `docs/16-money-coach.md`. It uses the same words as here: daily spending is what counts in the daily limit, so bills, EMIs, investments and money lent are never in "what you spend".

## Can I afford this?

`free money` = total in bank and cash, minus bills, EMIs, card bills and SIPs due before the next salary, minus goal savings planned this month (while a pay month runs: only its parts that are not ticked yet), minus the Undiyal, minus the daily limit for the days left. Show the parts, not only yes or no. It is a calculation, not advice.
