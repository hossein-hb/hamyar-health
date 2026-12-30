# Phase 0 — Stage B: Test Environment Readiness Audit

---

> **Later status note (2026-12-29; added during Commit E):** This is a historical report written on 2026-12-22. Its working-tree state, findings and test results describe that earlier snapshot and were not rewritten. Current verified state:
>
> - Local commits on `main` are Commit A `3f64e8e` (self-hosted Jitsi components, disabled by default), Commit C `27c025f` (weekly weekday fix), Commit B `a692401` (guarded booking-room integration and V46) and Commit D `02c2967` (PostgreSQL test infrastructure). Nothing was pushed.
> - Phase 1 JaaS remains in place. Existing JaaS regression tests passed in the Commit B run. A live JaaS tenant and an end-to-end production call were not verified.
> - Phase 2 Shared Fallback Link remains implemented as a manual fallback, not automatic failover.
> - Phase 3 source-level work and automated tests are committed. `hamyar.jitsi.enabled=${HAMYAR_JITSI_ENABLED:false}` by default, so JaaS is the active runtime path. No frontend provider selection was added. Real two-browser calling, media quality, production deployment and external network access were not verified.
> - Phase 4 (centralized provider selection, automatic failover and controlled reconnection) is not implemented.
> - Migration risk: `V43__jaas_doctor_call_start.sql` is still untracked and out of order relative to committed V44 and V45. The full default Flyway chain is not considered safe while V43 is unresolved. V46 is committed and was tested with the chain excluding V43. The exact V44→V46 upgrade path still has no permanent automated regression test.
> - Verified runs: Commit A focused tests 102 passed; Commit C isolated test 1 passed and complete test class 10 passed; Commit B focused plus regression run 313 passed; Commit D combined run passed 120 tests (72 tests in the seven Commit D classes plus 48 regression tests). The full backend and frontend suites were not run in these commit stages.

**Project:** Hamyar Health — Multi-Provider Video Calling
**Audit date:** 2026-12-22
**Scope:** Stage B only — read-only test-environment readiness audit. No tests, builds, application startup, migrations, database connections, Docker changes, package installs, or external requests.
**Mode:** Strictly read-only. No source, configuration, environment, or Git files were modified. Only this Stage B report file was created.

**Labels**

| Label | Meaning |
|---|---|
| `VERIFIED` | Observed directly from repository files, configuration, test source, or safe read-only command output. |
| `PARTIALLY VERIFIED` | Some required pieces are present and verified, but one or more conditions are missing, unverified, or not executed. |
| `NOT VERIFIED` | Could not be established from available evidence or is absent. |
| `BLOCKED` | Required environment, credentials, or external service is missing or prohibited, so the capability cannot be evaluated/run now. |

---

## 1. Audit Date and Repository Baseline

| Item | Verified value | Label |
|---|---|---|
| Audit date | 2026-12-22 | `VERIFIED` |
| Repository root | `/run/media/hossein_hb/F1/programing/software_analysis_and_design/hamyar-health` | `VERIFIED` |
| Current branch | `main` | `VERIFIED` |
| HEAD | `11eba3e1a14950e810b93d3604988e3271030eeb` | `VERIFIED` |
| HEAD subject | `feat(financial): implement commission policy management` | `VERIFIED` |
| `main` | `11eba3e1a14950e810b93d3604988e3271030eeb` (matches expected baseline) | `VERIFIED` |
| `origin/main` | `11eba3e1a14950e810b93d3604988e3271030eeb` (matches `main`) | `VERIFIED` |
| Tracking line | `## main...origin/main` | `VERIFIED` |
| Feature branch (for reference) | `feat/jaas-01-doctor-call-start` at `4ad5133bd9baac59b78ba3574aa6461703cc3b0f`; 5 behind / 2 ahead of `main` | `VERIFIED` |
| Existing stashes | 4 (`stash@{0}`–`stash@{3}`) | `VERIFIED` |
| Existing local/remote branches | 26 local branches; no branch switch performed | `VERIFIED` |

**Baseline comparison with Stage A:** The code baseline matches Stage A (same HEAD, branch, `main`, `origin/main`, modified count, diff statistics, stashes, and feature-branch position). The only difference is the untracked count: Stage A snapshot had 14 untracked files before its report; Stage B snapshot has **15 untracked files** because `PHASE-0-STAGE-A-GIT-DISPOSITION-REPORT.md` now exists as an untracked file. No repository reconciliation was attempted. `VERIFIED`.

---

## 2. Working-Tree Changes Detected During Baseline Verification

| Check | Result | Label |
|---|---|---|
| Modified tracked files | **31** | `VERIFIED` |
| Untracked files (before this Stage B report) | **15** | `VERIFIED` |
| Staged files | **0** | `VERIFIED` |
| Unstaged diff | `31 files changed, 1321 insertions(+), 139 deletions(-)` | `VERIFIED` |
| Untracked files present | `Architecture.md`, `Progress.md`, `Testing-Strategy.md`, `backend/docs/PRD.md`, `backend/docs/backend-architecture/17-video-provider-architecture.md`, `backend/docs/project_instructions.md`, `docs/features/jaas-deployment.md`, `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql`, `frontend/src/features/appointments/JaasMeeting.tsx`, `frontend/src/features/appointments/JaasMeeting.test.tsx`, `frontend/src/services/jitsiExternalApi.ts`, `PHASE-0-AUDIT-EVIDENCE.md`, `PHASE-0-FINAL-READINESS-REPORT.md`, `PHASE-0-STAGE-A-GIT-DISPOSITION-REPORT.md`, `PHASE-1-JAAS-AUDIT-REPORT.md` | `VERIFIED` |
| Git state changes made during Stage B | None | `VERIFIED` |

The working tree includes uncommitted test changes (`SessionServiceTest.java`, `SessionControllerTest.java`, `JaasAttendanceEndToEndAcceptanceTest.java`, `JaasRoomServiceTest.java`, frontend tests) and untracked frontend test/source files. `VERIFIED`. Stage A recorded a known contract mismatch in `SessionServiceTest.readingInsideTheWindowStartsTheSession` and a saved Surefire error; that saved report was not rerun in Stage B. `PARTIALLY VERIFIED` / `REPORTED`.

