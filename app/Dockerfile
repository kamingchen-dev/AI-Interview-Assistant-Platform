# Build the executable Spring Boot JAR with Java 21.
FROM gradle:8.14-jdk21 AS builder
WORKDIR /workspace

# Copy build configuration first to improve Docker layer caching.
COPY settings.gradle gradlew ./
COPY gradle gradle
COPY app/build.gradle app/

# Warm the dependency cache. The final build still performs full resolution.
RUN gradle dependencies --no-daemon || true

COPY . .
RUN gradle :app:bootJar --no-daemon -x test

# Run the application on a smaller Java 21 runtime image.
FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=builder /workspace/app/build/libs/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
