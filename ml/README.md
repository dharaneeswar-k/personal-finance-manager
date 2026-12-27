# Python part

Only the backend calls it, on the private network. When it is stopped, the app works on: rules sort the shops, and the forecast card is hidden.

| File | What |
|---|---|
| `seed_rules.csv`, `seed.py` | A hand-written starting list, not training data. Whole words for short patterns, longest first, so `ola` never matches `motorola`. His own rules always win |
| `category.py`, `train.py`, `store.py` | The category model, its training command, and saved versions (the last 3) |
| `money_math.py` | Month-end forecast and unusual spending |
| `service.py` | The addresses: `/health`, `/categorise`, `/forecast`, `/unusual` |

Some shops sell more than one kind of thing (Amazon also takes bill payments). Treat a seed match as a guess he can change.

## Train it

Settings shows how many more payments it needs. When there is enough, export to CSV from Settings and run, on your own computer:

```bash
uv venv ml/.venv && uv pip install --python ml/.venv/bin/python -r ml/requirements-dev.txt
```

```bash
ml/.venv/bin/python -m ml.train ~/Downloads/money-2027-06-01.csv
```

It tests on the newest 20% and prints the scores beside the plain rules. The model is switched on only when it is better than the rules and at least 95% of its answers were right. Go back with `python -m ml.train --use VERSION`. Restart the service after either.

Scores in `ml/tests` come from made-up payments. They only show that the code works.

How it was planned: `../docs/07-python-models.md`.