---

## 3. PostgreSQL and Docker Availability

### 3.1 Local tools and runtime availability

| Item | Safe command result | Label |
|---|---|---|
| Docker CLI | `/usr/bin/docker` | `VERIFIED` |
| Docker Engine | client `29.9.3`, server `29.9.3` (daemon reachable) | `VERIFIED` |
| Docker Compose | `Docker Compose version v5.7.0` | `VERIFIED` |
| `psql` client | `/usr/bin/psql`, `psql (PostgreSQL) 18.7` | `VERIFIED` |
| `pg_isready` | `/usr/bin/pg_isready` | `VERIFIED` |
| Local PostgreSQL server binary | `/usr/lib/postgresql/18/bin/postgres` (PostgreSQL 18); `postgres`, `pg_ctl`, `initdb` are not on `PATH` | `VERIFIED` |
| Java | OpenJDK 25 (`java 25.0.4.1`) | `VERIFIED` |
| Maven | `/usr/bin/mvn`; backend also contains `mvnw` wrapper according to repository layout | `VERIFIED` |
| Node / npm | Node `v22.22.1`, npm `9.2.0` | `VERIFIED` |
| PostgreSQL 16 image in Docker | `postgres:16-alpine` present locally (420 MB) | `VERIFIED` |
| Testcontainers version | `1.21.4` pinned in `backend/pom.xml` (`postgresql`, `testcontainers`, `junit-jupiter` dependencies) | `VERIFIED` |

No tool version command ran tests, builds, or application startup. All are read-only checks. `VERIFIED`.

### 3.2 Existing Docker containers (read-only inspection)

| Container | Image | State / ports | Relevance to tests | Label |
|---|---|---|---|---|
| `hamyar-hibernate-db-1` | `postgres:16-alpine` | Up/healthy; `5432/tcp` inside container, **no host port mapping** shown | Application stack database (`compose.yaml`, service `db`), persistent named volume `postgres_data`; not an isolated disposable test DB | `VERIFIED` |
| `hamyar-presentation-db-1` | `postgres:16-alpine` | Up/healthy; `5432/tcp` inside container, no host port mapping | Presentation stack database; not a test DB | `VERIFIED` |
| `hamyar-pg16-validation` | `postgres:16-alpine` | `Exited (0)` 10 days ago; no ports | Stopped container from earlier work; not running and not configured as test environment | `VERIFIED` |
| Other app containers | backend/frontend/redis/mailpit/cloudflared | Running | Live app stack; not test infrastructure | `VERIFIED` |

No containers were started, stopped, created, removed, or inspected for environment values. `VERIFIED`.

### 3.3 Existing isolated disposable test configuration

| Check | Finding | Label |
|---|---|---|
| Root `compose.yaml` | Defines `hamyar-hibernate` stack only: `db` (`postgres:16-alpine`, `POSTGRES_DB: hamyar`, `postgres_data` volume, healthcheck, **no `ports:` mapping**), Redis, Mailpit, backend, frontend, cloudflared. It is a development/app stack, not a test stack. | `VERIFIED` |
| Additional compose files | `infra/jitsi/docker-compose.yaml` (self-hosted Jitsi stack; separate, Phase 3 scope) only. No test-specific compose file found. | `VERIFIED` |
| Dedicated disposable PostgreSQL test container | None running or configured in repository; only stopped `hamyar-pg16-validation` exists. | `VERIFIED` |
| Test database environment variables | All absent from the current process environment (presence checked by name only; values not read or printed). | `VERIFIED` |
| `HAMYAR_PG_TEST_URL` | **ABSENT** | `VERIFIED` |
| `HAMYAR_PG_TEST_USERNAME` | **ABSENT** | `VERIFIED` |
| `HAMYAR_PG_TEST_PASSWORD` | **ABSENT** | `VERIFIED` |
| `HAMYAR_PG_TEST_ADMIN_USERNAME` | **ABSENT** | `VERIFIED` |
| `HAMYAR_PG_TEST_ADMIN_PASSWORD` | **ABSENT** | `VERIFIED` |

`compose.yaml` environment variable names include `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, and `SPRING_DATASOURCE_*`; it does **not** define `HAMYAR_PG_TEST_*` variables. `VERIFIED`.

---

## 4. Database Test Configuration Readiness

### 4.1 Default backend test profile

`backend/src/test/resources/application.properties`:

- `spring.jpa.hibernate.ddl-auto=create-drop` — schema is generated from JPA entities for H2 tests. `VERIFIED`.
- `spring.flyway.enabled=false` — Flyway migrations do not run in default H2 tests. `VERIFIED`.
- `spring.datasource.hikari.maximum-pool-size=5` — small pool for shared cached contexts. `VERIFIED`.
- Test-only JWT signing key and auth/CORS/time-zone settings are present as test profile properties; no production secret is required. Value not printed. `VERIFIED`.
- H2 dependency (`com.h2database:h2`) is present in `backend/pom.xml`; PostgreSQL JDBC driver is runtime dependency. `VERIFIED`.

Default tests therefore use in-memory H2 and do not require `HAMYAR_PG_TEST_URL` or the running app PostgreSQL containers. `VERIFIED`.

### 4.2 PostgreSQL-gated test configuration

- **17 test classes** are gated by `@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")` under `backend/src/test/java`. `VERIFIED` from file search.
- These classes call `@DynamicPropertySource` to set `spring.datasource.url` from `System.getenv("HAMYAR_PG_TEST_URL")`, username from `HAMYAR_PG_TEST_USERNAME` (default `postgres` in most classes), password from `HAMYAR_PG_TEST_PASSWORD` (default empty in most classes), and driver `org.postgresql.Driver`. `VERIFIED`.
- Migration-upgrade classes additionally require:
  - `RefundMigrationUpgradePostgresIntegrationTest`: `HAMYAR_PG_TEST_URL`, `HAMYAR_PG_TEST_USERNAME`, `HAMYAR_PG_TEST_PASSWORD`, `HAMYAR_PG_TEST_ADMIN_USERNAME`, `HAMYAR_PG_TEST_ADMIN_PASSWORD`; it connects to maintenance database `/postgres`, runs `CREATE DATABASE` with a random `hamyar_refund_v32_<uuid>` name, runs Flyway, seeds data, and drops the database in `@AfterAll`/failure paths. `VERIFIED`.
  - `CommissionPolicyMigrationUpgradePostgresIntegrationTest`: same five variables; creates `hamyar_commission_v33_<uuid>`, runs Flyway target V33 then latest, and drops the database with `DROP DATABASE ... WITH (FORCE)` in `finally`. `VERIFIED`.
  - Both migration tests therefore need PostgreSQL role privileges to create/drop databases; without admin credentials they fail at setup. `VERIFIED` from `requiredEnvironment(...)` and SQL.
