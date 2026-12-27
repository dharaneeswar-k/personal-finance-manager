"""The Python service. Only the backend may call it, on the private network. It keeps nothing and logs no text or amounts."""

from contextlib import asynccontextmanager
from datetime import date, datetime

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from ml import seed, store
from ml.category import Payment, guess
from ml.money_math import forecast, is_unusual
from ml.train import MODELS

_rules = seed.load()
_loaded: tuple | None = None


@asynccontextmanager
async def _start(_: FastAPI):
    global _loaded
    _loaded = store.load(MODELS)
    yield


app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None, lifespan=_start)


@app.exception_handler(RequestValidationError)
async def _invalid(_: Request, __: RequestValidationError) -> JSONResponse:
    """The usual answer repeats what was sent. This one does not."""
    return JSONResponse({"code": "INVALID", "message": "This request is not in the right form."}, status_code=422)


class Ask(BaseModel):
    text: str = Field(max_length=300)
    amountPaise: int = Field(gt=0)
    at: datetime
    account: str = Field("", max_length=60)


class Month(BaseModel):
    today: date
    monthEnd: date
    spentPaise: int
    billsDuePaise: int = Field(ge=0)
    daily: dict[date, int] = Field(max_length=400)


class Check(BaseModel):
    amountPaise: int
    pastPaise: list[int] = Field(max_length=1000)


@app.get("/health")
def health() -> dict[str, str | None]:
    return {"status": "UP", "model": _loaded[1]["version"] if _loaded else None}


@app.post("/categorise")
def categorise(ask: Ask) -> dict[str, str | float | None]:
    if rule := seed.match(ask.text, _rules):
        return {"category": rule, "probability": 1.0, "model": "rules"}
    if _loaded:
        model, facts = _loaded
        category, sure = guess(model, [Payment(ask.text, ask.amountPaise, ask.at, ask.account)])[0]
        if sure >= facts["limit"]:
            return {"category": category, "probability": round(sure, 4), "model": facts["version"]}
    return {"category": None, "probability": None, "model": None}


@app.post("/forecast")
def month_end(m: Month) -> dict[str, int | bool]:
    return forecast(m.today, m.monthEnd, m.spentPaise, m.billsDuePaise, m.daily)


@app.post("/unusual")
def unusual(c: Check) -> dict[str, bool]:
    return {"unusual": is_unusual(c.amountPaise, c.pastPaise)}
