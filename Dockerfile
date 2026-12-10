# =========================================================================
# CampusFind — Stage 1: Maven Build Stage (Java 21 LTS)
# =========================================================================
FROM maven:3.9-eclipse-temurin-21-alpine AS builder

WORKDIR /build

# Copy Maven descriptor and source code cleanly, then package executable JAR
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

# =========================================================================
# CampusFind — Stage 2: Production Runtime Stage (Java 21 JRE Alpine)
# =========================================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

LABEL maintainer="CampusFind Engineering Team"
LABEL description="Campus Lost & Found Management System - Containerized Service"

WORKDIR /app

# Create unprivileged non-root system group, user, and writable upload storage
RUN addgroup -g 1001 -S campusfind && \
    adduser -u 1001 -S campusfind -G campusfind && \
    mkdir -p /app/uploads/items && \
    chown -R campusfind:campusfind /app

# Copy only the repackaged executable JAR produced by the build stage
COPY --from=builder --chown=campusfind:campusfind /build/target/campusfind-*.jar app.jar

# Switch to non-root user
USER campusfind:campusfind

# Expose default container port (Render supplies PORT dynamically at runtime)
EXPOSE 8080

# Production container defaults and JVM ergonomics
ENV SPRING_PROFILES_ACTIVE=prod \
    APP_UPLOAD_DIR=/app/uploads/items \
    JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

# Container liveness/readiness healthcheck targeting Spring Boot Actuator on active port
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider "http://127.0.0.1:${PORT:-${SERVER_PORT:-8085}}/actuator/health" || exit 1

# Launch application
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