- Other PostgreSQL-gated classes (for example `FinancialPostgresConcurrencyIntegrationTest`, `AppointmentDetailPostgresIntegrationTest`, `AppointmentExpiryPostgresIntegrationTest`, `JaasAttendanceEndToEndAcceptanceTest`, `AttendanceReportPostgresIntegrationTest`, `JaasWebhookPostgresTransactionTest`, and others) target the single `HAMYAR_PG_TEST_URL` database directly and use `spring.flyway.enabled=true` + `spring.jpa.hibernate.ddl-auto=validate` where configured. `VERIFIED`.

**Readiness conclusion:** PostgreSQL integration test code exists and is well structured, but it is **BLOCKED** in the current process environment because all five `HAMYAR_PG_TEST_*` variables are absent and there is no running host-reachable disposable test database. `VERIFIED` (absence) / `BLOCKED` (execution).

### 4.3 Testcontainers usage

- Only `backend/src/test/java/ir/ArkByte/hamyar/auth/AuthLifecycleIntegrationTest.java` uses Testcontainers:
  - `@Testcontainers(disabledWithoutDocker = true)`
  - `PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))` and `GenericContainer<>(DockerImageName.parse("redis:7-alpine"))`
  - Dynamic properties point Spring at container URLs/ports and enable Flyway + `ddl-auto=validate`. `VERIFIED`.
- Docker is available and `postgres:16-alpine` image exists locally. `VERIFIED`.
- No other test class uses Testcontainers; JaaS/PostgreSQL tests rely on `HAMYAR_PG_TEST_URL`, not Testcontainers. `VERIFIED`.
- Testcontainers can provide strong per-run container isolation for `AuthLifecycleIntegrationTest`, but it does not currently provide isolated PostgreSQL for the 17 video/JaaS/other PG-gated tests. `VERIFIED`.

---

## 5. Test Isolation and Safety Findings

### 5.1 How isolation currently works

| Area | Evidence | Assessment | Label |
|---|---|---|---|
| Default H2 tests | `backend/src/test/resources/application.properties`: H2 in-memory, `create-drop`, Flyway disabled; 134 backend test files total, most using `@DataJpaTest`/`@WebMvcTest`/Mockito | Reasonable default isolation from external databases; no persistent state. | `VERIFIED` |
| `AttendanceReportPostgresIntegrationTest` | `@DataJpaTest` with `@AutoConfigureTestDatabase(NONE)`, Flyway true/validate; Javadoc says class runs only when `HAMYAR_PG_TEST_URL` names a PostgreSQL database and "The database must be a disposable one: every test runs in a transaction that rolls back, but Flyway keeps its schema in place." | Test data rolls back per test, but Flyway **mutates the target database schema** and leaves it. Requires disposable DB. | `VERIFIED` |
| `JaasAttendanceEndToEndAcceptanceTest` | `@SpringBootTest` + MockMvc, `@Transactional(propagation = NOT_SUPPORTED)`, Flyway true/validate, PostgreSQL-gated; unique fixture suffix `fixtureNumber + "-" + UUID`; `@AfterEach` uses `JdbcTemplate` deletes limited to that doctor's rows. Cleanup **returns early if `appointment_cancellations` rows exist**, leaving that test fixture and related rows in the database. | Does not isolate into a fresh database; cleanup is partial by design for cancellation cases, so test database can accumulate rows across runs. Requires disposable DB. | `VERIFIED` |
| `JaasWebhookPostgresTransactionTest` | `@DataJpaTest` (`@AutoConfigureTestDatabase(NONE)`), Flyway true/validate, `@Transactional(NOT_SUPPORTED)`, PostgreSQL-gated; `@AfterEach` deletes its own doctor/specialty/appointments/sessions/connections/events. Cleanup also **returns early when `appointment_cancellations` exists** (same pattern); Javadoc says each test deletes only its own fixtures to preserve immutable commission-policy history/audit refs. | Uses real commits and row locks; not wrapped in rollback transaction; relies on fixture cleanup and unique fixture keys. Test data can persist when cleanup returns early or on failure. Requires disposable DB. | `VERIFIED` |
| `RefundMigrationUpgradePostgresIntegrationTest` | Creates a fresh database with random name on the server identified by `HAMYAR_PG_TEST_URL`; runs Flyway ~V32→current; drops database after run/failure. | Strong isolation (separate database) but requires `CREATEDB`/admin-like privileges and writes to the PostgreSQL server's `/postgres` maintenance DB. | `VERIFIED` |
| `CommissionPolicyMigrationUpgradePostgresIntegrationTest` | Same disposable database approach with random `hamyar_commission_v33_<uuid>` name; drops with `WITH (FORCE)`. | Strong isolation but requires admin credentials and server-level create/drop privileges. | `VERIFIED` |
| `AuthLifecycleIntegrationTest` | Testcontainers starts disposable `postgres:16-alpine` and `redis:7-alpine` containers; `@ActiveProfiles("test")`; not gated by `HAMYAR_PG_TEST_URL`; only `disabledWithoutDocker = true`. | Best isolation in repo; depends on Docker and image availability. Full `./mvnw test` with Docker running may start containers. | `VERIFIED` |

### 5.2 Can tests accidentally target a non-test database?

