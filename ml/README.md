# Python part

`seed_rules.csv` is a hand-written starting list, not training data. Match whole words after cleaning the text, longest pattern first, so that `ola` never matches `motorola`. The user's own rules always win.

Some shops sell more than one kind of thing (Amazon also takes bill payments). Treat a seed match as a guess he can change.

How to build and train: `../docs/07-python-models.md`.
