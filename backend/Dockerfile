# Canary backend — multi-stage build.
# Stage 1 builds the fat jar, stage 2 ships a minimal JRE-only runtime image.

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

# Cache dependencies separately from source so iterative builds are fast.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

# Run as non-root.
RUN useradd --system --uid 1001 --no-create-home canary
USER 1001

COPY --from=build /workspace/target/canary-backend-*.jar /app/canary-backend.jar

ENV JAVA_OPTS="-XX:+UseG1GC -XX:MaxRAMPercentage=75.0"
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD wget -qO- http://localhost:8080/api/v1/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/canary-backend.jar"]