**Yes, there is no test-database name or host safety guard.** `VERIFIED` from test source:

- The only gating expression is `matches = "jdbc:postgresql:.*"`, which accepts **any** PostgreSQL JDBC URL (development, staging, production). `VERIFIED`.
- No check was found for database name containing `test`, host restriction, schema isolation, or a fail-fast disposable-database assertion. `VERIFIED`.
- If a developer sets `HAMYAR_PG_TEST_URL` to a real/database URL, PostgreSQL-gated tests can:
  - run Flyway migrations and validate schema (`spring.flyway.enabled=true`, `ddl-auto=validate`),
  - insert/delete test fixture rows (`JdbcTemplate` deletes and entity repositories),
  - run migration tests that connect to `/postgres`, `CREATE DATABASE`, and `DROP DATABASE ... WITH (FORCE)` with admin credentials.
  `VERIFIED` from SQL/test code.
- The existing root compose DB containers are not host-port-published, which reduces accidental host connection risk, but they are also app databases and must not be used as test targets. `VERIFIED` (no host port) / `INFERRED` (reduced risk).
- `HamyarApplication.main` calls `Dotenv.configure().ignoreIfMissing().load()` and copies `.env` entries into system properties at application startup; tests do not call `HamyarApplication.main` (search found no test reference), so the test JVM gets DB settings from process environment/`@DynamicPropertySource`, not by loading `.env` through `Dotenv`. `VERIFIED`. (Ignored `.env` files exist in the repo workspace but were not read in Stage B.)

### 5.3 Shared state and parallel execution

- `backend/pom.xml` contains no Maven Surefire/Failsafe parallel/fork configuration (no `maven-surefire-plugin` configuration, no `parallel`, `forkCount`, `reuseForks` entries) and `backend/src/test` has no `junit-platform.properties`. JUnit 5 default method/class execution is sequential. `VERIFIED`.
- All non-migration PostgreSQL-gated tests read the same `HAMYAR_PG_TEST_URL` database. They share schema (`Flyway`) and test data space; sequential execution is assumed. If an external runner enables parallel JUnit execution or runs test classes concurrently against the same URL, shared-state conflicts and lock contention are possible. `INFERRED` from configuration/source; not observed.
- `JaasWebhookPostgresTransactionTest` and `JaasAttendanceEndToEndAcceptanceTest` use committed transactions (`NOT_SUPPORTED`) and explicit cleanup, so their rows can be visible to other tests if run concurrently or if cleanup fails. `VERIFIED` source / `INFERRED` concurrency risk.
- H2 tests use in-memory databases (unique names or Spring context defaults) and are isolated per process/class; no shared external state. `VERIFIED` (default test configuration).
- `AuthLifecycleIntegrationTest` is not gated by `HAMYAR_PG_TEST_URL` and runs whenever Docker is available; its containers are isolated per test class context. `VERIFIED`.

### 5.4 Summary of isolation/safety findings

| Finding | Detail | Label |
|---|---|---|
| Default H2 isolation | Good; in-memory, schema from entities, Flyway disabled | `VERIFIED` |
| PostgreSQL test DB isolation | No dedicated disposable test DB available; tests require one and mutate schema/data | `BLOCKED` |
| Accidental non-test DB targeting | No URL safety guard beyond `jdbc:postgresql:.*`; migration tests can create/drop databases | `VERIFIED` risk |
| Cleanup completeness | E2E/webhook PG tests return early on cancellation fixtures; persistent rows possible | `VERIFIED` |
| Parallel safety | Sequential by default; shared PG URL and non-rollback tests assume no parallel execution | `PARTIALLY VERIFIED` |
| Migration upgrade tests | Good per-test random DB isolation, but require admin create/drop credentials | `VERIFIED` (code) / `BLOCKED` (missing env) |

---

## 6. JaaS Configuration Readiness

### 6.1 Required JaaS variable names and process-environment presence

Application properties (`backend/src/main/resources/application.properties`) map these JaaS settings from environment variables; `compose.yaml` passes the same names to the backend service (no values printed): `VERIFIED`.

| Environment variable | Purpose (from property mapping) | Current process environment | Label |
|---|---|---|---|
| `JAAS_ENABLED` | Enables JaaS token signing/session integration (`hamyar.jaas.enabled`) | **ABSENT** | `VERIFIED` |
| `JAAS_APP_ID` | JaaS App ID (`hamyar.jaas.app-id`) | **ABSENT** | `VERIFIED` |
| `JAAS_API_KEY_ID` | JaaS API key ID / `kid` (`hamyar.jaas.api-key-id`) | **ABSENT** | `VERIFIED` |
| `JAAS_PRIVATE_KEY` | PKCS#8 RSA private key PEM (`hamyar.jaas.private-key`) | **ABSENT** | `VERIFIED` |
| `JAAS_JWT_TTL_SECONDS` | Token TTL (`hamyar.jaas.jwt-ttl-seconds`; default 3600) | **ABSENT** | `VERIFIED` |
| `JAAS_DOMAIN` | JaaS host (`hamyar.jaas.domain`; default `8x8.vc`) | **ABSENT** | `VERIFIED` |
| `JAAS_WEBHOOK_SECRET` | Webhook HMAC secret (`hamyar.jaas.webhook-secret`) | **ABSENT** | `VERIFIED` |
| `JAAS_WEBHOOK_TIMESTAMP_TOLERANCE_SECONDS` | Webhook timestamp tolerance | **ABSENT** | `VERIFIED` |
| `JAAS_WEBHOOK_MAX_ATTEMPTS` | Webhook max attempts | **ABSENT** | `VERIFIED` |
| `JAAS_WEBHOOK_CLAIM_LEASE_SECONDS` | Webhook claim lease | **ABSENT** | `VERIFIED` |
| `JAAS_WEBHOOK_RETRY_BASE_SECONDS` | Webhook retry backoff base | **ABSENT** | `VERIFIED` |
| `JAAS_WEBHOOK_BATCH_SIZE` | Webhook batch size | **ABSENT** | `VERIFIED` |

