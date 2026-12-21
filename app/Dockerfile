# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace

COPY settings.gradle gradlew ./
COPY gradle/ gradle/
COPY app/build.gradle app/
COPY app/src/main/ app/src/main/
RUN --mount=type=cache,target=/root/.gradle ./gradlew :app:bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=builder /workspace/app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
