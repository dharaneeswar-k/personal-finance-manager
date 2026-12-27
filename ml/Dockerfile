FROM python:3.13-slim
WORKDIR /app
COPY ml/requirements.txt ml/requirements.txt
RUN pip install --no-cache-dir -r ml/requirements.txt
COPY ml/__init__.py ml/service.py ml/seed_rules.csv ml/
USER nobody
CMD ["uvicorn", "ml.service:app", "--host", "0.0.0.0", "--port", "8000", "--no-access-log"]
