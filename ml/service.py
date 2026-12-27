"""The Python service. Only the backend may call it. The models come in Phase 9."""

from fastapi import FastAPI

app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)


@app.get("/health")
def health() -> dict[str, str | None]:
    return {"status": "UP", "model": None}
