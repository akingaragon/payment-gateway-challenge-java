# syntax=docker/dockerfile:1

# ---- Build stage: compile and package the Spring Boot jar ----
FROM gradle:8.14.3-jdk17 AS build
WORKDIR /workspace

# Copy build files first so the dependency layer is cached until they change.
COPY build.gradle settings.gradle ./
RUN gradle dependencies --no-daemon > /dev/null

COPY src ./src
# Tests run in CI and locally (./gradlew build); the image build only packages.
RUN gradle bootJar --no-daemon -x test \
    && java -Djarmode=tools -jar build/libs/*-SNAPSHOT.jar extract --layers --launcher --destination extracted

# ---- Runtime stage: a small JRE image running as a non-root user ----
FROM eclipse-temurin:17-jre
WORKDIR /app

RUN groupadd --system gateway && useradd --system --gid gateway gateway

# Layers ordered from least to most frequently changed, so rebuilds reuse the dependency layers.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER gateway
EXPOSE 8090

# Size the heap from the container's memory limit rather than the host's.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=3 \
    CMD curl -fs http://localhost:8090/actuator/health/liveness || exit 1

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
