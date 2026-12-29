# 7. Python models

There is almost no data on day one, so start with rules and train later. Never present a model as smart before it has been measured on his real data.

## Order of guesses for a category

1. His own rule for that shop ("Swiggy is Food")
2. Seed rules in `ml/seed_rules.csv`
3. The trained model, only if it is switched on and sure enough
4. Otherwise: "Payments to check"

Each time he picks or changes a category, save it in `category_feedback` and offer "Always use Food for this shop".

## Model 1: category

| | |
|---|---|
| Input | Cleaned shop text, UPI ID words, amount band, hour, weekday, account |
| Model | TF-IDF on character pieces (3 to 5 letters) plus logistic regression, in one scikit-learn pipeline |
| Why | Small, quick to train on a laptop, handles odd names such as `SWIGGYBLR` |
| Train when | At least 300 checked transactions, and at least 15 in each of 5 categories |
| Test | Train on older data, test on the newest 20%. Never shuffle by time. Keep the same shop's repeats in mind: also report the score on shops not seen in training |
| Switch on when | It beats rules alone on the same test data |
| Sure enough | Probability 0.75 or more. Tune it so at least 95% of automatic guesses are right |

Clean text: lower case, remove long digit strings, phone numbers and reference numbers. Do not train on people's names from personal transfers.

## Model 2: month-end forecast

Start simple: spent so far, plus bills still due, plus the usual daily spending for the days left (median by weekday from the last 8 weeks). Show a range, not one exact number. Needs at least 6 weeks of data. Move to something bigger only if it beats this on past months.

## Model 3: unusual spending

For each category, compare the amount with its usual level using the median and the median absolute deviation. Tell him when it is far above, and above ₹500, and there are at least 20 past entries. At most one alert a day. Word it as a question: "₹2,400 at Shopping is more than usual. Is this right?"

## Service

| Path | What |
|---|---|
| `GET /health` | Alive, and which model version is loaded |
| `POST /categorise` | Text and details in; category, probability and model version out |
| `POST /forecast`, `POST /unusual` | As above |

- Private network only. A 300 ms time limit in the backend; on failure use rules.
- Training is a command, `python -m ml.train`, not a public address. It reads an export, prints the scores against rules, and saves `model.joblib` with a small file holding date, row count, scores and library versions.
- Load only model files made by this project. Keep the last 3 versions, and make going back easy.
- His data is never uploaded to any outside service.

## Why the money coach is not here

Its looking ahead, habits and question box are in the Java part, `rules/coach`. They need his ledger, they are small, and the free Render server has too little memory for a second model. See `docs/16-money-coach.md`.

## Until he has data

Write the code and test it with made-up data in `ml/tests/fixtures`, clearly named as made up. Do not report scores from made-up data as if they were real. Leave the model switched off and tell him how many more checked transactions it needs.
