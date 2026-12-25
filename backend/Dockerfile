FROM eclipse-temurin:21-jdk-jammy@sha256:d8f38a1b0dd10ea48bfdd161614157d29ef6154ca86371446dcd54cadcda8faf AS build
# The existing wrapper pins the ZIP checksum but falls back to tar.gz without unzip.
# Keep its source/checksum intact and supply the required build-only extraction tool.
RUN apt-get update && apt-get install -y --no-install-recommends unzip \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /workspace/backend
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw
COPY src/ src/
# The existing conformance checks read these sibling files; never skip the checks.
COPY --from=contracts openapi.yaml /workspace/api/openapi.yaml
COPY --from=frontend_contract sis.ts /workspace/frontend/src/api/sis.ts
COPY --from=frontend_contract gradeContract.ts /workspace/frontend/src/api/gradeContract.ts
# Cache Maven downloads only; clean verify regenerates reports when this layer runs.
RUN --mount=type=cache,id=sis-s4-03-maven,target=/root/.m2 \
    ./mvnw -B -ntp -Dstyle.color=never clean verify
# Image-only HTTP liveness probe: no curl/package installation or product API change.
RUN mkdir -p /opt/healthcheck && printf '%s\n' \
    'import java.net.URI;' \
    'import java.net.http.*;' \
    'import java.time.Duration;' \
    'public class Healthcheck {' \
    '  public static void main(String[] args) throws Exception {' \
    '    try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {' \
    '      var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8080/health")).timeout(Duration.ofSeconds(3)).GET().build();' \
    '      if (client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() != 200) System.exit(1);' \
    '    }' \
    '  }' \
    '}' > /tmp/Healthcheck.java && javac -d /opt/healthcheck /tmp/Healthcheck.java

FROM scratch AS validation-reports
COPY --from=build /workspace/backend/target/surefire-reports/ /surefire-reports/
COPY --from=build /workspace/backend/target/http-contract-reports/ /http-contract-reports/
COPY --from=build /workspace/backend/target/http-contract-guard-reports/ /http-contract-guard-reports/
COPY --from=build /workspace/backend/target/mvp-contract-reports/ /mvp-contract-reports/
COPY --from=build /workspace/backend/target/site/ /site/
COPY --from=build /workspace/backend/target/mvp-contract-examples.json /mvp-contract-examples.json

FROM eclipse-temurin:21-jre-jammy@sha256:a1f290685211bdddc1bae17d9de360807e6e2c21db84111d9420416786905e9c AS runtime
WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/backend/target/sis-foundation-0.0.1-SNAPSHOT.jar /app/sis.jar
COPY --from=build /opt/healthcheck/ /opt/healthcheck/
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=6 \
    CMD ["java", "-cp", "/opt/healthcheck", "Healthcheck"]
ENTRYPOINT ["java", "-jar", "/app/sis.jar"]

