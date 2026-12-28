# 8. Screens without a picture

Home, Investments and Add FD are designed: copy them from `ui-reference/`. Build the rest from the pieces in `02-ui-rules.md`, then show him a screenshot. He may ask for changes.

Bottom bar on every main screen: Home, History, +, Plan, Reports. The current one has the soft violet pill. Settings opens from the greeting at the top of Home.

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

## History

- Search, then filter chips: account, category, dates, in or out
- Glass lists grouped by day, with each day's total
- Tap an entry to edit, split, delete or mark as transfer

## Payments to check

- One card at a time: shop text, amount, account, time
- "What was this for?" with category tiles, and a switch, "Always use this for this shop"
- Possible transfers and duplicates ask a yes or no question

## Plan

- Five parts: Budgets, Bills, Goals, Lent and borrowed, Investments
- Budgets use the same tiles as Home
- Bills show the next due date first
- Investments opens the designed Investments screen
- Goals show "Save ₹8,300 a month to reach it"

## Credit cards (from Plan)

- Built from the same pieces, there is no picture of it. The card icon is drawn in the style of the others
- List: what he owes on all cards, and for each card the bill and its due date
- One card: owed, limit bar, this bill, next bill, "Pay bill", and the FD behind it
- The FD's own page shows "Used for your card", and warns before closing it
- Never asks for a card number, PIN or CVV

## Add budget (opens from the dashed tile on Home)

- Name, picture icon, monthly limit, and the switch "Counts in my daily limit"
- With more than 8 budgets, the grid grows by rows of 3 and the dashed tile stays last

## Add stock, fund and gold

Same layout as Add FD: chips, input boxes, a violet card with the result, one wide button. Fields are in `12-investments.md`.

## Reports

- Week, Month, Year at the top
- Income against spending, spending by category (bars, sorted, with amounts written on them), top shops, savings rate, net worth line
- Use category colours from the design. Do not use a pie with many slices. Every chart also has its numbers as text

## Settings

Accounts, categories, rules, daily limit, month start, Undiyal switch, bank SMS setup, import, export, backup, passkey, notifications, log out.

## Login

Page ground, the pot icon, one glass card with username, password and "Log in". Later, "Use Face ID".

## States each screen needs

First time (nothing yet), loading, normal, offline, error, amounts hidden. Also try: ₹12,34,567, a very long shop name, and a day that went over the limit.
