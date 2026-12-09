FROM node:22-bookworm-slim AS frontend
WORKDIR /app
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app
COPY backend/pom.xml ./
# Cache dependencies independently of application and frontend source changes.
# Retry only a dependency-transfer rate limit, never a failed test or compilation.
RUN set -eu; \
    attempt=1; \
    while true; do \
      if mvn -B -ntp dependency:go-offline > /tmp/maven-build.log 2>&1; then \
        cat /tmp/maven-build.log; rm -f /tmp/maven-build.log; break; \
      else \
        status=$?; cat /tmp/maven-build.log; \
        if [ "$attempt" -ge 3 ] || ! grep -Eiq 'Could not transfer artifact .*status code: 429' /tmp/maven-build.log || grep -Eiq 'There are test failures|COMPILATION ERROR|Failures: [1-9][0-9]*|Errors: [1-9][0-9]*' /tmp/maven-build.log; then exit "$status"; fi; \
        echo "Maven Central dependency transfer rate-limited; bounded retry $attempt of 2"; \
        sleep "$((attempt * 20))"; attempt="$((attempt + 1))"; \
      fi; \
    done

COPY backend/src ./src
COPY --from=frontend /app/dist ./src/main/resources/static
# Retry only a dependency-transfer rate limit, never a failed test or compilation.
RUN set -eu; \
    attempt=1; \
    while true; do \
      if mvn -B -ntp package > /tmp/maven-build.log 2>&1; then \
        cat /tmp/maven-build.log; rm -f /tmp/maven-build.log; break; \
      else \
        status=$?; cat /tmp/maven-build.log; \
        if [ "$attempt" -ge 3 ] || ! grep -Eiq 'Could not transfer artifact .*status code: 429' /tmp/maven-build.log || grep -Eiq 'There are test failures|COMPILATION ERROR|Failures: [1-9][0-9]*|Errors: [1-9][0-9]*' /tmp/maven-build.log; then exit "$status"; fi; \
        echo "Maven Central dependency transfer rate-limited; bounded retry $attempt of 2"; \
        sleep "$((attempt * 20))"; attempt="$((attempt + 1))"; \
      fi; \
    done

FROM eclipse-temurin:21-jre-jammy
# Apply distribution security fixes before dropping root privileges.
RUN apt-get update && apt-get upgrade -y --no-install-recommends && rm -rf /var/lib/apt/lists/*
WORKDIR /app
RUN groupadd --system briefready && useradd --system --gid briefready --home-dir /app briefready
COPY --from=backend --chown=briefready:briefready /app/target/briefready-0.1.0.jar /app/briefready.jar
USER briefready
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70.0","-jar","/app/briefready.jar"]
