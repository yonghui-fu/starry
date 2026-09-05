# =============================================================================
# Starry Backend Dockerfile
# - Multi-stage: builder (JDK + Maven) -> runtime (JRE only, non-root)
# - Health check on /api/v1/health
# - Container-aware JVM sizing (cgroup memory aware)
# =============================================================================

# ---------- Stage 1: build ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

# Copy parent pom + every module pom up-front so the dependency layer is
# cached independently of source changes (only re-resolved when poms change).
COPY pom.xml ./
COPY starry-common/pom.xml    ./starry-common/
COPY starry-provider/pom.xml  ./starry-provider/
COPY starry-mcp/pom.xml       ./starry-mcp/
COPY starry-workflow/pom.xml  ./starry-workflow/
COPY starry-knowledge/pom.xml ./starry-knowledge/
COPY starry-agent/pom.xml     ./starry-agent/
COPY starry-chat/pom.xml      ./starry-chat/
COPY starry-app/pom.xml       ./starry-app/

RUN mvn -B -q -pl starry-app -am dependency:go-offline

# Now copy sources - this layer invalidates only when source files change.
COPY starry-common    ./starry-common
COPY starry-provider  ./starry-provider
COPY starry-mcp       ./starry-mcp
COPY starry-workflow  ./starry-workflow
COPY starry-knowledge ./starry-knowledge
COPY starry-agent     ./starry-agent
COPY starry-chat      ./starry-chat
COPY starry-app       ./starry-app

# Package only the app module (with -am to also build its dependencies).
# Skip tests - CI runs them; this step just produces the executable JAR.
RUN mvn -B -DskipTests -pl starry-app -am package

# ---------- Stage 2: runtime ----------
FROM eclipse-temurin:17-jre-jammy

# curl is needed for HEALTHCHECK; the slim JRE image does not ship it.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl ca-certificates \
    && rm -rf /var/lib/apt/lists/*

# Spring Boot's embedded Tomcat writes work files (e.g. /tmp/tomcat-docbase.*)
# here at runtime, so declare it as a volume.
VOLUME ["/tmp"]

# Non-root user (system account, UID/GID 1000).
RUN groupadd --system --gid 1000 spring \
    && useradd  --system --uid 1000 --gid spring \
                --home-dir /app --shell /usr/sbin/nologin \
                spring

WORKDIR /app

# Pull in only the executable JAR produced by spring-boot-maven-plugin.
COPY --from=build /workspace/starry-app/target/starry-app-*.jar /app/starry-app.jar
RUN chown -R spring:spring /app

USER spring

EXPOSE 8080

# Container-aware JVM: cap heap at 75% of the container memory limit,
# fail fast on OOM so the orchestrator can restart cleanly.
# JAVA_TOOL_OPTIONS is honored by the JVM automatically; keep it overridable.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

# --start-period 60s covers Spring Boot's lazy bean init on cold boot.
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD curl -fsS http://localhost:8080/api/v1/health || exit 1

# exec form so SIGTERM reaches the JVM and triggers graceful shutdown.
ENTRYPOINT ["java", "-jar", "/app/starry-app.jar"]
