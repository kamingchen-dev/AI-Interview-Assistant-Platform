FROM gradle:8.14-jdk21 AS builder

WORKDIR /workspace

# Copy build metadata first so dependency resolution remains cacheable.
COPY settings.gradle gradlew ./
COPY gradle gradle
COPY app/build.gradle app/
RUN gradle dependencies --no-daemon || true

COPY . .
RUN gradle :app:bootJar --no-daemon -x test

FROM eclipse-temurin:21-jre

WORKDIR /app
COPY --from=builder /workspace/app/build/libs/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
