import pytest
from fastapi.testclient import TestClient

from ml.service import app


@pytest.fixture
def client():
    with TestClient(app) as c:
        yield c


def test_health_says_there_is_no_model(client):
    assert client.get("/health").json() == {"status": "UP", "model": None}


def test_categorise_uses_rules_and_otherwise_says_nothing(client):
    ask = {"text": "SWIGGY", "amountPaise": 25_000, "at": "2027-01-05T20:00:00"}
    assert client.post("/categorise", json=ask).json() == {"category": "Food", "probability": 1.0, "model": "rules"}
    assert client.post("/categorise", json=ask | {"text": "SOMEWHERE"}).json()["category"] is None


def test_forecast_and_unusual(client):
    f = client.post("/forecast", json={"today": "2027-01-05", "monthEnd": "2027-01-31", "spentPaise": 100, "billsDuePaise": 0, "daily": {"2027-01-04": 5}})
    assert f.json() == {"ready": False, "weeksNeeded": 6}
    assert client.post("/unusual", json={"amountPaise": 240_000, "pastPaise": [20_000] * 25}).json() == {"unusual": True}


def test_an_error_never_repeats_what_was_sent(client):
    r = client.post("/categorise", json={"text": "PRIVATE SHOP", "amountPaise": -5, "at": "x"})
    assert r.status_code == 422 and "PRIVATE" not in r.text