Local ignored files `.env` and `backend/.env` exist in the workspace (presence only verified; **contents not read, values not printed**). Their JaaS values are unknown to this Stage B audit. `VERIFIED` (presence) / `UNKNOWN` (contents; deliberately not inspected). `.env.example` exists and lists placeholder names. `VERIFIED`.

### 6.2 Test profile and safe mocked configuration

| Test component | Evidence | Readiness | Label |
|---|---|---|---|
| `JaasProperties` unit setup | `JaasProperties` is a simple configuration-properties class; tests instantiate it directly and set test values (App ID/API key/private key/webhook secret/TTLs) as needed. | No external config required for unit tests | `VERIFIED` |
| Test signing key | `backend/src/test/java/ir/ArkByte/hamyar/support/TestJaasKeys.java` generates a throw-away 2048-bit RSA key pair once per test JVM; PEM/single-line PEM are generated in memory. Comment says no real JaaS credential reaches test sources. | Safe, no real key needed | `VERIFIED` |
| `JaasTokenIssuerTest` | Uses `TestJaasKeys` and manually built `JaasProperties`; 16 `@Test` methods. | Unit-testable offline | `VERIFIED` |
| `JaasSignatureVerifierTest` | Instantiates verifier with `JaasProperties` and a test-only secret constant, fixed `Clock`, local HMAC computation; 15 `@Test` methods. Does not contact JaaS. | Unit-testable offline | `VERIFIED` |
| `JaasRoomServiceTest` | Unit tests for room URL/rotation behavior; no Spring/DB requirement visible. | Unit-testable offline | `VERIFIED` |
| `JaasWebhookProcessingSchedulerTest` | `@ExtendWith(MockitoExtension.class)`; mocks repository/claim/processor/properties; fixed clock; 5 tests. | Unit-testable offline | `VERIFIED` |
| JaaS H2 repository tests | `JaasWebhookIntakeServiceTest`, `JaasWebhookProcessingTest`, `JaasWebhookProcessingStateServiceTest`, `JaasRoomBindingHandlerTest`, `JaasParticipantConnectionTest`, `JaasParticipantIdentityTest`, `JaasAttendanceServiceTest`, `JaasConnectionDurationServiceTest` are `@DataJpaTest` (H2 default) or mock-based; H2 schema from entities, Flyway disabled. | Mock/H2 integration-testable offline without PostgreSQL | `VERIFIED` |
| Controller web slice tests | `JaasWebhookControllerTest` is `@WebMvcTest(JaasWebhookController.class)` with real `JaasSignatureVerifier`, mocked `JaasProperties` and mocked `JaasWebhookIntakeService`; computes HMAC locally; asserts CSRF exemption/auth/status behavior. No external JaaS. | Mock-based integration-testable offline | `VERIFIED` |
| PostgreSQL-gated JaaS tests | `JaasAttendanceEndToEndAcceptanceTest` sets test values via `@SpringBootTest` properties (`hamyar.jaas.enabled=true`, test App ID/API key ID, test webhook secret, `TestJaasKeys` private key) and `JaasProperties` dynamic property; but requires `HAMYAR_PG_TEST_URL` for PostgreSQL. | Database-backed integration blocked by missing PG env | `BLOCKED` |

**No real JaaS tenant is required for unit, H2, or controller tests.** `VERIFIED`. No JaaS variable is present in the current process environment, so the working-tree backend tests do not see real tenant credentials from the environment; test profiles supply safe test-only values. `VERIFIED`.

---

## 7. Webhook Test Readiness

| Test class | What it covers | External JaaS needed? | PostgreSQL needed? | Readiness label |
|---|---|---|---|---|
| `JaasSignatureVerifierTest` | HMAC-SHA256 `t=...,v1=...` parsing, tolerance, wrong secret/tampered body, missing header/scheme refusal | No — local secret and fixed clock | No — pure unit test | `VERIFIED` |
| `JaasWebhookControllerTest` | `POST /webhooks/jaas` HTTP contract, real signature verifier, mocked intake/properties, status codes, CSRF exemption, auth requirements | No — local HMAC and MockMvc | No — `@WebMvcTest` | `VERIFIED` |
| `JaasWebhookIntakeServiceTest` | Idempotent inbox storage, duplicate handling, concurrent duplicates | No | No — `@DataJpaTest` default H2 | `VERIFIED` |
| `JaasWebhookProcessingTest` | Claim/processing lifecycle, retries, ordering, concurrency, abandoned claim recovery | No | No — H2 (`@DataJpaTest`, `NOT_SUPPORTED`) | `VERIFIED` |
| `JaasWebhookProcessingSchedulerTest` | Scheduler poll loop, recovery-first, per-event failure isolation | No | No — Mockito unit test | `VERIFIED` |
| `JaasWebhookProcessingStateServiceTest` | Processing-state counts and room/session attribution | No | No — H2 `@DataJpaTest` | `VERIFIED` |
| `JaasRoomBindingHandlerTest` | Binding events to virtual sessions, app/room validation, concurrency, ambiguous rooms | No | No — H2 `@DataJpaTest` | `VERIFIED` |
| `JaasParticipantIdentityTest` / `JaasParticipantConnectionTest` | Participant identity resolution and connection edge handling | No | No — H2 `@DataJpaTest` | `VERIFIED` |
| `JaasWebhookPostgresTransactionTest` | Transaction consistency of webhook attempt, connection+PROCESSED atomicity, rollback, row locking, claim races | No external JaaS (constructs events/handlers directly) | **Yes** — `@EnabledIfEnvironmentVariable(HAMYAR_PG_TEST_URL)`, Flyway true/validate, `@AutoConfigureTestDatabase(NONE)` | `BLOCKED` (PG env absent) |
| `JaasAttendanceEndToEndAcceptanceTest` | Full Spring context + MockMvc + real HMAC webhook intake/processing + attendance report on real PostgreSQL with Flyway | No external JaaS (signed locally with test secret and `TestJaasKeys`) | **Yes** — PG-gated | `BLOCKED` (PG env absent) |
| `AttendanceReportPostgresIntegrationTest` | Report queries and webhook processing state on PostgreSQL with Flyway schema | No | **Yes** — PG-gated | `BLOCKED` (PG env absent) |

