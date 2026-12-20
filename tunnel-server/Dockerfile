# ---- Build stage ----
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

# Copy POMs first for Docker layer caching of Maven dependencies
COPY pom.xml .
COPY tunnel-common/pom.xml tunnel-common/pom.xml
COPY tunnel-server/pom.xml tunnel-server/pom.xml
COPY tunnel-cli/pom.xml tunnel-cli/pom.xml

RUN mvn -B -pl tunnel-server -am dependency:go-offline

# Copy source and build tunnel-server fat JAR
COPY tunnel-common/src tunnel-common/src
COPY tunnel-server/src tunnel-server/src

RUN mvn -B -pl tunnel-server -am package -DskipTests

# ---- Runtime stage ----
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache curl \
    && addgroup -S naptunnel \
    && adduser -S naptunnel -G naptunnel

COPY --from=builder /build/tunnel-server/target/tunnel-server-*.jar /app/app.jar
RUN chown naptunnel:naptunnel /app/app.jar

USER naptunnel

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=25s --retries=3 \
    CMD curl -fsS http://localhost:8080/_tunnel/health || exit 1

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
