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

PostgreSQL health uses authenticated loopback TCP SQL SELECT1, not only pg_isready.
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

Use an installed Python3 interpreter; on this machine the explicit python3.13.exe
launcher was identified. The Windows build verifier also requires an installed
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

### Observed S4-03-A validation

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

