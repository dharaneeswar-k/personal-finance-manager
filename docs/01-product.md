# 1. Product

## What it is

A personal money app for one person, used mostly on an iPhone. It is a website that installs from Safari (Share, then Add to Home Screen). There is no App Store app and no public sign-up.

It supports his 2027 money plan and answers four questions:

1. Where did my money go?
2. What can I still spend?
3. What do I owe?
4. Am I on track?

## The main idea

He sets a daily limit. The Home screen shows what is left today. Whatever he does not spend drops into the **Undiyal** at midnight, like a clay savings pot. Rules: `04-money-rules.md`.

## Features

**Home**
- Left to spend today, spent today, daily limit
- This month: money in, spent, saved
- Undiyal total and what went in yesterday
- Payments to check
- Budgets per category, showing what is left: Food, Travel, Shopping, Bills, Fun, Health, Gym, Family, and an "Add budget" tile for more
- Accounts with balances, and the total
- Recent transactions
- Eye button that blurs all amounts

**Transactions (History)**
- One list by date; filter by account, category, date, money in or out
- Search by shop, amount or note
- Edit, split, delete, mark as transfer

**Add**
- Expense, income or transfer, in about 5 seconds
- Amount, category, account, note
- One-tap favourites, such as "Tea ₹15"

**Plan**
- Budget per category, alerts at 80% and 100%
- Bills: rent, EMI, recharge, subscriptions, credit card due dates, with reminders
- Goals: target, date, how much to save each month
- Lent and borrowed: who owes whom
- Investments: FD with maturity sum and reminder, stocks, mutual funds with SIP, gold. See `12-investments.md`
- Emergency fund, as a goal
- Yearly planner for big costs such as festivals, insurance and trips

**Reports**
- Weekly, monthly, yearly; month against month
- Spending by category, top shops
- Income by source, income against spending
- Savings rate, net worth (what he owns minus what he owes)

**Income**
- Sources: Salary, Freelance, Cashback, Interest, Gift, Other. He can add, rename and delete them.
- Salary can repeat every month
- "Credited" SMS become income; he picks the source the first time

**Settings**
- Accounts and opening balances, categories with icon and colour, category rules
- Daily limit, month start day
- Statement import, CSV and Excel export, backup
- Login, passkey (Face ID), notifications

**Automatic**
- Capture from bank SMS, category guess, duplicate check, transfer matching, bill reminders

**Smart, with Python, later**
- Better category guesses, month-end forecast, unusual spend alerts, "Can I afford this?"

## Decided

| Topic | Decision |
|---|---|
| Users | One: him |
| Stack | Spring Boot, React, Python, Postgres |
| Look | Light, violet and blue, frosted glass. See `ui-reference/` |
| Budgets | Limit per category, including Gym and Family |
| Investments | FD, stocks, mutual funds, gold, on their own screen |
| Unspent daily money | Goes to the Undiyal |
| Banks | slice, Union Bank of India, ICICI Bank, plus cash |

## Not confirmed yet: use the default, keep it easy to change

| Topic | Default | Note |
|---|---|---|
| Pot name | Undiyal | Keep the name in one place in the code. Other ideas: Micham, Semippu, Spare Pot |
| Overspending a day | Taken from the Undiyal | He has not answered yet. Make it a setting |
| Month start day | 1st | Setting, so he can move it to his salary day |
| Gym and Family in the daily limit | No, like Bills | They are usually planned monthly costs. Each category has a switch |
| Tapping the pot | Opens a day by day list | See `08-screens.md` |

## Not in the app

- Anything specific to WebNest or any business: he removed it. Freelance is just one income source.
- Linking to bank accounts directly, or asking for bank passwords
- Reading GPay or PhonePe notifications: iPhone does not allow it
- Investment advice
- Other users, sharing, ads, tracking