**Key distinction:**

- **Local HMAC/webhook tests can run without JaaS connectivity** using test-only secrets and generated test keys. `VERIFIED` from test code.
- **PostgreSQL-backed webhook integration tests require `HAMYAR_PG_TEST_URL` and a disposable database**; they also run real Flyway schema and write/delete fixture rows. `VERIFIED` / `BLOCKED`.
- **Live webhook delivery from JaaS** is only needed to verify real JaaS signing/retries and would additionally require a real `JAAS_WEBHOOK_SECRET` and a publicly reachable endpoint (or tunnel); that is not present/configured in the process environment and no external request was made. `BLOCKED` / `UNKNOWN` (ignored `.env` not read).

---

## 8. Browser / Frontend Test Infrastructure

| Item | Evidence | Finding | Label |
|---|---|---|---|
| Test framework | `frontend/package.json`: `"test": "vitest run"`, devDependencies `vitest ^2.1.9`, `@testing-library/react ^16.3.3`, `happy-dom ^21.0.4`, `vite ^5.4.11`, `@vitejs/plugin-react`; also `type-check` script `tsc --noEmit` | Vitest is configured | `VERIFIED` |
| Test environment | `frontend/vite.config.js` test block: `globals: true`, `environment: 'happy-dom'`, `setupFiles: ['./src/test/setup.ts']` | DOM emulation (happy-dom), not a real browser | `VERIFIED` |
| Setup file | `frontend/src/test/setup.ts` polyfills `localStorage`/`window.localStorage` with an in-memory `MockStorage` | Unit/DOM test support only; no browser or media infra | `VERIFIED` |
| Test file count | 39 `*.test.ts*` files under `frontend/src` | Unit/component tests exist | `VERIFIED` |
| Dependencies installed | `frontend/node_modules` exists and `frontend/package-lock.json` exists | Existing install present; Stage B did not run npm | `VERIFIED` |
| Browser automation tools | No `playwright`, `cypress`, `puppeteer`, `selenium`, `webdriver`, `nightwatch`, or `testcafe` in `frontend/package.json`; no `playwright.config.*`/`cypress.config.*`; no e2e directories found; no CI configuration files at top levels | **No browser-based testing infrastructure exists** | `NOT VERIFIED` / absent |
| Jitsi IFrame mocking | `JaasMeeting.test.tsx` mocks `../../services/jitsiExternalApi` with a local `FakeJitsiMeetExternalAPI` (records instances, listeners, dispose, calls `onload`, supports `readyToClose`); `AppointmentDetailPage.test.tsx` also mocks `jitsiExternalApi` and `apiClient` and asserts fake IFrame construction/token/dispose, not real Jitsi API | Jitsi integration is mocked in frontend tests | `VERIFIED` |
| Real Jitsi script loader tests | `jitsiExternalApi.ts` builds HTTPS script URL and injects script; no tests load the real external script; tests mock the loader module | No external network test | `VERIFIED` |
| Two-browser-session testing | No browser automation, no multi-client harness, no ICE/media test infrastructure; all frontend tests are single-process happy-dom/Vitest | Not supported currently | `NOT VERIFIED` |
| Microphone/camera testing | No JaaS test requests camera/mic; only assistant tests stub `navigator.mediaDevices`/`getUserMedia` in happy-dom (`AssistantFallback.test.tsx`, `AssistantPage.test.tsx`). Real media capture needs a real browser, secure context (HTTPS or localhost), camera/mic permission, and possibly manual setup. | Requires additional browser/manual infrastructure; not present | `NOT VERIFIED` / `BLOCKED` |
| Backend live/browser acceptance | `JaasAttendanceEndToEndAcceptanceTest` is MockMvc/HTTP-slice + PostgreSQL, not a browser; token issuance/verification tested with generated keys | No real browser end-to-end test exists | `VERIFIED` |

No frontend commands, installs, or test runs were executed in Stage B. `VERIFIED`.

---

## 9. Live JaaS E2E Prerequisites

| Prerequisite | Current state | Label |
|---|---|---|
| Real JaaS test tenant | No JaaS variables present in process environment; ignored `.env`/`backend/.env` exist but were not read (contents unknown). A valid non-production tenant is not established. | `BLOCKED` / `UNKNOWN` |
| App ID, API key ID, PKCS#8 private key | Process env absent for `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY`; test code uses generated `TestJaasKeys` and hardcoded test identifiers, which cannot work against a real 8x8 tenant. | `BLOCKED` |
| Webhook signing secret + publicly reachable webhook endpoint | `JAAS_WEBHOOK_SECRET` absent from process env; no public tunnel/endpoint config verified in repo for tests (root compose has `cloudflared` for the app stack, not a test setup). | `BLOCKED` |
| Browser automation for joining room | No Playwright/Cypress/Puppeteer/Selenium and no E2E test harness. | `BLOCKED` |
| Secure browser context | `docs/features/jaas-deployment.md` states browsers require a secure context (HTTPS) for camera/mic and the 8x8 IFrame; frontend `jitsiExternalApi.ts` loads `https://<domain>/<appId>/external_api.js`. Local Vite dev server uses HTTP on port 5173; HTTPS/local secure setup is not configured in test infrastructure. | `NOT VERIFIED` / `BLOCKED` |
| Two participants with media | No two-browser/media test; requires two browser sessions, camera/mic permissions/devices, network access to JaaS, and a real token/room. | `BLOCKED` |
| Live JaaS API calls | Prohibited in Stage B; none made. | `VERIFIED` (no calls) |

**Live JaaS E2E readiness: `BLOCKED`.** Existing tests deliberately replace the external JaaS side (generated RSA keys, local HMAC signatures, mocked IFrame API). A live E2E test requires owner-provided test tenant credentials, webhook endpoint/secret if live webhook delivery is required, browser automation or manual browser setup, HTTPS/secure context, and explicit authorization for external calls.

---

## 10. Missing Environment Prerequisites

