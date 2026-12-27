import json
from datetime import date, datetime, timedelta

import pytest

from ml import seed, store, train
from ml.category import Payment, guess
from ml.money_math import forecast, is_unusual
from ml.tests.fixtures.made_up import export
from ml.text import amount_band, clean


def test_clean_text_has_no_numbers_that_are_private():
    assert clean("SWIGGYBLR*98765 43210@okbank Ref 700100200301") == "swiggyblr ref"
    assert clean("Café 24x7, சென்னை") .startswith("café 24x7")
    assert amount_band(1500) == "tiny" and amount_band(10_00_000) == "huge"


def test_short_seed_words_must_be_whole_words():
    rules = seed.load()
    assert seed.match("SWIGGYBLR", rules) == "Food"
    assert seed.match("motorola store", rules) != "Travel"
    assert seed.match("nothing known", rules) is None


def test_training_needs_enough_real_rows(tmp_path, monkeypatch, capsys):
    monkeypatch.setattr(train, "MODELS", tmp_path / "models")
    assert train.main([str(export(tmp_path / "few.csv", 50))]) == 1
    assert "50 of 300 checked payments" in capsys.readouterr().out
    assert not (tmp_path / "models").exists()


def test_train_save_load_and_go_back(tmp_path, monkeypatch, capsys):
    folder = tmp_path / "models"
    monkeypatch.setattr(train, "MODELS", folder)
    file = export(tmp_path / "made-up.csv")
    rows = train.read_export(file)
    assert len(rows) == 400, "friends and unchecked payments are left out"
    assert train.main([str(file)]) == 0
    assert "Rules alone right" in capsys.readouterr().out
    model, facts = store.load(folder)
    assert facts["on"] and facts["rows"] == 400 and facts["limit"] >= 0.75
    category, sure = guess(model, [Payment("QX BAKERY 123456", 12_000, datetime(2027, 6, 1, 9), "ICICI")])[0]
    assert category == "Food" and sure > 0.75

    first = store.versions(folder)[0]
    for i in range(3):  # three more by hand, so the oldest is thrown away
        (folder / f"2030010{i}-000000.joblib").write_bytes(b"x")
        (folder / f"2030010{i}-000000.json").write_text("{}")
    assert first in store.versions(folder)
    store.use(folder, first)
    assert store.load(folder)[1]["version"] == first
    with pytest.raises(ValueError):
        store.use(folder, "no-such")


def test_a_changed_or_switched_off_model_is_not_loaded(tmp_path):
    version = store.save(tmp_path, {"a": 1}, {"on": True})
    assert store.load(tmp_path)[0] == {"a": 1}
    facts = tmp_path / f"{version}.json"
    facts.write_text(json.dumps(json.loads(facts.read_text()) | {"on": False}))
    assert store.load(tmp_path) is None
    facts.write_text(json.dumps(json.loads(facts.read_text()) | {"on": True}))
    (tmp_path / f"{version}.joblib").write_bytes(b"something else")
    assert store.load(tmp_path) is None


def test_the_limit_keeps_19_of_20_right():
    truth = ["Food"] * 20
    guesses = [("Food", 0.9)] * 19 + [("Travel", 0.8)]
    assert train.least_sure(guesses, truth) == 0.75
    assert train.least_sure([("Travel", 0.99)] * 20, truth) is None


def test_forecast_by_hand():
    today = date(2027, 3, 28)
    days = {today - timedelta(days=n): 10_000 + (n % 3) * 1_000 for n in range(1, 70)}
    f = forecast(today, date(2027, 3, 31), 500_000, 80_000, days)
    assert f["ready"] and f["lowPaise"] <= f["usualPaise"] <= f["highPaise"]
    assert 580_000 + 3 * 10_000 <= f["usualPaise"] <= 580_000 + 3 * 12_000
    assert forecast(today, today, 500_000, 0, days)["usualPaise"] == 500_000, "nothing left on the last day"
    few = {today - timedelta(days=n): 1 for n in range(1, 22)}
    assert forecast(today, today, 0, 0, few) == {"ready": False, "weeksNeeded": 3}
    assert forecast(today, today, 0, 0, {})["weeksNeeded"] == 6


def test_unusual_by_hand():
    usual = [20_000, 25_000, 30_000, 22_000] * 5
    assert is_unusual(240_000, usual)
    assert not is_unusual(35_000, usual), "₹500 and below is never told"
    assert not is_unusual(240_000, usual[:19]), "needs 20 past payments"
    assert not is_unusual(110_000, [100_000] * 20), "10% more than always is fine"
    assert is_unusual(110_000 * 2, [100_000] * 19 + [900_000])
