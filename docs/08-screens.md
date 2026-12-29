# 8. Screens without a picture

Home, Investments and Add FD are designed: copy them from `ui-reference/`. Build the rest from the pieces in `02-ui-rules.md`, then show him a screenshot. He may ask for changes.

Bottom bar on every main screen: Home, Spends, Pay day, +, Plan, Worth, Coach. The current one has the soft violet pill. Settings opens from the button at the top of Home, and from the greeting.

## Home, newer than its picture

- One question at a time, and only when it helps: "Your salary came. Split it?", "When does your salary come?" when nothing came this month and no regular income is known, or "Did Salary come?" from its day on
- "Pay next": the first three bills or card bills of the next 30 days. A tap opens the place where "I paid it" is one more tap
- Both are gone when there is nothing to say

## Add (opens from +)

Slides up over the screen. The whole job should take about 5 seconds.

- Expense, Income, Transfer at the top. Expense is chosen
- The amount, 72 px, starting at ₹0, with his own number pad, so the phone keyboard does not jump up
- Categories as tiles with the picture icons, his most used first
- Account chips: the last used one is chosen
- Note and date are optional and folded away. The date is today
- Favourites row: "Tea ₹15" saves with one tap and offers Undo
- Button: "Save expense". Then "Expense saved", with Undo, and Home shows the new amount

## Undiyal (opens from the pot)

- Violet card: the pot, the total, "₹350 added yesterday"
- One line: "This is a count. The money is still in your bank."
- Day by day glass list, newest first: date, "Spent ₹250 of ₹600", and +₹350 in green, or -₹150 in ink with a minus sign
- Today sits on top as "₹400 so far, goes in at midnight"
- Button "I moved this to savings": he types the amount and account

## Spends

Three parts with a switch at the top: History, Budgets, Reports.

### History

- Search, then filter chips: account, category, dates, in or out
- Glass lists grouped by day, with each day's total
- Tap an entry to edit, split, delete or mark as transfer

## Payments to check

- One card at a time: shop text, amount, account, time
- "What was this for?" with category tiles, and a switch, "Always use this for this shop"
- Possible transfers and duplicates ask a yes or no question

### Budgets

- What is left in all budgets, the same tiles as Home, and "Can I afford this?"

## Pay day

- No salary known: add it, or start with the money he has now
- Before it: the salary, the bar with Must, Save, Invest and Spend, and the list that adds up to it. "My salary came" asks for the amount
- On the day: the same with the real amount, the switch for unused money, "Start this month", and Undo
- In the month: what he can spend each day, what is left, "Put aside first" with ticks, this salary with what is paid, "How I get this", and the last 5 days
- **My split:** each part as "What it needs", ₹ or % of salary. The daily amount changes while he types. "Make it fit", and an idea for an emergency fund when he has none
- **How my months went:** planned and real, for each salary

## Plan


- To pay in the next 30 days, what he has, and if he would be short on any day. His regular income counts from the day it comes, but not when it is late and he has not confirmed it
- "Pay next": bills and card bills in one list by date, late ones first in red. A weekly bill is there each time. A card bill that is not made yet says "So far"
- SIPs are in the same list, and a tap opens the fund
- Then three groups. What you pay: loans, cards, bills and salary, SIPs, lent and borrowed. What you save for: goals, big costs this year. Before you spend: "Can I afford this?", "Can I take this EMI?", budgets

## Net worth

- The violet card: what he owns minus what he owes, and the change this month. When investments moved too, the change is split into savings and investments
- "You own" and "You owe" side by side. A tap goes to that list
- "Till now": a line with one point a day, or one a week after two months. The number above it follows his finger, or the arrow keys
- "In one year": the same kind of line, dashed because it is not real yet. "How I get this" opens every part of the sum. Before that, the steps that are missing: his salary, his daily limit
- "You own" and "You owe", each account and part in its own row. A bank below zero asks "Is this right?"
- Goals show "Save ₹8,300 a month to reach it". Their money is in his banks, so it is not added

## Monthly SIPs (from Dues, Net worth and Investments)

