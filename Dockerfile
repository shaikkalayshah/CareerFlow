FROM node:24-bookworm-slim AS client
WORKDIR /build/web
COPY web/package*.json ./
RUN npm ci --no-audit --no-fund
COPY web/index.html web/vite.config.mjs ./
COPY web/public ./public
COPY web/src ./src
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS service
WORKDIR /build/server
COPY ops/ci-maven.xml /build/settings.xml
COPY server/pom.xml ./
COPY server/src/main ./src/main
COPY --from=client /build/web/dist ./src/main/resources/static
# Tests run separately in Verify. No local targets, credentials or fixtures are copied.
RUN --mount=type=cache,target=/root/.m2/repository mvn -B -C --no-transfer-progress -s /build/settings.xml -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=service /build/server/target/careerflow-*.jar /app/careerflow.jar
ENV SPRING_PROFILES_ACTIVE=staging JOBICY_ENABLED=false JOBS_DEMO=false
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=50","-Djava.awt.headless=true","-jar","/app/careerflow.jar"]
