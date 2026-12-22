# Multi-stage Dockerfile for app-server (WildFly 42 backend)
# Stage 1: Build the WAR and stage the PostgreSQL JDBC driver
FROM eclipse-temurin:21-jdk AS builder
WORKDIR /workspace

# Copy Gradle wrapper and project configuration
COPY gradlew gradlew
COPY gradle/ gradle/
COPY build.gradle settings.gradle gradle.properties ./
COPY config/ config/
COPY app-server/ app-server/
RUN mkdir -p app-frontend

# Build WAR and stage PostgreSQL JDBC driver
RUN chmod +x gradlew && ./gradlew :app-server:war :app-server:stageMigrationWildflyDriver --no-daemon

# Stage 2: WildFly 42 Runtime
FROM quay.io/wildfly/wildfly:42.0.1.Final-jdk21

USER root
# Create media storage directory with proper permissions for jboss user
RUN mkdir -p /data/ra/files && chown -R jboss:root /data/ra/files && chmod -R 775 /data/ra/files
USER jboss

# Copy PostgreSQL driver and setup CLI script
COPY --chown=jboss:root --from=builder /workspace/app-server/build/migration-wildfly/driver/postgresql-*.jar /tmp/postgresql.jar
COPY --chown=jboss:root app-server/docker/wildfly-setup.cli /tmp/wildfly-setup.cli

# Execute WildFly CLI offline configuration to configure module, driver, datasource, and system properties
RUN /opt/jboss/wildfly/bin/jboss-cli.sh --file=/tmp/wildfly-setup.cli && \
    rm -f /tmp/postgresql.jar /tmp/wildfly-setup.cli

# Deploy the application WAR
COPY --chown=jboss:root --from=builder /workspace/app-server/build/libs/ra.war /opt/jboss/wildfly/standalone/deployments/ra.war

# Expose HTTP and management ports
EXPOSE 8080 9990

# Default entrypoint / command for WildFly
CMD ["/opt/jboss/wildfly/bin/standalone.sh", "-b", "0.0.0.0", "-bmanagement", "0.0.0.0"]
