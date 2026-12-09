# Issue #55 — PostgreSQL/JPA/Flyway validation runbook

Status: prepared on 8 December 2026 by Mert (Docker unavailable in his environment); **EXECUTED by Barış — PASS** (run start 2026-12-08T21:21:23Z, Temurin JDK 21.0.13.1, PostgreSQL 18.7 at the approved digest, WSL2 Docker). Actual per-scenario results, evidence files and the line-ending note are recorded in the [implementation report](PostgreSQL_Implementation_Report.md#local-postgresql-integration-and-lifecycle). Commands are for an existing trusted Linux/WSL Docker environment. Do not install Docker/WSL or use an unknown remote engine; a new source revision needs its own run before its checks are marked PASS.

Related: [#55 implementation](https://github.com/mert494/student-information-system/issues/55), [Arda's D1–D4 approval](https://github.com/mert494/student-information-system/issues/52#issuecomment-7464038276), [local preparation report](PostgreSQL_Implementation_Report.md). D5 remains undecided. The external database Maven profile is a local verification mechanism, not a Testcontainers/service-container CI decision.

## Preconditions and isolated inputs

The recorded run used a detached worktree at the foundation base `27befc73` with the 15 transferred files applied; that content is now committed on `feature/55-datasource-migration-baseline` (tree `09aca5f3dc5b863473a1de9ba39883bd4d440ac2`). To repeat the run, use a checkout of that branch revision. JDK 21, Maven Wrapper network access, Python 3, Bash, curl, Docker Engine and Compose v2 must already be available. Do not reuse a shared database or volume. These commands create two uniquely named disposable projects and use dummy credentials only.

First follow the transfer ZIP root `ISSUE55_HANDOFF.md` to verify/extract outside any checkout and apply only to a new detached worktree at the exact authorized base. Never unzip over an existing checkout. The package root `ISSUE55_VALIDATE.sh` runs the five Bash blocks below in order; run it from that new worktree root. For manual execution, set `ISSUE55_TRANSFER_DIR` to the verified extraction directory and run all sections sequentially in the **same Bash shell at that worktree root**. Select an existing trusted local Unix-socket Docker context through `ISSUE55_TRUSTED_DOCKER_CONTEXT`; other endpoints are refused. Keep stdout/stderr evidence; `set -e` makes failed assertions stop the sequence. Do not use `set -x`, dump the environment, or run `docker compose config` without `--quiet`.

```bash
set -euo pipefail
ROOT=$(pwd)
TRANSFER=${ISSUE55_TRANSFER_DIR:?Set the verified extraction directory}
python3 "$TRANSFER/ISSUE55_APPLY.py" --worktree "$ROOT" --verify-only
DOCKER=(docker --context "${ISSUE55_TRUSTED_DOCKER_CONTEXT:?Select an existing trusted local context}")
DOCKER_ENDPOINT=$("${DOCKER[@]}" context inspect "$ISSUE55_TRUSTED_DOCKER_CONTEXT" --format '{{.Endpoints.docker.Host}}')
case "$DOCKER_ENDPOINT" in unix://*) ;; *) echo 'Refusing a non-local-Unix-socket Docker endpoint'; exit 1 ;; esac
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
EVIDENCE="$ROOT/_local/postgres-$(date -u +%Y%m%dT%H%M%SZ)-$$"
mkdir -p "$EVIDENCE"
exec > >(tee "$EVIDENCE/commands.log") 2>&1
cp "$TRANSFER/ISSUE55_SOURCE_SHA256.json" "$EVIDENCE/source-sha256.json"
cp "$TRANSFER/ISSUE55_VALIDATE.sh" "$EVIDENCE/validation-commands.sh"
java -version 2>&1 | tee "$EVIDENCE/jdk.log"
javac -version 2>&1 | tee "$EVIDENCE/javac.log"
grep -Eq '^javac 21\.' "$EVIDENCE/javac.log"
grep -Eq 'version "21\.' "$EVIDENCE/jdk.log"
"${DOCKER[@]}" version
"${DOCKER[@]}" compose version
git status --short
git rev-parse HEAD
git diff --binary > "$EVIDENCE/prepared-tracked.patch"
# The copied source manifest includes every new and modified file; metadata remains outside Git.
git ls-files --others --exclude-standard > "$EVIDENCE/new-source-files.txt"

PROJECT="sis55-$(date -u +%Y%m%d%H%M%S)-$$"
FRESH_PROJECT="${PROJECT}-fresh"
printf '%s\n' "$PROJECT" "$FRESH_PROJECT" > "$EVIDENCE/projects.txt"
export POSTGRES_DB=sis_candidate POSTGRES_USER=sis_local
export POSTGRES_PASSWORD=issue55-disposable-dummy-only
export SPRING_PROFILES_ACTIVE=postgres
export SPRING_DATASOURCE_USERNAME="$POSTGRES_USER"
export SPRING_DATASOURCE_PASSWORD="$POSTGRES_PASSWORD"
export POSTGRES_PORT=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
APP_PORT=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
export SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:$POSTGRES_PORT/$POSTGRES_DB"
while [[ "$APP_PORT" = "$POSTGRES_PORT" ]]; do
  APP_PORT=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')
done
IMAGE='postgres:18.7@sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328'
DC=("${DOCKER[@]}" compose --file "$ROOT/compose.yaml" --project-name "$PROJECT" --env-file "$ROOT/.env.example")
FC=("${DOCKER[@]}" compose --file "$ROOT/compose.yaml" --project-name "$FRESH_PROJECT" --env-file "$ROOT/.env.example")
APP_PID=''
stop_app() {
  if [[ -n "$APP_PID" ]]; then kill "$APP_PID" 2>/dev/null || true; wait "$APP_PID" || true; APP_PID=''; fi
}
# Stops only the process started here. On failure keep disposable volumes for diagnosis.
trap stop_app EXIT
for p in "$PROJECT" "$FRESH_PROJECT"; do
  if "${DOCKER[@]}" volume inspect "${p}_candidate_postgres" >/dev/null 2>&1; then
    echo "Refusing existing volume for $p"; exit 1
  fi
  test -z "$("${DOCKER[@]}" ps -aq --filter "label=com.docker.compose.project=$p")"
  if "${DOCKER[@]}" network inspect "${p}_default" >/dev/null 2>&1; then
    echo "Refusing existing network for $p"; exit 1
  fi
done
"${DC[@]}" config --quiet
printf 'Projects: %s %s\nEvidence: %s\n' "$PROJECT" "$FRESH_PROJECT" "$EVIDENCE"
```

Record each command, JDK version, exact image digest, expected/actual observation, result and log path in the report. An interrupted or unexecuted section remains BLOCKED/INCONCLUSIVE. A successful old P0 or JDK 25 spike is not evidence for this source snapshot.

## Build, clean database and JPA verification

Expected: backend unit checks pass before DB tests; image matches the approved digest, server is 18.7, loopback-only port, `/var/lib/postgresql/18/docker` data directory, V1 applied once. `postgres-it` must execute **two** Failsafe tests with no failures/errors/skips. It validates the test-only JPA mapping, commits/reads a marker across application contexts and deliberately rejects a missing-column mapping. The negative mapping's expected ERROR log is not a failed test; inspect the XML result. No production entity or domain table is added.

```bash
(cd backend && ./mvnw -version) 2>&1 | tee "$EVIDENCE/maven-version.log"
grep -Eq 'Java version: 21([., ]|$)' "$EVIDENCE/maven-version.log"
python3 -B -m unittest discover -s scripts/tests -v 2>&1 | tee "$EVIDENCE/coverage-tool-tests.log"
(cd backend && ./mvnw -B -ntp clean verify) 2>&1 | tee "$EVIDENCE/clean-verify.log"
python3 scripts/verify_coverage.py backend --coverage backend/target/site/jacoco/jacoco.xml --tests backend/target/surefire-reports | tee "$EVIDENCE/backend-coverage-gate.log"
"${DC[@]}" up -d --wait postgres
"${DC[@]}" ps
test "$("${DC[@]}" port postgres 5432)" = "127.0.0.1:$POSTGRES_PORT"
"${DOCKER[@]}" image inspect "$IMAGE" --format '{{json .RepoDigests}}' | tee "$EVIDENCE/image-digests.log"
grep -Fq 'sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328' "$EVIDENCE/image-digests.log"
sql() { "${DC[@]}" exec -T postgres psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -At -c "$1"; }
sql 'show server_version;' | tee "$EVIDENCE/server-version.log"
grep -Eq '^18\.7( |$)' "$EVIDENCE/server-version.log"
test "$(sql 'show data_directory;')" = '/var/lib/postgresql/18/docker'

JAR="$ROOT/backend/target/sis-foundation-0.0.1-SNAPSHOT.jar"
start_app() {
  local name="$1"
  java -jar "$JAR" --spring.profiles.active=postgres --server.port="$APP_PORT" > "$EVIDENCE/$name.log" 2>&1 &
  APP_PID=$!
  local ready=false
  for ((i=0; i<120; i++)); do
    if curl --silent --fail "http://127.0.0.1:$APP_PORT/health" > "$EVIDENCE/$name-health.json"; then ready=true; break; fi
    kill -0 "$APP_PID" 2>/dev/null || { echo "Startup failed: $name"; return 1; }
    sleep 0.5
  done
  test "$ready" = true
  python3 - "$EVIDENCE/$name-health.json" <<'PY'
import json, sys
b = json.load(open(sys.argv[1]))
assert set(b) == {'status', 'service', 'uptimeSeconds'}
assert b['status'] == 'UP' and b['service'] == 'sis-foundation'
assert isinstance(b['uptimeSeconds'], int) and b['uptimeSeconds'] >= 0
PY
  test "$(curl --silent --output "$EVIDENCE/$name-diagnostics.json" --write-out '%{http_code}' "http://127.0.0.1:$APP_PORT/actuator/health")" = 404
  grep -Fq 'Initialized JPA EntityManagerFactory' "$EVIDENCE/$name.log"
}
assert_v1() { test "$(sql "select count(*) from flyway_schema_history where version='1' and success;")" = 1; }
start_app clean-start
grep -Fq 'Successfully applied 1 migration' "$EVIDENCE/clean-start.log"
assert_v1
stop_app
# Separate local integration evidence. No unit-coverage agent is attached to Failsafe.
(cd backend && ./mvnw -B -ntp -Ppostgres-it verify) 2>&1 | tee "$EVIDENCE/jpa-it.log"
cp -r backend/target/failsafe-reports "$EVIDENCE/"
python3 - "$EVIDENCE/failsafe-reports" <<'PY'
import pathlib, sys, xml.etree.ElementTree as ET
reports = list(pathlib.Path(sys.argv[1]).glob('TEST-*.xml'))
assert len(reports) == 1
r = ET.parse(reports[0]).getroot()
assert int(r.get('tests')) == 2
assert all(int(r.get(k, 0)) == 0 for k in ('failures', 'errors', 'skipped'))
PY
assert_v1
ROW=$(sql 'select marker, created_at from sis_technical.schema_info where id=1;')
printf '%s\n' "$ROW" | tee "$EVIDENCE/jpa-row-before-restart.txt"
[[ "$ROW" == jpa-* ]]
HISTORY=$(sql 'select installed_rank, version, checksum, installed_on, success from flyway_schema_history order by installed_rank;')
printf '%s\n' "$HISTORY" > "$EVIDENCE/flyway-history-before-restart.txt"
```

## Application and database restart persistence

Expected: unchanged Flyway history and exact JPA marker/timestamp, zero new migration on application restart and container recreation. `down` here has **no `-v`**. Check runtime DB/JPA startup logs in addition to the process-health response.

```bash
start_app app-restart
grep -Fq 'No migration necessary' "$EVIDENCE/app-restart.log"
assert_v1
test "$(sql 'select marker, created_at from sis_technical.schema_info where id=1;')" = "$ROW"
test "$(sql 'select installed_rank, version, checksum, installed_on, success from flyway_schema_history order by installed_rank;')" = "$HISTORY"
stop_app
"${DC[@]}" down
"${DOCKER[@]}" volume inspect "${PROJECT}_candidate_postgres" > "$EVIDENCE/kept-volume.json"
"${DC[@]}" up -d --wait postgres
start_app database-restart
grep -Fq 'No migration necessary' "$EVIDENCE/database-restart.log"
assert_v1
test "$(sql 'select marker, created_at from sis_technical.schema_info where id=1;')" = "$ROW"
test "$(sql 'select installed_rank, version, checksum, installed_on, success from flyway_schema_history order by installed_rank;')" = "$HISTORY"
stop_app
"${DC[@]}" down
```

## Fresh-volume control and unavailable database

Expected: a different disposable project initializes V1 once and has the original technical marker with a new timestamp. After stopping that database, the packaged backend must exit nonzero within 30 seconds; log must identify a connection failure, and it must not start successfully. This section has **not** been run locally.

```bash
"${FC[@]}" up -d --wait postgres
# Reuse the SQL/startup helpers against only this fresh project.
DC=("${FC[@]}")
start_app fresh-volume
grep -Fq 'Successfully applied 1 migration' "$EVIDENCE/fresh-volume.log"
assert_v1
FRESH_ROW=$(sql 'select marker, created_at from sis_technical.schema_info where id=1;')
printf '%s\n' "$FRESH_ROW" > "$EVIDENCE/fresh-volume-row.txt"
[[ "$FRESH_ROW" == issue-55-technical-baseline\|* ]]
test "$FRESH_ROW" != "$ROW"
test "$(sql 'select created_at from sis_technical.schema_info where id=1;')" != "${ROW#*|}"
stop_app
"${FC[@]}" down
python3 - "$JAR" "$APP_PORT" "$POSTGRES_PORT" "$EVIDENCE" <<'PY'
import pathlib, socket, subprocess, sys, time
jar, app_port, db_port, evidence = sys.argv[1:]
with socket.socket() as s:
    assert s.connect_ex(('127.0.0.1', int(db_port))) != 0, 'DB port is still available'
path = pathlib.Path(evidence) / 'database-unavailable.log'
start = time.monotonic()
with path.open('w') as log:
    result = subprocess.run(['java', '-jar', jar, '--spring.profiles.active=postgres',
                             '--server.port=' + app_port], stdout=log, stderr=subprocess.STDOUT, timeout=30)
elapsed = time.monotonic() - start
text = path.read_text()
assert result.returncode != 0 and elapsed < 30
assert 'Started SisFoundationApplication' not in text
assert any(s in text for s in ('Connection refused', 'Unable to obtain connection', 'Connection to 127.0.0.1'))
print(f'Unavailable DB: exit={result.returncode}, elapsed={elapsed:.2f}s, log={path.name}')
PY
```

## Evidence review and retained test volumes

Check that logs contain no dummy password; a failure here invalidates the log-safety result. This narrow scan only covers these controlled dummy inputs, not arbitrary future credentials. Record application/test classpath, exact source snapshot and logs, then copy `backend/target/surefire-reports`, `backend/target/site/jacoco` and final Failsafe reports into the evidence directory. Keep generated evidence outside Git. Do not label these local runs hosted CI.

```bash
cp -r backend/target/surefire-reports backend/target/site/jacoco "$EVIDENCE/"
python3 - "$EVIDENCE" <<'PY'
import os, pathlib, sys
secret = os.environ['SPRING_DATASOURCE_PASSWORD']
paths = [p for p in pathlib.Path(sys.argv[1]).rglob('*') if p.is_file() and p.suffix in ('.log', '.json', '.xml')]
assert paths
assert all(secret not in p.read_text(errors='replace') for p in paths), 'Password found in evidence; do not publish logs'
print('Controlled-input log scan: no password found')
PY
find "$EVIDENCE" -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > "$EVIDENCE/SHA256SUMS"
# No volume deletion. Retain both uniquely named disposable volumes for review.
printf 'Retained test volumes: %s_candidate_postgres %s_candidate_postgres\n' "$PROJECT" "$FRESH_PROJECT"
printf 'Execution finished; independently review outcomes and artifacts in %s before recording PASS.\n' "$EVIDENCE"
```

If any step fails, retain evidence, stop the app, and inspect only these project containers/volumes. Do not delete another project's database to recover. Review findings and rerun from new unique projects after fixes.
