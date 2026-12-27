from fastapi.testclient import TestClient

from ml.service import app


def test_health_says_no_model_is_loaded():
    assert TestClient(app).get("/health").json() == {"status": "UP", "model": None}