### 10.1 For PostgreSQL-backed tests

1. `HAMYAR_PG_TEST_URL` — a PostgreSQL JDBC URL pointing to an **isolated disposable test database** (not `hamyar-hibernate-db-1` or `hamyar-presentation-db-1`). `VERIFIED` missing.
2. `HAMYAR_PG_TEST_USERNAME` and `HAMYAR_PG_TEST_PASSWORD` — credentials for that disposable database. `VERIFIED` missing.
3. `HAMYAR_PG_TEST_ADMIN_USERNAME` and `HAMYAR_PG_TEST_ADMIN_PASSWORD` — credentials allowed to connect to the server's `/postgres` maintenance database and create/drop databases for `RefundMigrationUpgradePostgresIntegrationTest` and `CommissionPolicyMigrationUpgradePostgresIntegrationTest`. `VERIFIED` missing.
4. A **running, host-reachable PostgreSQL test instance** (preferably PostgreSQL 16; Docker image `postgres:16-alpine` exists locally, Docker Compose and Docker Engine are available, `psql` client is installed). Existing app DB containers have no host port mapping and use persistent volumes; `hamyar-pg16-validation` is exited. No test container was created in Stage B. `VERIFIED` missing.
5. Explicit authorization to start a disposable test container/database and run PostgreSQL-gated tests in a later stage; not granted by Stage B. `BLOCKED` until provided.
6. PostgreSQL server/init setup (if not using Docker) — local PostgreSQL 18 server binary exists at `/usr/lib/postgresql/18/bin/postgres`, but `initdb`/`pg_ctl` are not on `PATH`; project tests target PostgreSQL 16 image in Docker/Testcontainers. Using a local cluster would require explicit setup/decision. `VERIFIED` availability / `PARTIALLY VERIFIED` compatibility.

### 10.2 For JaaS live E2E

