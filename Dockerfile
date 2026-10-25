# =========================================================================
# CampusFind — Production Multi-Stage Dockerfile (Java 21 LTS)
# =========================================================================

# -------------------------------------------------------------------------
# Stage 1: Builder (Compiles source and packages executable Spring Boot JAR)
# -------------------------------------------------------------------------
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

# Leverage Docker layer caching for Maven dependencies
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy project source code and compile
COPY src ./src
RUN mvn clean package -DskipTests

# -------------------------------------------------------------------------
# Stage 2: Hardened Minimal Runtime (Eclipse Temurin JRE 21 Alpine)
# -------------------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine AS runtime

LABEL maintainer="CampusFind Engineering Team"
LABEL description="Campus Lost & Found Management System - Containerized Service"

WORKDIR /app

# Create unprivileged non-root system group and user
RUN addgroup -g 1001 -S campusfind && \
    adduser -u 1001 -S campusfind -G campusfind && \
    mkdir -p /app/uploads/items && \
    chown -R campusfind:campusfind /app

# Copy compiled JAR from builder stage with appropriate file permissions
COPY --from=builder --chown=campusfind:campusfind /build/target/*.jar app.jar

# Switch to non-root user
USER campusfind:campusfind

# Expose internal container port
EXPOSE 8080

# Environment variables with JVM container ergonomics
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

# Container liveness/readiness healthcheck targeting Spring Boot Actuator
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8080/actuator/health || exit 1

# Launch application
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
