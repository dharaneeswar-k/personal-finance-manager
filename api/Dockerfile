FROM --platform=$BUILDPLATFORM maven:3-eclipse-temurin-25 AS build
WORKDIR /src
COPY api/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY api/src src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:25-jre
COPY --from=build /src/target/money-api.jar /app.jar
USER nobody
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "/app.jar"]
