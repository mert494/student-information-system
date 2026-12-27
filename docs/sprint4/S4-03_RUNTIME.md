# S4-03-A container build and review runbook

Related: [Issue #65](https://github.com/mert494/student-information-system/issues/65).
Source base: `f50d76f5a98f377ad9b59b017d9c3d3f20a5ca69`, tree
`1fabfd888e3f28de782e101c74eb101f8c650b7d`.

Status: implementation/build/configuration candidate for Arda and Ahmet review.
S4-03-B service startup requires Arda and Barış confirmations. No service startup,
provisioning, persistent restart, browser acceptance or independent approval is
claimed by the build checks. The original workspace is not the implementation checkout.

## Scope and topology

Browser → frontend Nginx on loopback HTTP → backend:8080 → postgres:5432.
The backend has no host-published port. PostgreSQL retains its pinned 18.7 image
and project-scoped candidate_postgres volume at /var/lib/postgresql.
POSTGRES_PORT and SIS_HTTP_PORT select loopback host ports. No container name or
global volume name overrides Compose project isolation. No automatic restart
policy, default Account, demo fixture, Instructor workflow or grade feature is added.

Backend: existing Java 21 Maven Wrapper runs full clean verify; the packaged JAR
runs as UID/GID10001 with a read-only root filesystem and writable /tmp.
Frontend: locked Node24 install, TypeScript/Vite container build and existing unit
coverage tests; Nginx runs as UID/GID101 with temporary files under /tmp.
Images are digest pinned; see the Dockerfiles and retained registry/build evidence.
The Java build stage installs unzip: the unchanged wrapper otherwise selects a
tar.gz archive while checking the repository's ZIP checksum. The runtime image
does not receive this extraction tool. Its resolved package version is retained
in the build log; distribution checksum verification is never disabled.
No Maven/npm dependency or CI action versions are changed.

The backend contract checks read ../api/openapi.yaml and
../frontend/src/api/sis.ts. Compose supplies only those narrow additional contexts;
the checks are not skipped. Direct backend docker builds must supply both contexts.
Docker build contexts use allowlists excluding local credentials/generated outputs.
Only the runtime JAR/probe and compiled web assets/config enter final images.

The container Vite mode excludes the synthetic course-preview.html entry.
Default development/build behavior retains that preview. The runtime proxy also
rejects both preview URLs. API paths/body/error/role semantics and all handwritten
backend/frontend product source, API contract and V1–V6 bytes remain unchanged.

## Health and configuration boundary

Fresh clusters explicitly initialize all host rules with SCRAM, including loopback.
The image's default loopback trust rules would otherwise allow a wrong password
to pass a TCP SELECT. The health probe now requires psql success AND exact SELECT1
output, ignores psqlrc and stops on SQL error. Initialization settings do not
rewrite an existing pg_hba.conf or rotate an existing role password. An existing
project/volume or unexpected auth policy is a STOP; no repair/reset is authorized.
Backend HTTP health is a small image-only Java21 client for existing GET/health.
It proves process liveness, not continued database readiness. Flyway/JPA startup
must succeed before the server starts, but later DB loss is not detected by that
HTTP health endpoint. Frontend /healthz checks its own serving process only.
depends_on:service_healthy orders initial startup; it does not provide ongoing
dependency recovery. DB loss/recovery, proxy operation and persisted restart must
be tested in S4-03-B. No new backend readiness/API contract is introduced.

Compose forces postgres profile, SIS_AUTH_ENABLED=true, internal datasource DNS
and SERVER_ADDRESS=0.0.0.0. Existing AuthenticationConfiguration still reads
SIS_AUTH_JWT_SECRET_BASE64 from the environment, with at least32 decoded random
bytes. The same private key must be retained for the chosen session/key policy.
There is no signing-key argument, image build argument, repository key or fallback.

The existing .env.example remains dummy documentation; its blank signing key
deliberately fails Compose interpolation. Provide private POSTGRES_PASSWORD and
SIS_AUTH_JWT_SECRET_BASE64 in the invoking process or a private external env file.
Do not use the example password in shared environments. Never publish resolved
docker compose config output, docker inspect environment or private input files.
Use config --quiet for recorded configuration validation.

## Authorized S4-03-A build/configuration commands

Prerequisites: existing running Linux Docker engine with BuildKit/Compose.
Starting the Docker build engine is distinct from starting the SIS services.
No compose up/run/start or application entrypoint execution belongs to S4-03-A.
Build RUN instructions execute existing tests; external PostgreSQL profiles do
not run as part of the default Maven verify.

At the isolated checkout root, with private configuration already supplied:

~~~powershell
docker compose -p sis-s4-03 config --quiet
docker compose -p sis-s4-03 --progress plain build backend frontend
~~~

Both images run their normal build/unit/contract checks. Existing unit line
coverage gates remain separate at 50%. Maven dependencies/wrapper and npm package
downloads use BuildKit cache mounts; clean verify regenerates reports.
These mounts do not cache target/node_modules/reports and do not replace or
modify the existing GitHub Actions Maven/npm caches.

Build reports can be exported without starting a service or container:

~~~powershell
docker buildx build --file backend/Dockerfile --target validation-reports --build-context contracts=./api --build-context frontend_contract=./frontend/src/api --output type=local,dest=_local/s4-03/backend backend
docker buildx build --file frontend/Dockerfile --target validation-reports --output type=local,dest=_local/s4-03/frontend frontend
~~~

Use a fresh output destination if retaining a different execution. Do not copy
generated reports into Git. Validate exported evidence using the existing tools:

~~~powershell
python -B -m unittest discover -s scripts/tests -v
python -B -m unittest discover -s tests -p test_sprint2_submission.py -v
python -B scripts/run_postgres_ci.py --print-matrix
python -B scripts/verify_coverage.py backend --coverage _local/s4-03/backend/site/jacoco/jacoco.xml --tests _local/s4-03/backend/surefire-reports
python -B scripts/verify_coverage.py frontend --coverage _local/s4-03/frontend/coverage/unit/coverage-summary.json --tests _local/s4-03/frontend/reports/unit-junit.xml
~~~

Use an installed Python 3.11+ interpreter. The Windows build verifier also requires an installed
JDK21 and an available ASCII short-path alias; it is not assumed to be configured.
Image builds avoid that host-path/JDK ambiguity.

Keep five health HTTP checks, one report guard and five OpenAPI checks outside
backend unit totals. Eight real-PG profiles/126 baseline cases remain separate;
they are not executed or claimed PASS by these build checks.

## S4-03-B commands — NOT authorized/executed in this increment

After Arda/Barış confirm topology, ports, resource identity, private configuration,
key lifecycle and data-preservation boundaries, the proposed startup is:

~~~powershell
docker compose -p <confirmed-new-project> --env-file <private-file> up --build --wait -d
~~~

Replace the placeholders before execution; never select an existing project or
volume without its owner's approval. Verify routing, authentication, process/DB
health, missing/invalid configuration and failure recovery. Stop without deleting
volumes when testing persistence. No down -v, Flyway clean/repair, password reset
or SQL reseed is part of this candidate.

The existing trusted --operator commands need a real non-echo console.
Container console/TTY behavior remains unverified. No Account is created on
startup; unattended demo provisioning belongs to separately authorized S4-04.

## Review and evidence

### Historical S4-03-A validation on e692c231 (not the remediation HEAD)

| Check | Observed result |
| --- | --- |
| Backend and frontend runtime image builds | PASS; both images built locally, neither started |
| Backend `clean verify` | PASS; 532 unit tests, 5 HTTP contract checks, 1 report guard, 5 OpenAPI checks; zero failures/errors/skips |
| Backend unit line coverage | PASS; 961/1137 lines, 84.5207%, existing 50% gate |
| Frontend container build and unit tests | PASS; TypeScript/Vite, 105 tests; 385/402 lines, 95.7711%, existing 50% gate |
| Default frontend `npm run build` | PASS; existing preview entry retained outside container mode |
| Existing Python tool/submission suites | PASS; 27 + 24 tests |
| Compose configuration | PASS with ephemeral private process inputs; missing signing key rejected |
| Nginx configuration syntax | PASS as UID101 during image build using temporary loopback substitution only |
| Product sources/contracts/migrations/dependency locks/CI | No diff against accepted source base |
| Original checkout preservation | Same HEAD/status and same 66-file content snapshot digest before/after |
| Live Compose startup, database profiles, routing, authentication and recovery | NOT RUN; S4-03-B confirmation required |

The initial backend image attempt failed before Maven ran because the wrapper
selected TAR while validating its pinned ZIP checksum. The build-only unzip fix
retains the original wrapper and checksum. Failed/diagnostic logs and matching
official ZIP hash evidence remain alongside the successful final logs.

Arda: proxy/API boundary, environment-only authentication, unchanged contract and
migrations, scoped build contexts, non-root/read-only layout and health semantics.
Ahmet: actual fresh report identities/counts, source identity, coverage separation,
missing-key rejection, production-entry packaging and disclosed NOT RUN runtime cases.
Barış: later project/ports/volumes/key inputs and S4-03-B runtime/resource handling.

The generated `_local/s4-03/` logs/reports and validation summary contain actual
build/config results. No result or independent sign-off is inferred from this
runbook. Stage, commit, push, PR/Issue/settings/release changes are unauthorized.


## 17 December remediation candidate and S4-03-B handoff

Related #65 / PR #78. This supersedes the e692c231 runtime candidate; evidence
from that SHA remains historical and cannot establish acceptance of the new HEAD.
Barış must acknowledge the new exact candidate before independently starting it.
The new config/build checks and their limitations are reported in the PR comment.
No existing database was started, modified or reset by this correction.

Nginx adds nosniff, frame denial, no-referrer and a same-origin CSP with `always`,
including error responses. Inline styles remain allowed for existing React styling;
inline scripts/eval, remote scripts, frames and plugins are not allowed. HTTP
loopback does not establish TLS, so HSTS is not asserted. A 1 MiB body limit bounds
current small JSON requests; there is no approved upload route. Oversize requests
receive Nginx 413 before the backend; its HTML response is an edge error, not a
change to the four-field application Error DTO.
Spring Security also sends nosniff and frame denial; Nginx hides those two
backend copies, so each proxied API response carries one of each.

The proxy uses Docker DNS 127.0.0.11 with a five-second validity and two-second
resolver timeout; request-time variable upstream resolution permits recovery
after a backend address change. API request_uri (including query arguments) is
preserved; /api/health maps to /health and preserves its query. A transient 502
during outage/DNS cache validity is possible. Recovery timing is NOT RUN until
measured; no automatic retry of a POST is configured.

Sources: [Nginx variable proxy_pass](https://nginx.org/en/docs/http/ngx_http_proxy_module.html#proxy_pass),
[headers](https://nginx.org/en/docs/http/ngx_http_headers_module.html#add_header),
[body limit](https://nginx.org/en/docs/http/ngx_http_core_module.html#client_max_body_size),
[official PostgreSQL image initialization](https://hub.docker.com/_/postgres).

Before execution, record `git rev-parse HEAD` and require equality with the SHA
in Mert's latest PR #78 remediation comment. Use a NEW project name containing
that SHA's first seven characters, such as sis-s4-03b-<shortsha>; its dedicated
volume is <project>_candidate_postgres. Do not reuse sis-s4-03b-e692c23 or its
volume. Proposed loopback HTTP18080 and PostgreSQL15432 require fresh conflict
checks. These are instructions for Barış after private/runtime authorization:

```powershell
$s4Candidate = (git rev-parse HEAD).Trim()
$s4Project = 'sis-s4-03b-' + $s4Candidate.Substring(0,7)
$s4PrivateEnv = Read-Host 'Absolute path to confirmed private env file'
docker info --format '{{.OSType}}'
docker ps -a --filter "label=com.docker.compose.project=$s4Project"
docker volume ls --filter "name=${s4Project}_candidate_postgres"
Get-NetTCPConnection -State Listen | Where-Object LocalPort -in 18080,15432
# STOP on ANY existing project/container/volume, occupied port, wrong SHA,
# invalid private input, missing resource authorization or unexpected migration.
docker compose -p $s4Project --env-file $s4PrivateEnv config --quiet
docker compose -p $s4Project --env-file $s4PrivateEnv up --build --wait --wait-timeout 180 -d
docker compose -p $s4Project --env-file $s4PrivateEnv ps
curl.exe --fail http://127.0.0.1:18080/healthz
curl.exe --fail http://127.0.0.1:18080/api/health
curl.exe -i http://127.0.0.1:18080/api/v1/enrollments
# Expected anonymous business-route status: 401. Never print real bearer tokens.
docker compose -p $s4Project --env-file $s4PrivateEnv restart backend
# Record process/DB health separately; measure proxy recovery after restart.
docker compose -p $s4Project --env-file $s4PrivateEnv up -d --no-deps --force-recreate backend
# Record old/new backend address privately; verify GET recovery without restarting frontend.
docker compose -p $s4Project --env-file $s4PrivateEnv stop
docker compose -p $s4Project --env-file $s4PrivateEnv up --wait --wait-timeout 180 -d
# Read back the same approved synthetic record ID using the same retained volume.
docker compose -p $s4Project --env-file $s4PrivateEnv stop
```

Private env requires POSTGRES_DB=sis_candidate, POSTGRES_USER=sis_local,
POSTGRES_PORT=15432, SIS_HTTP_PORT=18080, a unique private POSTGRES_PASSWORD,
two further different passwords SIS_APP_RUNTIME_PASSWORD and SIS_MIGRATION_PASSWORD
([two-account boundary](S4-04_Database_Accounts.md); new volumes only) and
SIS_AUTH_JWT_SECRET_BASE64 encoding >=32 random bytes. Keep it outside Git/build
contexts with operator-only access. Never upload resolved config/inspect/env.
Privately verify a wrong password fails TCP psql on this fresh cluster and the
correct password succeeds; restore no credentials because none may be overwritten.
Use only confirmed scratch inputs; suppress passwords and environment in output.
Record versions, exact SHA, image IDs/digests, migration/checksum output, health
transitions, headers/413 behavior, anonymous denial, exit codes, recovery time
and persistence evidence. Account provisioning/authenticated-record acceptance
remain blocked on S4-04 approval. No down -v, clean/repair, reseed or destructive
recovery. Stop and retain resources/logs privately on any unexpected result.
