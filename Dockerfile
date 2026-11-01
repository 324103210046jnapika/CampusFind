# =========================================================================
# CampusFind — Production Runtime Dockerfile (Java 21 LTS)
# Eclipse Temurin JRE 21 Alpine Minimal Container
# =========================================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

LABEL maintainer="CampusFind Engineering Team"
LABEL description="Campus Lost & Found Management System - Containerized Service"

WORKDIR /app

# Create unprivileged non-root system group and user
RUN addgroup -g 1001 -S campusfind && \
    adduser -u 1001 -S campusfind -G campusfind && \
    mkdir -p /app/uploads/items && \
    chown -R campusfind:campusfind /app

# Copy compiled JAR produced by Maven build stage with appropriate file permissions
COPY --chown=campusfind:campusfind target/campusfind-*.jar app.jar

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
