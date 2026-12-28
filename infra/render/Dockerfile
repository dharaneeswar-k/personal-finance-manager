# The whole app in one container, for a small host with one web service (Render). Same code as the other images.
FROM maven:3-eclipse-temurin-25 AS api
WORKDIR /src
COPY api/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY api/src src
RUN mvn -q -B -DskipTests package && java -Djarmode=tools -jar target/money-api.jar extract --destination /app/api

FROM node:22-alpine AS web
WORKDIR /src
COPY package.json package-lock.json ./
COPY web/package.json web/
RUN npm ci --ignore-scripts
COPY web web
COPY reference-data reference-data
RUN npm run build

FROM python:3.13-slim AS base
COPY --from=eclipse-temurin:25-jre /opt/java/openjdk /opt/java
COPY --from=api /app/api /app/api
COPY infra/render/java.options /app/java.options

# One practice start with an empty database. Java remembers its work, so the real start needs far less of a small processor.
FROM postgres:18 AS practice
COPY --from=base /opt/java /opt/java
COPY --from=base --chown=postgres /app /app
WORKDIR /app/api
USER postgres
ENV DB_URL=jdbc:postgresql://localhost:5432/money APP_USERNAME=practice APP_PASSWORD=practice-only-1 AMFI_ON=false
RUN initdb -D /tmp/db -U money --auth=trust >/dev/null \
 && pg_ctl -D /tmp/db -o "-k /tmp" -w start >/dev/null \
 && createdb -h localhost -U money money \
 && /opt/java/bin/java @/app/java.options -XX:AOTCacheOutput=start.aot -Dspring.context.exit=onRefresh -jar money-api.jar \
 && test -s start.aot

FROM base
COPY --from=caddy:2-alpine /usr/bin/caddy /usr/bin/caddy
COPY ml/requirements.txt /app/ml/requirements.txt
RUN pip install --no-cache-dir -q -r /app/ml/requirements.txt
COPY ml/*.py ml/seed_rules.csv /app/ml/
COPY --from=practice /app/api/start.aot /app/api/start.aot
COPY --from=web /src/web/dist /srv
COPY infra/render/Caddyfile infra/render/start.py /app/
RUN python -m compileall -q /app/ml
USER nobody
ENV XDG_DATA_HOME=/tmp XDG_CONFIG_HOME=/tmp PYTHONUNBUFFERED=1
CMD ["python", "/app/start.py"]
