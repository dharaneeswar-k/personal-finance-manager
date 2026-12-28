# The app in one container, for Render's free plan (see render.yaml). The Python service is left out: the app works without it.
FROM maven:3-eclipse-temurin-25 AS api
WORKDIR /src
COPY api/pom.xml .
COPY api/src src
RUN mvn -q -B -DskipTests package

FROM node:22-alpine AS web
WORKDIR /src
COPY package.json package-lock.json ./
COPY web/package.json web/
RUN npm ci --ignore-scripts
COPY web web
COPY reference-data reference-data
RUN npm run build

FROM caddy:2-alpine AS caddy

FROM eclipse-temurin:25-jre
COPY --from=caddy /usr/bin/caddy /tmp/caddy
# A plain copy, without the right to use low ports: not needed here.
RUN cp /tmp/caddy /usr/local/bin/caddy && rm /tmp/caddy
COPY infra/Caddyfile /etc/caddy/Caddyfile
RUN sed -i 's/api:8081/127.0.0.1:8081/' /etc/caddy/Caddyfile
COPY infra/render/start.sh /start.sh
COPY --from=api /src/target/money-api.jar /app.jar
COPY --from=web /src/web/dist /srv
ENV XDG_CONFIG_HOME=/tmp XDG_DATA_HOME=/tmp
USER nobody
CMD ["bash", "/start.sh"]
