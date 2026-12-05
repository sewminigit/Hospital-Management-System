# syntax=docker/dockerfile:1.7
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY pom.xml .
COPY mvnw .
COPY .mvn .mvn
COPY src ./src
COPY docker ./docker
RUN javac -d /workspace/healthcheck ./docker/HealthCheck.java
RUN --mount=type=cache,target=/root/.m2 chmod +x mvnw && ./mvnw -B package -DskipTests

FROM eclipse-temurin:21-jre
ARG HMS_UID=10001
ARG HMS_GID=10001
RUN groupadd --gid "${HMS_GID}" hms \
    && useradd --uid "${HMS_UID}" --gid hms --create-home --shell /usr/sbin/nologin hms
WORKDIR /app
COPY --from=build --chown=hms:hms /workspace/target/*.jar /app/app.jar
COPY --from=build --chown=hms:hms /workspace/healthcheck /app/healthcheck
EXPOSE 8080
USER hms:hms
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
