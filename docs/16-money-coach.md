# 16. Money coach

One place that looks at everything he entered, says what to do next, and shows the sum behind each number. All of it is counted on his own server, in plain Java (`rules/coach`). No question, amount or name goes to an outside service, and no AI service is used, so it costs nothing.

It never says which stock or fund to buy, and it never promises what comes next.

## What is on it

| Page | What it says |
|---|---|
| Coach | What is left before the next salary, the three things to do first, the question box, and the way to all pages |
| Until your salary | The line day by day with its range, the sum, if there is enough for each payment, and if the coach was right before |
| All my tips | Each tip with its sum and one button that does it. "Not now" hides it for 2 weeks, "Not useful" for a year. A payment that is not safe comes back the next day |
| Money health | Seven checks with their limits. The limits are common rules of thumb, and the page says so |
| My week | One week from Monday to Sunday, next to the week before |
| What I learned | Habits, payments that come back, prices that went up |
| Why more, why less | Two times 30 days, by category: more often, or more each time. The two add up to the change |
| Where can I save? | His usual week next to his own cheaper weeks. Never next to other people |
| What if? | One year with another salary, spending, prices, a new EMI or a big buy |
| One week challenge | A goal for 7 days that he reached before in some weeks |
| When do I reach my goals? | At the speed he saves now |

## How it looks ahead

1. It takes his own past weeks, whole weeks, so his weekends stay weekends. The last weeks count more.
2. It plays them again 2,000 times, each time in another order, and puts the bills, EMIs, card bills, SIPs and income on their days.
3. The middle is the number on the card. 8 of 10 runs are inside the range. "93 in 100" means: in 93 of 100 runs there was enough on that day.
4. **It checks itself.** It goes back some weeks, looks ahead without seeing what came after, and compares with what he really spent. That picks the way of guessing that fits him best, and makes the range wider when it was too narrow. The page shows each check, right or wrong.

- Less than 4 weeks of entries: it counts with his daily limit, and shows no chances. Without a limit it says what is missing.
- The same day gives the same answer each time.
- Bills are not in the daily spending, so nothing is counted twice. The lines on the page add up to the last number.

## How it learns

- **Tips:** danger first, always. The others by how much they are worth in a month, how sure it is, and what he did with that kind before. A kind he uses comes up to twice as strong, a kind he always hides fades. At most one of each kind among the first ones.
- **Habits:** a habit is only told when it is at least a quarter larger, and when mixing his days up 1,000 times gives one as large in less than 5 of 100. So a lucky week is not called a habit.
- **Cheaper weeks:** the middle one of his last 8 weeks, next to the lower half of them. Something he buys in less than 3 of 4 weeks has no usual week, so it gives no tip.
- **Payments that come back:** the same name, nearly the same amount, at the same distance: 4 times for a week, 3 for a month, 2 for a year.
- **Questions:** see below. When he picks the right meaning, that way of asking is kept, without numbers and names.

It has no opinion before it has data. Nothing here was measured on his real entries yet. The checks on the page do that by themselves, week by week.

## The question box

He asks in his own words: "swiggy last month?", "can i buy a phone for 15k". English only for now. It reads the time, the amount, the shop or category, and mends small spelling mistakes. Then it finds the nearest of 29 kinds of questions by the words and by pieces of three letters.

- Sure: the answer, the sum, and buttons to go on
- Not sure: up to three meanings to choose from. It never makes up an answer
- Questions about which stock or fund to buy get: "I do not say what to buy", and what it can show

On made-up questions it was not built with, it understood 33 of 36.

## Numbers from outside

Free, without an account, and the same for everyone. Nothing about him is sent.

| What | From | How often | Without it |
|---|---|---|---|
| How much prices rise in India in a year | World Bank, `api.worldbank.org` | Once a month | The last known year, saved in the app |
| What his funds were worth at the end of each month, up to 10 years back | AMFI's history file. The app downloads the file with all funds and keeps only his, so AMFI does not learn which he has | 6 months at a time, every 6 hours, until all are there | The page says that the past is not loaded yet |

Switches: `WORLD_BANK_ON`, `AMFI_HISTORY_ON`. Big festival days, Pongal and Deepavali, are written in `Tipster` up to January 2028, because no free list for Tamil Nadu could be confirmed. Add the next years there.

## What it keeps

Only what he told it: which tips he used or hid (`coach_answer`), new ways to ask (`coach_phrase`), challenges (`challenge`). All the rest is counted again from the entries, so a corrected entry corrects the coach too.

## Messages

At most: a payment that is not safe, the week on Monday, and the end of a challenge. Amounts are hidden like in all messages.