1. Test-tenant `JAAS_ENABLED=true`, `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY` (PKCS#8 RSA PEM), and optionally `JAAS_DOMAIN`, `JAAS_JWT_TTL_SECONDS`. `VERIFIED` absent from process env.
2. `JAAS_WEBHOOK_SECRET` (and a reachable webhook endpoint/tunnel if real webhook deliveries are tested). `VERIFIED` absent from process env.
3. A declared non-production/test tenant and confirmation that credentials in ignored `.env`/`backend/.env` are test-safe (files not read in Stage B). `UNKNOWN`.
4. Browser test tooling (Playwright/Cypress or equivalent) or an approved manual two-browser verification plan. `NOT VERIFIED` / absent.
5. Secure context/HTTPS setup for browser IFrame and camera/mic permissions, plus actual camera/mic devices or virtual media setup. `NOT VERIFIED` / absent.
6. Explicit authorization to contact JaaS and create/join temporary rooms; Stage B did neither. `BLOCKED`.

### 10.3 Known test-baseline prerequisite

The current working tree has uncommitted changes to JaaS tests and production code (31 modified files, 15 untracked before this report), including the known `SessionServiceTest` contract mismatch recorded by Stage A/earlier audit (`readingInsideTheWindowStartsTheSession` expects old behavior while `SessionService.session` now throws 503 when JaaS is disabled). A later authorized verification stage should account for this; Stage B did not run tests or modify anything. `PARTIALLY VERIFIED` / `REPORTED`.

---

## 11. Risks and Unresolved Questions

| Risk / question | Evidence and impact | Label |
|---|---|---|
| No disposable PostgreSQL test DB is running/reachable | All 17 PG-gated classes skip without `HAMYAR_PG_TEST_URL`; migration/E2E safety is unverified. | `BLOCKED` |
| No safety guard against non-test database URL | Gate accepts any `jdbc:postgresql:.*`; pointing env at a real DB can run migrations, delete fixtures, and (for migration tests) create/drop databases. | `VERIFIED` risk |
| Migration tests require admin credentials and create/drop databases | `RefundMigrationUpgradePostgresIntegrationTest` and `CommissionPolicyMigrationUpgradePostgresIntegrationTest` call `CREATE DATABASE`/`DROP DATABASE ... WITH (FORCE)` via `/postgres`. Requires owner-provided admin credentials; missing now. | `VERIFIED` / `BLOCKED` |
| Shared PostgreSQL database across non-migration tests | Sequential JUnit default avoids parallel conflicts; no parallel config in Maven/JUnit. All PG tests use one `HAMYAR_PG_TEST_URL` schema; Flyway persists schema; E2E/webhook tests use committed transactions and cleanup. | `PARTIALLY VERIFIED` |
| Partial cleanup leaves fixtures | `JaasAttendanceEndToEndAcceptanceTest` and `JaasWebhookPostgresTransactionTest` cleanup returns early when `appointment_cancellations` exists; cancelled-appointment fixtures can remain in the test database. Unique fixture suffixes prevent key collisions but accumulate rows. | `VERIFIED` |
| H2 tests do not exercise Flyway/schema | Default test config has `spring.flyway.enabled=false` and `ddl-auto=create-drop`; migration/constraint/index behavior is only covered by PostgreSQL-gated tests, which are currently skipped. | `VERIFIED` |
| Testcontainers test (`AuthLifecycleIntegrationTest`) is not env-gated | With Docker available it can start containers when the full backend suite runs; that is a separate dependency and resource consumer. Not executed in Stage B. | `VERIFIED` |
| Working-tree test baseline is not proven green | Prior saved Surefire run recorded 1 error in `SessionServiceTest`; Stage A confirmed uncommitted test/production contract mismatch. No test was run in Stage B. | `PARTIALLY VERIFIED` |
| Ignored `.env` / `backend/.env` contents unknown | They exist but were deliberately not read. Whether they contain test-safe or production credentials, and whether `HamyarApplication.main` dotenv loading could affect a manually started backend, is unknown. Tests do not call `main`, so test JVM does not load them via Dotenv. | `UNKNOWN` |
| No browser automation or secure-context test setup | Frontend tests use happy-dom and mock Jitsi; no real IFrame script, media, two-browser session, HTTPS certificate setup, or E2E harness exists. | `NOT VERIFIED` |
| Live JaaS tenant validity/test-only status | Process env has no JaaS variables; ignored files not inspected; no external call made. Cannot confirm credentials or tenant availability. | `UNKNOWN` / `BLOCKED` |
| No CI configuration found at repository top levels | `find` found no `.github/`, `.gitlab-ci.yml`, or `Jenkinsfile`; reproducibility relies on local environment/manual commands. | `VERIFIED` (absence) |
| Parallel execution outside Maven | No JUnit parallel properties; an external runner could enable parallelism and cause shared-DB conflicts. | `INFERRED` |

---

## 12. Recommended Next Phase 0 Audit Step

1. **Owner review of this Stage B report** and explicit decision on providing a **dedicated disposable PostgreSQL 16 test environment** reachable from the host, with the required `HAMYAR_PG_TEST_*` variables (including admin credentials if migration-upgrade tests are included).
2. Confirm that no application/dev database (`hamyar-hibernate-db-1`, `hamyar-presentation-db-1`, or any non-test PostgreSQL) will be used as `HAMYAR_PG_TEST_URL`.
3. Decide whether a later approved Phase 0 stage should verify the environment read-only (for example, presence/shape checks and connection-free readiness) and/or authorize a controlled test-environment validation; Stage B did not start Stage C and does not propose implementation work.
4. For live JaaS E2E, obtain owner decision on a test tenant and credentials, webhook reachability, browser automation/manual verification method, and secure-context setup. Keep secrets only in environment/ignored local files; never print or commit them.
5. Retain the current repository state untouched until review; no cleanup, merge, cherry-pick, migration change, or code fix is authorized by this report.

---

## Readiness Matrix

| Area | Status | Evidence | Missing prerequisite |
|---|---|---|---|
| **PostgreSQL** | `PARTIALLY VERIFIED` | `psql` 18.7 client, `pg_isready`, Docker Engine `29.9.3`, Compose `v5.7.0`, `postgres:16-alpine` image present; no host-reachable disposable test DB; `HAMYAR_PG_TEST_*` absent | Disposable PostgreSQL 16 instance with host port and test credentials |
| **Docker** | `VERIFIED` | Docker CLI/server `29.9.3`, Compose `v5.7.0`, daemon reachable; app stack containers inspected read-only; Postgres 16 image available | None for Docker itself; test container not started (Stage B prohibits starting) |
| **Test database isolation** | `BLOCKED` | `compose.yaml` app DB has persistent volume/no host port; no test-specific compose; PG gate only checks `jdbc:postgresql:.*`; migration tests create/drop random DBs needing admin creds | Dedicated disposable DB URL + credentials; explicit non-test target guarantee |
| **Backend unit tests** | `PARTIALLY VERIFIED` | Test profile exists (`backend/src/test/resources/application.properties`), JUnit/Mockito/H2 setup, pure unit JaaS tests (`JaasSignatureVerifierTest`, `JaasTokenIssuerTest`, `JaasRoomServiceTest`, `JaasWebhookProcessingSchedulerTest`); not executed; working tree contains modified tests and prior saved `SessionServiceTest` error | Resolve working-tree test contract mismatch; authorized run in a later stage; no external services needed |
| **Backend integration tests** | `BLOCKED` | 17 classes gated by `HAMYAR_PG_TEST_URL`; H2 `@DataJpaTest` tests available; all PG-gated tests skip with env absent; Testcontainers only used by `AuthLifecycleIntegrationTest` | `HAMYAR_PG_TEST_URL` + credentials + disposable PG16; `HAMYAR_PG_TEST_ADMIN_*` for migration-upgrade tests |
| **JaaS mock tests** | `VERIFIED` | `JaasWebhookControllerTest`, `JaasSignatureVerifierTest`, `JaasTokenIssuerTest`, H2 webhook/participation tests; `TestJaasKeys` in-memory RSA, local HMAC test secret, mocked intake/verifier where needed; no external JaaS required (static verification; not executed) | Authorized test run in later stage; working-tree baseline cleanup if appropriate |
| **JaaS live E2E** | `BLOCKED` | All JaaS env vars absent in process env (values not read); ignored `.env`/`backend/.env` not read; no browser E2E tooling; no external call allowed | Test tenant credentials (`JAAS_ENABLED`, `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY`, optional domain/TTL, webhook secret), explicit external-call authorization |
| **Frontend unit tests** | `VERIFIED` | `vitest ^2.1.9`, `happy-dom`, Testing Library, `vite.config.js` test block, `src/test/setup.ts`, 39 test files, `package-lock.json` and `node_modules` present; Node 22/npm 9.2 available (not executed) | Authorized run in later stage; no external service required |
| **Browser E2E** | `NOT VERIFIED` | No Playwright/Cypress/Puppeteer/Selenium dependencies/configs or e2e directories; frontend tests run in happy-dom; Jitsi IFrame is mocked | Browser automation tool/config and test environment; explicit scope decision |
| **Two-participant video testing** | `BLOCKED` | No real browser/media/two-session harness; no camera/mic test for JaaS; Jitsi tests use `FakeJitsiMeetExternalAPI`; secure-context/HTTPS and JaaS tenant absent | Real test tenant, HTTPS/secure context, two browser sessions with camera/mic permissions/devices, manual/automated orchestration |

---

## Final Safety Statement

- **No tests or builds were executed.**
- **No database connections were made.**
- **No external JaaS requests were sent.**
- **No source or configuration files were modified.**
- **No Git state was changed** (no stage, commit, branch, merge, rebase, stash, checkout, reset, or clean operation).
- **Only the Stage B report was created:** `PHASE-0-STAGE-B-TEST-ENVIRONMENT-READINESS-REPORT.md`.
- **No secret values were read or printed**; environment variables were checked by name only, and `.env`/`backend/.env` contents were not read.
- Docker/engine state was inspected with read-only commands only; no containers or services were started or stopped.
- No application startup, migration, package install, permission change, or infrastructure change was performed.

Stage B is complete. Do not start Stage C or propose implementation work without explicit user review and approval.