- What he invests each month, how many SIPs, the next date, what he put in and the profit
- On the day: "Did your SIP go through?" with the units, right on this page
- Each SIP: amount, day, bank, worth. In red when the bank has too little for it in the next 7 days
- "Add a SIP": fund, amount, next date, bank. "It is already running" adds the units he has till now

## SIP calculator (from Monthly SIPs and Investments)

- Monthly, one time, or for a goal. Years, return, raise it each year, prices go up
- The result, what he put in and the growth. Then a line for each year, a table, "How I get this" and "What if"
- "Add this SIP" opens the form with that amount

## Credit cards (from Dues)

- Built from the same pieces, there is no picture of it. The card icon is drawn in the style of the others
- List: what he owes on all cards, and for each card the bill and its due date
- One card: owed, limit bar, this bill, next bill, "Pay bill", and the FD behind it
- The FD's own page shows "Used for your card", and warns before closing it
- Never asks for a card number, PIN or CVV

## Loans and EMIs (from Dues)

- List: all EMIs of a month, what is left, the month he is free of loans, and a bar for each loan
- One loan: left, next EMI with "I paid it" and "Other amount", the line till the end, interest paid and to come, and what he did, each with "Take back"
- Pay early, once or every month: the saving first, now and then side by side, then "I paid it"
- Close: the amount today with its sum, then what to get from the bank
- The bank changed something: a new rate, or the amount the bank app shows
- All EMIs by tax year, and as an Excel sheet
- "Can I take this EMI?", "Is no-cost EMI free?" and "Which loan to close first?"
- Never asks for a loan number or a password

## Money coach

- The violet card: what is left before the next salary, the range, and if there is enough for the first payment that is not safe. A tap opens the day by day line. Before there is enough to count: how many weeks it still needs
- "Do this first": three tips, the first one open with its sum and its button. "2 more" opens all
- The question box with example questions to tap. The answer comes under it, with its sum
- "About you" and "Try it with numbers": two lists that open the pages. All pages are in `docs/16-money-coach.md`
- The page of a fund has "What it did before": growth over 1, 3, 5 and 10 years, the worst, middle and best 12 months, and what his SIP could have become. It says that the past does not come back

## Add budget (opens from the dashed tile on Home)

- Name, picture icon, monthly limit, and the switch "Counts in my daily limit"
- With more than 8 budgets, the grid grows by rows of 3 and the dashed tile stays last

## Add stock, fund and gold

Same layout as Add FD: chips, input boxes, a violet card with the result, one wide button. Fields are in `12-investments.md`.

The page of his gold also has "Gold price": since the last market day, in a week, in a month, each for one gram and for all he has. Then the line of one gram, and the sum behind the price in words.

## Reports

- Week, Month, Year at the top
- Income against spending, spending by category (bars, sorted, with amounts written on them), top shops, savings rate
- Use category colours from the design. Do not use a pie with many slices. Every chart also has its numbers as text

## Settings

One short page. Each row says what is set now and opens its own page: daily limit (with month start and the Undiyal switch), accounts, categories, favourites, shops I know, bank SMS, import, notifications, password and logins, backup, reset my data. "Smaller text and cards" is a switch on the page itself, because he could not find it before. While setup steps are open, the first card leads to them.

**Set up your app** (`/setup`): eight steps with ticks. Balances, salary, rent and bills, daily limit, Face ID, reminders, bank SMS, backup. One page each, any order, any step can be skipped. The daily limit shows the sum of Pay day and fills in its answer. Home asks "Set up your app" while two or more of the first four are open.

**Backup:** the last one, the day the free database ends, make one now, every night into Google Drive, put one back, Excel and CSV. Putting one back always shows first what is in the file and what it replaces.

**Reset my data** (`/settings/reset`): says what goes and what stays, asks for the password, then the app is like on the first day. No undo.

**A screen that breaks** says so, with "Open it again" and "Go to Home". The server's log gets the kind of error, the page and the place in the code, never what was on the screen.

## Login

Page ground, the pot icon, one glass card with username, password and "Log in". Later, "Use Face ID".

## States each screen needs

First time (nothing yet), loading, normal, offline, error, amounts hidden. Also try: ₹12,34,567, a very long shop name, and a day that went over the limit.
