# =========================================================================
# Stage 1: Cache and download dependencies
# =========================================================================
FROM gradle:8.12.0-jdk21-alpine AS deps
WORKDIR /app

# Copy only the files needed to fetch dependencies
COPY build.gradle settings.gradle gradlew /app/
COPY gradle /app/gradle

# Download dependencies first without building the app source (improves caching)
RUN ./gradlew dependencies --no-daemon || true

# =========================================================================
# Stage 2: Compile and build the application
# =========================================================================
FROM gradle:8.12.0-jdk21-alpine AS builder
WORKDIR /app

# Copy the cached dependencies from the previous stage
COPY --from=deps /home/gradle/.gradle /home/gradle/.gradle
COPY --from=deps /app /app

# Copy the actual application source code
COPY src /app/src

# Package the application as an executable fat JAR (skipping tests for speed)
RUN ./gradlew bootJar --no-daemon -x test

# =========================================================================
# Stage 3: Slim runtime environment for production
# =========================================================================
FROM eclipse-temurin:21-jre-alpine AS runner
WORKDIR /app

# Create a non-root user for security compliance
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring

# Copy the compiled JAR file from the builder stage
# Note: Adjust 'app-0.0.1-SNAPSHOT.jar' to match your actual build file name
COPY --from=builder /app/build/libs/*-SNAPSHOT.jar app.jar

# Expose the default Spring Boot port
EXPOSE 8080

# Run the application
ENTRYPOINT ["java", "-jar", "app.jar"]