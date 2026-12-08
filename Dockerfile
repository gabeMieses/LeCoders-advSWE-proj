# Container image for the poll service, used by the Cloud Run deployment (issue #38).
# Stage 1 builds the jar with Maven; stage 2 runs it on a small Java 17 runtime image.
# Tests are not run here: CI runs the full mvn verify on every pull request.
#
# AI-generated with Claude Code (Opus 5.5); reviewed and tested by JB Diei.

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY config config
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/poll-service-*.jar app.jar
# Cloud Run tells the container which port to listen on through PORT (8080 by default).
ENV PORT=8080
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java -Dserver.port=${PORT} -jar app.jar"]
