# Phase 0 — Stage C: Test Safety & Execution Authorization Plan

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
**Scope:** Phase 0, Stage C only — read-only repository and test-execution planning audit.
**Status:** Planning report delivered. No test-execution authorization is granted by this report.

**Evidence labels**

| Label | Meaning |
|---|---|
| `VERIFIED` | Observed directly in the current working tree, Git database, configuration, test source, or safe read-only command output. |
| `PARTIALLY VERIFIED` | Some required evidence exists, but one or more conditions are missing, unverified, or not executed. |
| `NOT VERIFIED` | Not established, absent, or not inspected. |
| `BLOCKED` | Required environment, credentials, approval, or external service is missing or prohibited. |
| `INFERRED` | Conclusion drawn from repository evidence or behavior, not reproduced by execution. |
| `PROPOSED` | Recommendation or design for a future, separately authorized step; not implemented in this stage. |

---

## 1. Audit Scope and Safety Declaration

**Audit date:** 2026-12-22. `VERIFIED`.

This stage inspects the current repository and environment without modifying anything, categorizes existing tests, analyzes database and cleanup safety, and proposes a future execution and authorization plan. It does not run tests or prepare infrastructure. `VERIFIED`.

### 1.1 Stage C safety declaration

| Safety item | Stage C result | Label |
|---|---|---|
| Any backend or frontend test executed | **No** | `VERIFIED` |
| Any Maven test, package, verify, compile, or frontend build executed | **No** | `VERIFIED` |
| Any database connection made | **No** | `VERIFIED` |
| Any migration or SQL statement executed | **No** | `VERIFIED` |
| Docker containers/services started, stopped, created, removed, or changed | **No**; only read-only `docker ps -a` inspection | `VERIFIED` |
| PostgreSQL started or stopped | **No** | `VERIFIED` |
| Any external service or JaaS endpoint contacted | **No** | `VERIFIED` |
| Any package or dependency installed | **No** | `VERIFIED` |
| Any source, test, configuration, environment, or existing documentation file modified | **No** | `VERIFIED` |
| Any Git state changed (stage, commit, branch, merge, rebase, stash, checkout, reset, clean, restore, cherry-pick) | **No** | `VERIFIED` |
| Any `.env`, `backend/.env`, private key, password, token, or secret value read or printed | **No**; env variables were checked by name only and `.env` files were only checked for presence | `VERIFIED` |
| Any file created other than this Stage C report | **No** | `VERIFIED` |

The only filesystem write for Stage C is `PHASE-0-STAGE-C-TEST-SAFETY-AND-EXECUTION-PLAN.md`. `VERIFIED`.

---

## 2. Current Repository Baseline

| Item | Verified value | Label |
|---|---|---|
| Repository root | `/run/media/hossein_hb/F1/programing/software_analysis_and_design/hamyar-health` | `VERIFIED` |
| Current branch | `main` | `VERIFIED` |
| HEAD | `11eba3e1a14950e810b93d3604988e3271030eeb` | `VERIFIED` |
| HEAD subject | `feat(financial): implement commission policy management` | `VERIFIED` |
| `main` | `11eba3e1a14950e810b93d3604988e3271030eeb` (matches expected baseline) | `VERIFIED` |
| `origin/main` | `11eba3e1a14950e810b93d3604988e3271030eeb` (matches `main`) | `VERIFIED` |
| Working tree (before this report) | **31 modified tracked files, 0 staged files, 16 untracked files** | `VERIFIED` |
| Unstaged diff | `31 files changed, 1321 insertions(+), 139 deletions(-)` | `VERIFIED` |
| Stashes | 4 (`stash@{0}`–`stash@{3}`) | `VERIFIED` |
| Local branches | 26 | `VERIFIED` |
| Feature branch | `feat/jaas-01-doctor-call-start` at `4ad5133bd9baac59b78ba3574aa6461703cc3b0f`; 5 behind / 2 ahead of `main` | `VERIFIED` |
| Git state changed by Stage C | None | `VERIFIED` |

Untracked files before creating this Stage C report (16): `Architecture.md`, `Progress.md`, `Testing-Strategy.md`, `backend/docs/PRD.md`, `backend/docs/project_instructions.md`, `backend/docs/backend-architecture/17-video-provider-architecture.md`, `docs/features/jaas-deployment.md`, `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql`, `frontend/src/features/appointments/JaasMeeting.tsx`, `frontend/src/features/appointments/JaasMeeting.test.tsx`, `frontend/src/services/jitsiExternalApi.ts`, `PHASE-0-AUDIT-EVIDENCE.md`, `PHASE-0-FINAL-READINESS-REPORT.md`, `PHASE-0-STAGE-A-GIT-DISPOSITION-REPORT.md`, `PHASE-0-STAGE-B-TEST-ENVIRONMENT-READINESS-REPORT.md`, `PHASE-1-JAAS-AUDIT-REPORT.md`. `VERIFIED`.

After creating this report, the expected state is 31 modified, 0 staged, and 17 untracked. `VERIFIED` after creation in the final check.

### 2.1 Environment facts re-checked read-only

| Item | Observation | Label |
|---|---|---|
| Java / Maven | OpenJDK `25.0.4.1`; Apache Maven `3.9.12` | `VERIFIED` |
| Node / npm | Node `v22.22.1`; npm `9.2.0` | `VERIFIED` |
| Docker / Compose | Docker `29.9.3`; Docker Compose `v5.7.0` | `VERIFIED` |
| PostgreSQL client | `psql` `18.7` | `VERIFIED` |
| Running app DB containers | `hamyar-hibernate-db-1` (`postgres:16-alpine`, healthy, `5432/tcp`, no host port); `hamyar-presentation-db-1` (`postgres:16-alpine`, healthy, `5432/tcp`, no host port) | `VERIFIED` |
| Stopped container | `hamyar-pg16-validation` (`postgres:16-alpine`, `Exited (0)` 10 days ago, no ports) | `VERIFIED` |
| Test/JaaS environment variable names in current process environment | **0** matching names for `HAMYAR_PG_TEST_*` or `JAAS_*`; names checked only, no values printed | `VERIFIED` |
| Ignored local env files | `.env` and `backend/.env` exist; contents not read | `VERIFIED` (presence only) |
| Example env files | `.env.example` and `infra/jitsi/.env.example` exist | `VERIFIED` |

The running app DB containers are development/application infrastructure with persistent storage and no host-port mapping; they are not a disposable test environment. `VERIFIED` / `INFERRED` for non-use.

---

## 3. Comparison with Stage A and Stage B

| Snapshot | Branch / HEAD | Modified | Staged | Untracked before its report | Diff | Stashes | Difference |
|---|---|---:|---:|---:|---|---:|---|
| Stage A report | `main` / `11eba3e` | 31 | 0 | 14 | `31 files changed, 1321 insertions(+), 139 deletions(-)` | 4 | Baseline inventory; report became 15th untracked file. `VERIFIED` |
| Stage B report | `main` / `11eba3e` | 31 | 0 | 15 | same | 4 | Baseline matches Stage A; only Stage A report added as an untracked file; report became 16th untracked file. `VERIFIED` |
| Stage C (current) | `main` / `11eba3e` | 31 | 0 | 16 | same | 4 | Baseline matches Stage A/B; only Stage B report added as an untracked file. `VERIFIED` |

**Comparison conclusion:** No code, test, configuration, branch, HEAD, staging, or stash state changed between the Stage B baseline and the Stage C baseline. The untracked-count increments are the previously created Stage A and Stage B reports. `VERIFIED`.

Stage A and Stage B reports were read in full for this audit. `VERIFIED`. Their facts were re-checked in the current tree where this plan depends on them. Earlier saved test results (backend targeted run: exit 1, 342 tests, 0 failures, 1 error, 40 skipped; frontend targeted run: 53 tests passed, type-check exit 0) remain **REPORTED** from prior work and were not rerun in Stage C. `VERIFIED` (saved evidence exists) / `PARTIALLY VERIFIED` (current execution unverified).

---

## 4. Test Classification Inventory

### 4.1 Method and totals

All 134 Java files under `backend/src/test/java` were inspected for annotations, imports, test counts, database usage, and cleanup hooks. Counts below are `@Test` annotations in source, not executed tests. No test was executed. `VERIFIED`.

| Group | Files | `@Test` methods | Primary infrastructure |
|---|---:|---:|---|
| Pure unit / plain JUnit, mapper, DTO, contract, reflection, config tests | 43 | 273 | JUnit only; no Spring context or database |
| Mockito-based unit tests | 31 | 377 | JUnit + `@ExtendWith(MockitoExtension.class)` |
| Spring WebMVC slice tests | 23 | 222 | `@WebMvcTest` + real security chain/MockMvc; no database/Flyway |
| Spring Boot H2 context tests | 2 | 2 | `@SpringBootTest` + test H2/Create-drop |
| H2 `@DataJpaTest` tests | 14 | 157 | `@DataJpaTest` + H2/create-drop; Flyway off |
| PostgreSQL-gated tests | 17 | 130 | `@EnabledIfEnvironmentVariable(HAMYAR_PG_TEST_URL)` + PostgreSQL/Flyway |
| Testcontainers tests | 1 | 4 | `@Testcontainers`, PostgreSQL 16 and Redis containers |
| Support/helper files (no tests) | 3 | 0 | `WebMvcTestSupport`, `TestFixtures`, `TestJaasKeys` |
| **Total** | **134** | **1,165** | **131 test classes + 3 helper files** |

The table assigns each file once. The 23 `@WebMvcTest` and 2 `@SpringBootTest` files are Spring-context tests; the 14 `@DataJpaTest` files are the H2 integration slice. `VERIFIED`.

### 4.2 A. Backend unit tests

#### A1. Pure unit / plain JUnit tests — 43 files, 273 `@Test`

No Spring boot context, no database, no external service; examples: `ApplicationProfileConfigurationTest`, `EntityModelTest`, `AppointmentPaymentHoldDomainTest`, `RuleBasedSymptomAnalyzerTest`, `JwtAccessTokenIssuerTest`, `JwtRefreshTokenIssuerTest`, `AuthCookieServiceTest`, `JwtSecretGuardTest`, `EndpointRouteCoverageTest`, DTO contract tests (`DtoRulesTest`, `DtoValidationTest`, `DtoJsonTest`), mapper tests (`AppointmentMapperTest`, `DoctorMapperTest`, etc.), `PaymentStatusMigrationTest` (reads migration SQL text only; no database), `LocalMedicalDocumentStorageTest`, `MockPaymentGatewayTest`, `JaasSignatureVerifierTest`, `JaasTokenIssuerTest`. `VERIFIED`.

#### A2. Mockito-based unit tests — 31 files, 377 `@Test`

`@ExtendWith(MockitoExtension.class)` with mocked repositories/services; no database or external service. Includes `AppointmentServiceTest` (49), `PaymentServiceTest` (41), `ReminderServiceTest` (33), `AssistantServiceTest` (24), `MedicalDocumentServiceTest` (21), `AuthServiceTest` (20), `TicketServiceTest` (18), `PrescriptionDocumentServiceTest` (17), `SessionServiceTest` (17), `AdminTicketServiceTest` (14), `DoctorServiceTest` (12), `AdminServiceTest` (11), `CommissionPolicyServiceTest` (10), `AvailabilitySlotServiceTest` (9), `WalletServiceTest` (7), `JaasRoomServiceTest` (7), `JaasWebhookProcessingSchedulerTest` (5), `BookingProposalServiceTest` (7), `BookingProposalServiceCandidateTest` (6), `NotificationServiceTest` (6), `ReminderDispatchSchedulerTest` (6), `AppointmentPaymentExpiryProcessorTest` (8), `AppointmentPaymentExpiryServiceTest` (5), `RefreshRotationTest` (5), `ReviewServiceTest` (4), `AccessTokenStoreTest` (3), `OtpServiceTest` (2), `AccessTokenStoreFailureTest` (2), `DoctorReviewSpecificationsTest` (2), `JwtAuthenticationFilterTest` (1), `UserServiceTest` (5). `VERIFIED`.

**Known unit-test exception:** `SessionServiceTest.readingInsideTheWindowStartsTheSession` conflicts with the current working-tree `SessionService` disabled-JaaS behavior; prior saved Surefire evidence recorded 1 error in this class (`IntegrationUnavailableException` at `SessionService.java:103`). The current source still does not call `enableJaas()` in that test. No test was run in Stage C. `VERIFIED` (source mismatch and saved report reference) / `REPORTED` (execution).

#### A3. Tests requiring Spring context (no database) — 23 files, 222 `@Test`

All are `@WebMvcTest` classes under `ir/ArkByte/hamyar/controller` using `WebMvcTestSupport`: real `SecurityConfig`, real `JwtAuthenticationFilter`, real MockMvc, mocked services; no Flyway and no H2 repository layer. Includes `AdminAuthorizationTest` (5), `AdminControllerTest` (10), `AdminTicketControllerTest` (10), `AppointmentControllerTest` (17), `AssessmentControllerTest` (5), `AssistantControllerTest` (11), `AttendanceReportControllerTest` (9), `AuthControllerTest` (16), `AvailabilitySlotControllerTest` (8), `CsrfProtectionTest` (9), `CsrfTokenSyncTest` (4), `DoctorControllerTest` (11), `JaasWebhookControllerTest` (11), `MedicalDocumentControllerTest` (12), `NotificationControllerTest` (5), `PrescriptionDocumentControllerTest` (13), `ReminderControllerTest` (7), `SecurityCorsTest` (8), `SecurityProdCookieTest` (2), `SessionControllerTest` (7), `TicketControllerTest` (12), `UserControllerTest` (7), `WalletPaymentSecurityTest` (23). `VERIFIED`.

#### A4. Tests requiring Spring Boot context and H2 — 2 files, 2 `@Test`

- `HamyarApplicationTests.contextLoads` — `@SpringBootTest` + `@ActiveProfiles("test")`; loads the full context with the default test H2/create-drop configuration. `VERIFIED`.
- `TicketAdminFlowIntegrationTest.fullTicketJourney` — `@SpringBootTest` + `@AutoConfigureMockMvc` + `@ActiveProfiles("test")`; real HTTP/security/services but **H2**, not PostgreSQL; no Flyway. `VERIFIED`.

See section 4.3 for the H2 integration slice (`@DataJpaTest`). All non-PostgreSQL tests run under `backend/src/test/resources/application.properties`: `spring.jpa.hibernate.ddl-auto=create-drop`, `spring.flyway.enabled=false`. `VERIFIED`.

### 4.3 B. Backend H2 integration tests

#### B1. `@DataJpaTest` H2 tests — 14 files, 157 `@Test`

`AppointmentListQueryTest` (6), `FirstAvailableSlotQueryTest` (3), `MedicalDocumentRepositoryTest` (3), `PrescriptionDocumentRepositoryTest` (3), `TicketRepositoryTest` (6), `AttendanceReportServiceTest` (29), `JaasAttendanceServiceTest` (26), `JaasConnectionDurationServiceTest` (13), `JaasParticipantConnectionTest` (13), `JaasParticipantIdentityTest` (19), `JaasRoomBindingHandlerTest` (13), `JaasWebhookIntakeServiceTest` (3), `JaasWebhookProcessingStateServiceTest` (11), `JaasWebhookProcessingTest` (9). `VERIFIED`.

- These use the default embedded H2 database from the test classpath, create schema from JPA entities (`create-drop`), and do **not** exercise Flyway migrations or PostgreSQL-specific constraints/JSONB/`EXCLUDE`/triggers. `VERIFIED`.
- `JaasWebhookProcessingTest` and `JaasRoomBindingHandlerTest` use `@Transactional(propagation = Propagation.NOT_SUPPORTED)` in places and perform concurrency tests on H2; they do not replace PostgreSQL transaction/lock tests. `VERIFIED`.

#### B2. `@WebMvcTest` — 23 files, 222 `@Test`

Listed in section A3. These exercise the Spring web/security slice with mocked services, not a database or Flyway. `VERIFIED`.

#### B3. `@SpringBootTest` non-PostgreSQL — 2 files, 2 `@Test`

`HamyarApplicationTests` and `TicketAdminFlowIntegrationTest`; both use H2/test profile, not Flyway/PostgreSQL. `VERIFIED`.

#### B4. Names that suggest PostgreSQL, integration, or E2E but use different infrastructure

| Test name / class | Actual infrastructure | Assessment | Label |
|---|---|---|---|
| `TicketAdminFlowIntegrationTest` | `@SpringBootTest` + MockMvc + H2 (`@ActiveProfiles("test")`, no Flyway/PG) | "Integration" is an H2-backed web flow, not PostgreSQL integration | `VERIFIED` |
| `HamyarApplicationTests.contextLoads` | `@SpringBootTest` + H2 create-drop | Context smoke test, not a database/migration test | `VERIFIED` |
| `PaymentStatusMigrationTest` | Plain JUnit reading SQL text files from classpath; no database/Flyway execution | Named "Migration" but does not run migrations | `VERIFIED` |
| `AuthLifecycleIntegrationTest` | Testcontainers PostgreSQL 16 + Redis; real Flyway | Real integration, but uses Docker containers rather than `HAMYAR_PG_TEST_URL` | `VERIFIED` |
| `JaasAttendanceEndToEndAcceptanceTest` | `@SpringBootTest` + MockMvc + PostgreSQL; PG-gated | Backend HTTP-slice E2E with local signed webhooks; **not** browser/real JaaS E2E | `VERIFIED` |
| `JaasWebhookControllerTest` | `@WebMvcTest` with mocked intake service and local HMAC verifier | HTTP contract test, not full webhook persistence/processing | `VERIFIED` |
| `JaasRoomServiceTest` | Mockito unit test with mocked repository | Room URL/rotation logic, not PostgreSQL room persistence/concurrency | `VERIFIED` |
| `JaasWebhookPostgresTransactionTest` | `@DataJpaTest` + PostgreSQL, `NOT_SUPPORTED` | Truly PostgreSQL-backed transaction test; PG-gated | `VERIFIED` |
| All 16 classes with `Postgres` in their names | All are gated by `HAMYAR_PG_TEST_URL` and use PostgreSQL; none is H2-only | No misleading PostgreSQL-named H2 test found | `VERIFIED` |
| Frontend `JaasMeeting.test.tsx` / `AppointmentDetailPage.test.tsx` | Vitest/happy-dom with mocked Jitsi loader and fake IFrame API | Not real Jitsi/JaaS integration; no media/network | `VERIFIED` |

No test whose name explicitly claims PostgreSQL coverage was found to secretly use H2; the main naming caveats are H2-only "integration" and "migration" tests listed above. `VERIFIED`.

### 4.4 C. PostgreSQL integration tests gated by `HAMYAR_PG_TEST_URL`

**Total:** 17 classes, 130 `@Test` methods. `VERIFIED`.

**Common configuration facts:**

- Every class has `@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")`; when the variable is absent or does not start with `jdbc:postgresql:`, all tests in the class are skipped. `VERIFIED`.
- Non-migration classes require only `HAMYAR_PG_TEST_URL`, `HAMYAR_PG_TEST_USERNAME`, and `HAMYAR_PG_TEST_PASSWORD`; the last two have source-code fallback defaults (a default username and empty password) in the test files. No admin variables are used by these 15 classes. `VERIFIED`.
- The two migration-upgrade classes require all five variables: `HAMYAR_PG_TEST_URL`, `HAMYAR_PG_TEST_USERNAME`, `HAMYAR_PG_TEST_PASSWORD`, `HAMYAR_PG_TEST_ADMIN_USERNAME`, `HAMYAR_PG_TEST_ADMIN_PASSWORD`, via `requiredEnvironment(...)`; missing variables fail when the class runs (not skip), and these tests need an admin role with database create/drop privileges. `VERIFIED`.
- Every Spring-context PostgreSQL class enables Flyway and Hibernate validation (`spring.flyway.enabled=true`, `spring.jpa.hibernate.ddl-auto=validate`). `VERIFIED`.
- Fifteen non-migration classes use the single database named by `HAMYAR_PG_TEST_URL`; the two migration-upgrade classes create separate random databases on the same server authority and drop them after use. `VERIFIED`.
- Current process environment has none of the five `HAMYAR_PG_TEST_*` variable names. `VERIFIED`.

#### C1. Complete PostgreSQL test class inventory

Legend: **Tx/rollback** = test transaction rollback behavior; **Cleanup** = explicit fixture cleanup; **DB create/drop** = creates/drops a database; **Admin** = requires `HAMYAR_PG_TEST_ADMIN_*`; **Shared DB** = uses the shared `HAMYAR_PG_TEST_URL` database.

| # | Test class (relative to `backend/src/test/java/ir/ArkByte/hamyar/`) | `@Test` | Required env vars | Flyway / schema | Writes / deletes data | Tx / rollback | Explicit cleanup | DB create/drop; admin | Shared DB |
|---:|---|---:|---|---|---|---|---|---|---|
| 1 | `assistant/AssistantFallbackPostgresIntegrationTest` | 6 | URL, USERNAME, PASSWORD | Flyway on; `validate` | Seeds/saves data through real services; mocked Gemini/token/clock | Class `@Transactional`; rollback per test | None beyond rollback | None; no admin | Yes |
| 2 | `doctor/service/NearbyDoctorsPostgresIntegrationTest` | 4 | URL, USERNAME, PASSWORD | Flyway on; `validate` | Saves doctor/slot/user fixtures via repositories/JdbcTemplate | `@DataJpaTest` default rollback | None beyond rollback | None; no admin | Yes |
| 3 | `service/AppointmentDetailPostgresIntegrationTest` | 2 | URL, USERNAME, PASSWORD | Flyway on; `validate`; scheduling disabled | Service reads/creates via test methods; mutations inside transaction | Method-level `@Transactional` on both tests; rollback | None | None; no admin | Yes |
| 4 | `service/AppointmentExpiryPostgresIntegrationTest` | 3 | URL, USERNAME, PASSWORD | Flyway on; `validate`; scheduling disabled | First two tests rollback; third test (`concurrentBookingsOfExpiredHoldHaveSingleWinner`) uses JdbcTemplate inserts and concurrent `appointmentService.book` without a test transaction and commits | Two method-level `@Transactional`; third test **commits**, no rollback | None | None; no admin | Yes |
| 5 | `service/AppointmentPaymentExpirySchedulerPostgresIntegrationTest` | 7 | URL, USERNAME, PASSWORD | Flyway on; `validate`; scheduling disabled | Real services/JdbcTemplate mutate appointments, notifications, slots; commits | No test transaction; real commits | None found | None; no admin | Yes |
| 6 | `service/AppointmentPaymentHoldPostgresIntegrationTest` | 2 | URL, USERNAME, PASSWORD | Flyway on; `validate` | Direct JdbcTemplate inserts/updates of users, doctors, slots, appointments, audit rows | `@Transactional(NOT_SUPPORTED)`; commits | None found | None; no admin | Yes |
| 7 | `service/AppointmentPendingPaymentPostgresIntegrationTest` | 1 | URL, USERNAME, PASSWORD | Flyway on; `validate`; scheduling disabled | Service booking creates rows inside test transaction | Method-level `@Transactional`; rollback | None | None; no admin | Yes |
| 8 | `service/CommissionPolicyImmutabilityPostgresIntegrationTest` | 11 | URL, USERNAME, PASSWORD | Flyway on; `validate` | Admin users + commission policies inserted/updated via services/JdbcTemplate; immutability trigger tests; commits | No test transaction; real commits | None found; `@BeforeEach` creates a new admin per test | None; no admin | Yes |
| 9 | `service/CommissionPolicyMigrationUpgradePostgresIntegrationTest` | 1 | URL, USERNAME, PASSWORD, ADMIN_USERNAME, ADMIN_PASSWORD | Manual Flyway target `33`, then target `34`; no Spring context | Seeds historical commission policies in a new database; runs V33→V34 migration | No test transaction | Drops created DB in `finally` if created | **Yes**; creates/drops `hamyar_commission_v33_<uuid>`; **admin required** | No (separate random DB) |
| 10 | `service/DoctorWithdrawalPostgresIntegrationTest` | 6 | URL, USERNAME, PASSWORD | Flyway on; `validate`; scheduling disabled | Services + `TransactionTemplate` commit wallet/withdrawal/ledger rows; concurrency/rollback tests | No class-level test transaction; real commits and explicit `TransactionTemplate` rollback tests | None found; UUID-suffixed fixtures | None; no admin | Yes |
| 11 | `service/FinancialPostgresConcurrencyIntegrationTest` | 42 | URL, USERNAME, PASSWORD | Flyway on; `validate`; scheduling disabled | 42 tests using real payment/wallet/refund/booking services and `TransactionTemplate`; many committed writes | No class-level transaction; real commits; some rollback assertions via `TransactionTemplate` | None found; UUID fixture suffixes | None; no admin | Yes |
| 12 | `service/MedicalDocumentPostgresIntegrationTest` | 2 | URL, USERNAME, PASSWORD | Flyway on; `validate`; scheduling disabled | Real document uploads create DB rows/files via TransactionTemplate; commits | No class-level transaction; real commits | `@AfterAll` deletes temp **storage files only**; DB rows not cleaned | None; no admin | Yes |
| 13 | `service/PrescriptionDocumentPostgresIntegrationTest` | 2 | URL, USERNAME, PASSWORD | Flyway on; `validate`; scheduling disabled | Real document uploads create DB rows/files via TransactionTemplate; commits | No class-level transaction; real commits | `@AfterAll` deletes temp **storage files only**; DB rows not cleaned | None; no admin | Yes |
| 14 | `service/RefundMigrationUpgradePostgresIntegrationTest` | 1 | URL, USERNAME, PASSWORD, ADMIN_USERNAME, ADMIN_PASSWORD | Manual Flyway **target 32**, then Spring context Flyway current/latest; `validate`; note assertions expect version **41** while 44 migration files currently exist | Seeds V32 legacy refund/user/doctor/appointment rows in new DB; migration/claims update data | `@DataJpaTest` + `@Transactional(NOT_SUPPORTED)`; commits work in scratch DB | `@AfterAll` closes Hikari pool and drops DB; setup failure catch drops DB | **Yes**; creates/drops `hamyar_refund_v32_<uuid>`; **admin required** | No (separate random DB) |
| 15 | `video/AttendanceReportPostgresIntegrationTest` | 20 | URL, USERNAME, PASSWORD | Flyway on; `validate`; Hibernate statistics | Seeds fixed fixture users/doctor/appointment/session per test; some tests call `connectionRepository.deleteAll()` / `virtualSessionRepository.deleteAll()` inside rollback transaction | `@DataJpaTest` default transaction; rollback DML per test; **Flyway schema persists** | No `@AfterEach`; rollback only; schema remains | None; no admin | Yes |
| 16 | `video/JaasAttendanceEndToEndAcceptanceTest` | 13 | URL, USERNAME, PASSWORD | Flyway on; `validate`; test-only JaaS properties and generated key via `TestJaasKeys` | Real Spring context/MockMvc: creates users/doctors/slots/appointments/sessions; signed webhook events; reports; commits | `@Transactional(NOT_SUPPORTED)`; real commits | `@AfterEach` deletes rows with early return on `appointment_cancellations`; does not delete users; see section 6 | None; no admin | Yes |
| 17 | `video/JaasWebhookPostgresTransactionTest` | 7 | URL, USERNAME, PASSWORD | Flyway on; `validate`; test properties and probe config | Creates users/specialty/doctor/slot/appointment/session; webhook events/connections; commits | `@DataJpaTest` + `@Transactional(NOT_SUPPORTED)`; real commits | `@AfterEach` deletes own fixture rows with early return on `appointment_cancellations`; does not delete users; see section 6 | None; no admin | Yes |

**Environment mapping evidence:** all 15 non-migration classes reference `HAMYAR_PG_TEST_URL`, `HAMYAR_PG_TEST_USERNAME`, `HAMYAR_PG_TEST_PASSWORD` in `@DynamicPropertySource`; both migration classes use `requiredEnvironment(...)` for all five variable names. `VERIFIED`.

**Migration test DB names:** `RefundMigrationUpgradePostgresIntegrationTest` builds `hamyar_refund_v32_<uuid>`; `CommissionPolicyMigrationUpgradePostgresIntegrationTest` builds `hamyar_commission_v33_<uuid>`. Both connect to `/postgres` using admin credentials for `CREATE DATABASE ... OWNER <normal user>` and `DROP DATABASE ... WITH (FORCE)`. `VERIFIED`.

**Version-assertion risk:** `RefundMigrationUpgradePostgresIntegrationTest` asserts `flyway.info().current().getVersion().getVersion()` equals `"41"` at lines 77 and 139, but the current migration directory contains `V1` through `V44` (including untracked `V43`) and no `spring.flyway.target` property is set in main/test configuration. `AppointmentPaymentHoldPostgresIntegrationTest` asserts `"44"`. Therefore, unless an external/configuration mechanism not found restricts Flyway, the Refund test is expected to fail its version assertion on the current tree; this is a **source-level risk** and must be resolved/decided by the owner before that test group is considered ready. `VERIFIED` (source facts) / `INFERRED` (likely assertion failure) / `NOT VERIFIED` (not executed).

### 4.5 D. Testcontainers

| Item | Evidence | Result | Label |
|---|---|---|---|
| Classes using Testcontainers | Only `backend/src/test/java/ir/ArkByte/hamyar/auth/AuthLifecycleIntegrationTest.java` | 1 class, 4 `@Test` methods | `VERIFIED` |
| Annotation / Docker behavior | `@Testcontainers(disabledWithoutDocker = true)`; `@SpringBootTest(webEnvironment = RANDOM_PORT)`; `@ActiveProfiles("test")` | Runs when Docker is available; skips (not passes) when Docker is unavailable | `VERIFIED` |
| Images / versions | `PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))` with database/user/password set to fixed test values; `GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379)` | Uses PostgreSQL 16 and Redis 7 images; values are synthetic container credentials, not printed here | `VERIFIED` |
| Isolation scope | `@Container static final` fields | Containers start once per test class, are shared by the 4 tests, and are stopped/removed after the class; random host ports; no `.withReuse(true)` found | `VERIFIED` |
| Flyway / schema | `@DynamicPropertySource` sets datasource URL/username/password, `spring.flyway.enabled=true`, `spring.jpa.hibernate.ddl-auto=validate`, Redis host/port; random `RANDOM_PORT` backend | Real migrations on disposable container DB | `VERIFIED` |
| Can it run without Docker? | `disabledWithoutDocker = true` | No; test class is skipped without Docker | `VERIFIED` |
| Can it coexist with other PG groups? | No `HAMYAR_PG_TEST_URL` use; own containers/network/ports; no shared database | Safe isolation from external PG classes; can coexist sequentially, but consumes Docker resources and is not PG-env-gated; full `mvn test` with Docker running may start it automatically | `VERIFIED` / `INFERRED` resource coexistence |
| Image availability | `postgres:16-alpine` is present locally and verified in Stage B; `redis:7-alpine` is running in the app stack; Stage C verified read-only Docker state only | Docker available; actual Testcontainers pull/start not performed | `VERIFIED` / `NOT VERIFIED` (execution) |

**Important execution-planning note:** `AuthLifecycleIntegrationTest` is not gated by `HAMYAR_PG_TEST_URL`; a broad backend test command that includes `**/*Test*` can trigger Docker container starts even when all PG-gated tests skip. Future staged commands must explicitly exclude or separately authorize this class. `VERIFIED` / `INFERRED` for command behavior.

### 4.6 E. Frontend tests

`frontend/package.json` configures Vite `5.4.11`, Vitest `2.1.9`, `@testing-library/react` `16.3.3`, `happy-dom` `21.0.4`; `frontend/vite.config.js` sets `globals: true`, `environment: 'happy-dom'`, `setupFiles: ['./src/test/setup.ts']`. There are **39** frontend test files with **294** source `it`/`test` declarations (source count; no tests executed). `VERIFIED`.

| Subcategory | Files / findings | Label |
|---|---|---|
| Vitest unit/component tests using DOM | 39 `*.test.ts*` files; 39 use Vitest/Testing Library or pure JS utilities; `frontend/src/test/setup.ts` supplies in-memory `localStorage`/`window.localStorage` | `VERIFIED` |
| Jitsi IFrame mocking | 2 files: `frontend/src/features/appointments/JaasMeeting.test.tsx` (4 tests) and `frontend/src/features/appointments/AppointmentDetailPage.test.tsx` (32 tests). Both mock `../../services/jitsiExternalApi` with a local `FakeJitsiMeetExternalAPI`; AppointmentDetailPage also mocks `apiClient`; no real script load or IFrame | `VERIFIED` |
| Media API mocking | 2 files, both assistant-related: `AssistantFallback.test.tsx` and `AssistantPage.test.tsx` stub `navigator.mediaDevices`/`getUserMedia`, `Audio`/`MediaRecorder`/speech APIs, and spy on `assistantService`. No JaaS test requests camera/mic | `VERIFIED` |
| Network access / live backend dependency | No test requires a live backend or external network. Component tests mock `apiClient`/services; `authHttpIntegration.test.ts` stubs global `fetch`; `authService.test.ts` sets auth mock mode; `App.test.tsx` spies service methods. No test sets a live `localhost:8080` base URL; Vite proxy is dev-server configuration only. If an unmocked request occurs, `apiClient` uses relative `/api`, which must still be treated as a stop condition | `VERIFIED` (source) / `INFERRED` (runtime) |
| Direct `jitsiExternalApi.ts` tests | None found; the loader module is mocked in both JaaS component test files; no `jitsiExternalApi.test.ts` | `VERIFIED` |
| Browser automation / E2E | No Playwright/Cypress/Puppeteer/Selenium/happy-dom? happy-dom is DOM emulation only; no browser config or e2e harness | `NOT VERIFIED` / absent |
| Two-browser sessions | None; all tests are single-process happy-dom/Vitest | `NOT VERIFIED` |
| Type-check command | `frontend/package.json` has `"type-check": "tsc --noEmit"`; prior saved run reported exit 0 (53 tests across 3 files also passed); current execution unverified. Stage C did not run npm or tsc | `VERIFIED` (script) / `REPORTED` (prior result) |

### 4.7 F. Live JaaS and browser E2E prerequisites

| Prerequisite | Current status | Label |
|---|---|---|
| Real JaaS test tenant | No `JAAS_*` names in process environment; `.env` and `backend/.env` exist but were not read; tenant validity/non-production status unknown | `BLOCKED` / `UNKNOWN` |
| Token generation credentials | `JAAS_ENABLED`, `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY` (PKCS#8 RSA PEM) absent from process env; tests use generated `TestJaasKeys` and synthetic values, not real credentials | `BLOCKED` |
| Token behavior | Backend tests can validate RS256 claims/signature and frontend can check `expiresAt`, but real JaaS acceptance/rejection of a token (including expired/forged token behavior) requires a tenant and live call | `BLOCKED` |
| Webhook delivery | `JAAS_WEBHOOK_SECRET` absent from process env; no test webhook public endpoint/tunnel configured; local HMAC tests exist but real JaaS webhook delivery is not verified | `BLOCKED` |
| Secure browser context | `docs/features/jaas-deployment.md` requires HTTPS/secure context for camera/mic and the 8x8 IFrame; `jitsiExternalApi.ts` loads `https://<domain>/<appId>/external_api.js`; no HTTPS test setup or browser automation exists | `NOT VERIFIED` / `BLOCKED` |
| Two independent participant sessions | No two-browser/session harness; requires two authenticated doctor/patient browser sessions and real room/tokens | `BLOCKED` |
| Camera and microphone | No JaaS test uses real media; requires secure context, browser permission, physical/virtual devices; assistant tests only stub APIs | `BLOCKED` |
| Browser automation or approved manual verification | No Playwright/Cypress/Puppeteer/Selenium installed/configured; a manual two-browser verification plan with named testers would need explicit owner approval | `NOT VERIFIED` / `BLOCKED` |
| External-call authorization | Stage C prohibits external JaaS requests; no authorization exists for live rooms, token calls, or webhook deliveries | `BLOCKED` |

PRD testing context (`backend/docs/PRD.md` §4.5, §9): current JaaS tests cover some Phase 1 requirements with mocks/H2; multi-provider scenarios (provider selection, failover, recovery, fallback link, reconnect) are future scope and have no implementation/tests in the current working tree; `Testing-Strategy.md` marks those scenarios as partial, must-be-written, or not implemented. `VERIFIED` from documents; future implementation is not proposed here.

---

## 5. PostgreSQL Safety Architecture Proposal

This section is a **proposal** for a future disposable test environment. It does not implement safeguards, create infrastructure, or authorize execution. All items in this section are `PROPOSED` unless marked otherwise.

### 5.1 Observed constraints that shape the design

- Project migrations target **PostgreSQL 16** with `btree_gist`; `V1__baseline_schema.sql` states target PostgreSQL 16 (`postgres:16-alpine` verified on 16.14) and runs `CREATE EXTENSION IF NOT EXISTS btree_gist`. `VERIFIED`.
- `compose.yaml` uses `postgres:16-alpine`; Testcontainers uses `postgres:16-alpine`. `VERIFIED`.
- Current migration directory has **44 SQL files** `V1`–`V44`, including untracked `V43__jaas_doctor_call_start.sql` and tracked `V44__review_moderation_status.sql`. `VERIFIED`.
- Current tests only gate on `HAMYAR_PG_TEST_URL` matching `jdbc:postgresql:.*`; there is no database-name, host, disposable-environment, or confirmation guard. `VERIFIED`.
- Existing app DB containers (`hamyar-hibernate-db-1`, `hamyar-presentation-db-1`) have persistent volumes (`postgres_data` in root compose) and no host port; they are not disposable and must not be test targets. `VERIFIED`.
- Local `psql` is 18.7 and a PostgreSQL 18 server binary exists at `/usr/lib/postgresql/18/bin/postgres`, while project target is PostgreSQL 16; no initdb/pg_ctl on PATH. `VERIFIED`.
- Local `.env` and `backend/.env` exist but were not read; any credentials in them are unknown to Stage C and must not be reused as test credentials without an explicit, secret-safe procedure. `VERIFIED` (presence) / `UNKNOWN` contents.

### 5.2 Proposed disposable PostgreSQL environment design

| # | Design topic | Proposed requirement | Rationale / evidence |
|---:|---|---|---|
| 1 | PostgreSQL version compatibility | Use a dedicated **PostgreSQL 16** server/container (`postgres:16-alpine` preferred because the image is already present and matches `compose.yaml`/Testcontainers/migration target). Verify server version and `btree_gist` availability before tests. Do not use the local PostgreSQL 18 installation or a production-version server for schema-sensitive tests. | `V1__baseline_schema.sql` states PostgreSQL 16 target; `compose.yaml` and `AuthLifecycleIntegrationTest` use `postgres:16-alpine`; Flyway/triggers/`EXCLUDE` depend on PG features. `VERIFIED` constraints / `PROPOSED` design. |
| 2 | Dedicated test database and credentials | Create a fresh database per run with a dedicated test role, for example `hamyar_test_<run-id>` and `hamyar_test_user`; use a unique random password generated for the test run and passed only to the test process environment; never share app/dev credentials. | Prevents accidental writes to app DB and separates privilege sets. `PROPOSED`. |
| 3 | Separation from application/development DBs | Use a separate container/network/volume/port from `compose.yaml`; do not attach tests to `hamyar-hibernate-db-1` or `hamyar-presentation-db-1`; do not use the app `hamyar` database name; do not load app `.env` files into the test process; test-run JVM should not run `HamyarApplication.main` dotenv loading. | App DB has persistent volume and no host port; `HamyarApplication` dotenv loading is in `main`, not invoked by Spring tests; test isolation requires separate credentials/DB. `VERIFIED` facts / `PROPOSED` separation. |
| 4 | Dedicated container or isolated server | Prefer an **ephemeral dedicated container** started only for the authorized test run, with a distinct name/label (`hamyar-pg-test-*`) and no other workloads. For migration-upgrade tests, prefer a **separate disposable container/server** (or at minimum a separately approved isolated server) with a dedicated admin role. | Ephemeral container gives clean teardown and limits blast radius; migration tests run `CREATE DATABASE`/`DROP DATABASE ... WITH (FORCE)`. `PROPOSED`. |
| 5 | Host-port exposure | Publish PostgreSQL only on loopback: `127.0.0.1:<dedicated-free-port>:5432` (or let Testcontainers assign a random loopback port). Do not publish on `0.0.0.0`, do not reuse the app DB port if one were published, and block non-loopback access. | Host JVM tests need TCP access; loopback-only exposure limits network risk. `PROPOSED`. |
| 6 | Persistent-volume avoidance and cleanup | Do not attach a named volume. Use an ephemeral container filesystem (`tmpfs` for PG data if approved, or container layer) with `--rm`/`docker compose down -v` for the test-only service. On finish or abort, remove the test container and its ephemeral volume/network. Never prune unrelated volumes or app containers. | Root compose uses persistent `postgres_data`; test DB must be disposable. `VERIFIED` app config / `PROPOSED` test config. |
| 7 | Database naming conventions | Normal test DB names must match an exact allowlist/pattern such as `^hamyar_test_[a-z0-9_]+$` (for example `hamyar_test_stage_d_<run-id>`). Container/network/role names should include `test` (`hamyar-pg-test-*`, `hamyar_test_*`). Existing migration test scratch names `hamyar_refund_v32_<uuid>` and `hamyar_commission_v33_<uuid>` are generated by current tests; a future guard must treat them as migration-group-only names, or tests must be separately gated (not changed in Stage C). | Prevents confusion with `hamyar` app DB and supports fail-fast name checks. `PROPOSED`. |
| 8 | Privileges for normal integration tests | Dedicated role should have `CONNECT` on its test database and ownership/DDL/DML privileges on its schema/tables/sequences needed for Flyway migrations (create/alter/drop tables, indexes, constraints, triggers/functions as required by V1–V44). Pre-install `btree_gist` in the template/database if the migration role cannot create extensions. The normal test role should **not** have `CREATEDB`, `SUPERUSER`, or access to app/other databases. | Tests run Flyway, validate schema, insert/update/delete rows, and require `btree_gist`; least privilege limits scope. `VERIFIED` test SQL/target / `PROPOSED` privileges. |
| 9 | Additional privileges for migration-upgrade tests | The two migration classes need `HAMYAR_PG_TEST_ADMIN_USERNAME`/`_PASSWORD` to connect to the server's `/postgres` maintenance database and execute `CREATE DATABASE ... OWNER <normal user>` and `DROP DATABASE ... WITH (FORCE)`. Use a dedicated admin role with `CREATEDB` (preferable to superuser) that has no access to production/staging or non-test servers; scope it to a separate disposable PG16 container/server. | `RefundMigrationUpgradePostgresIntegrationTest` and `CommissionPolicyMigrationUpgradePostgresIntegrationTest` use `CREATE DATABASE`/`DROP DATABASE`; PG16 supports `WITH (FORCE)`. `VERIFIED` source / `PROPOSED` privilege design. |
| 10 | Safe teardown | After the group finishes (or aborts), close connection pools, drop scratch databases if any, remove the test container/volume/network by exact test label/name, and verify no `hamyar_test_*` database or `hamyar-pg-test-*` container remains. If teardown fails or a scratch database remains, stop and report; do not reuse the environment. | Cleanup is incomplete in several tests; disposable environment must be deterministic. `VERIFIED` cleanup gaps / `PROPOSED` teardown. |

### 5.3 Mandatory protection requirements — fail-fast safeguards (proposed, not implemented)

Current tests rely only on `@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")`; this is insufficient because any PostgreSQL URL, including production/staging, passes. `VERIFIED` (current weakness). The future test execution plan must not rely solely on that prefix check. `PROPOSED` safeguards before any PostgreSQL-gated test starts:

| Threat | Proposed fail-fast safeguard | Enforcement point (future) |
|---|---|---|
| Production database URL | Reject any hostname/authority not on an exact loopback/test allowlist; reject known production/staging hosts and any remote host without explicit owner approval. Require explicit test-only confirmation variable (for example `HAMYAR_PG_TEST_CONFIRM=DISPOSABLE_TEST_ONLY`; name is a proposal) in addition to `HAMYAR_PG_TEST_URL`. | Preflight wrapper/runner before test JVM; fail closed if missing/incorrect. |
| Staging database URL | Same host allowlist and confirmation gate; reject hostnames/DB names containing known environment markers or matching app configuration; no reuse of `.env`-only connection settings. | Preflight + configuration review. |
| Development application database | Deny-list `hamyar` database name and known app containers/ports; require the test database name to match the test-only allowlist (`hamyar_test_*`); verify container/port is the test-only instance; normal test role must not have access to app DB containers/servers. | Provisioning + preflight query/`docker inspect` of exact test container label/name; runner verification. |
| Unexpected database names | Verify `current_database()` matches the exact approved run database name and pattern; reject empty, `postgres`, `hamyar`, or any non-allowlisted name. Allow existing migration scratch names only in the separately authorized migration group on its dedicated server. | Preflight connection check against approved disposable DB; before destructive tests. |
| Missing explicit test-environment confirmation | Require an explicit opt-in confirmation variable (and a marker table/row, for example `hamyar_test_environment` with a run id/token created by provisioning) before any Flyway/DDL/DML test. Refuse to run if marker is absent or mismatched; also verify Postgres 16, non-superuser normal role, and expected server/port. | Future preflight/runner; tests or wrapper must fail fast before JUnit writes. |
| Accidental parallel run | Single-runner lock/port check; refuse a second concurrent run against the same test DB; explicitly prohibit JUnit parallel execution. | Runner lock + documented/verified Maven settings. |
| Migration group blast radius | Separate confirmation gate for migration tests and separate disposable server/container/role with `CREATEDB`; normal test role has no `CREATEDB`; never run migration tests against the shared normal test DB or any app server. | Separate authorization, environment, and runner group. |

**Implementation note:** The current test classes do not contain these guards. Stage C does not modify tests. A future stage must either add owner-approved guards/runner checks (separate authorization) or enforce them externally before execution; until then, PostgreSQL test execution remains restricted and must rely on explicit owner-controlled environment/target verification. `VERIFIED` current gap / `PROPOSED` safeguards.

### 5.4 Migration tests: separate server or separately authorized group?

**Recommendation:** Do both — use a **separate dedicated disposable PostgreSQL 16 server/container** for migration-upgrade tests and treat them as a **separately authorized test group**. `PROPOSED`.

Reasons (`VERIFIED` source facts / `INFERRED` risk):

- They execute `CREATE DATABASE` and `DROP DATABASE ... WITH (FORCE)`, which are server-level destructive operations; a wrong URL/credential could destroy databases on a shared server. `VERIFIED`.
- They require `HAMYAR_PG_TEST_ADMIN_*` credentials with create/drop rights; normal tests should not receive those credentials. `VERIFIED`.
- The Refund test currently expects Flyway version `"41"` while 44 migration files exist; failure/context-startup path can leave a random `hamyar_refund_v32_*` database if teardown does not complete. `VERIFIED`/`INFERRED`.
- Commission test targets V33→V34 explicitly; it tests a specific migration path, not latest-schema integration. `VERIFIED`.
- A separate disposable container/server limits blast radius, allows independent teardown, and keeps normal test credentials least-privileged. `PROPOSED`.

---

## 6. Database Isolation and Cleanup Analysis

### 6.1 Observed isolation model

| Finding | Evidence | Label |
|---|---|---|
| 15 non-migration PG classes all target the same `HAMYAR_PG_TEST_URL` database/schema | Test source `@DynamicPropertySource`; no per-class schema/database naming unless tests create random DBs | `VERIFIED` |
| Migration classes create random scratch DBs on the same server authority | `RefundMigrationUpgradePostgresIntegrationTest` (`hamyar_refund_v32_<uuid>`), `CommissionPolicyMigrationUpgradePostgresIntegrationTest` (`hamyar_commission_v33_<uuid>`) | `VERIFIED` |
| Many PG tests commit data and do not clean up all rows | Classes 4 (third test), 5, 6, 8, 10, 11, 12, 13 have no test-level rollback around committed service/TransactionTemplate/JdbcTemplate writes and no `@AfterEach` DB cleanup; classes 12/13 clean files only | `VERIFIED` source / `INFERRED` data accumulates in shared DB |
| Tests use unique suffix/fixture keys in several classes | E2E/webhook use sequence+UUID; financial/withdrawal/commission/hold use UUID suffixes; AppointmentPaymentHold national IDs derived from random suffix | `VERIFIED` |
| Some PG tests use fixed fixture values | `AttendanceReportPostgresIntegrationTest` seeds fixed emails/national IDs/specialty names each test, relying on per-test rollback; parallel/reuse would collide | `VERIFIED` source / `INFERRED` concurrency hazard |
| Any PG test can target a non-test database if env is mispointed | Gate only checks `jdbc:postgresql:.*`; Flyway/DDL/DML and destructive migration tests follow | `VERIFIED` risk |
| Default H2 tests are isolated from PostgreSQL | H2 in-memory, `create-drop`, Flyway disabled; only AuthLifecycle uses Testcontainers | `VERIFIED` |
| Existing app databases are not safe test targets | Persistent volumes, no host port, app stack containers; not disposable | `VERIFIED` |

### 6.2 Detailed cleanup and concurrency audit: PostgreSQL-backed JaaS tests

#### A. `JaasAttendanceEndToEndAcceptanceTest` — 13 tests, shared DB, `NOT_SUPPORTED`

**Fixture creation (`@BeforeEach seedAVisit`):** creates four users per test (`patient`, `doctorUser`, `otherPatient`, `otherDoctorUser`) with unique `FIXTURE_SEQUENCE` + UUID suffix; creates a specialty, a doctor, a virtual availability slot and room, a confirmed VIRTUAL appointment, and calls `sessionService.openIfVirtual(appointment)` to create the virtual session. It stubs tokens for four identities. Some tests create additional rows (for example `secondVisit(...)` creates another slot/appointment/session for the same doctor/patient; `cancellationReleasesTheRoom` calls `/appointments/{id}/cancel`; some tests may create extra users inside test bodies). `VERIFIED`.

**Transaction behavior:** class has `@SpringBootTest` + `@Transactional(propagation = Propagation.NOT_SUPPORTED)`; all service/MockMvc/JdbcTemplate writes commit to the shared PostgreSQL database. No rollback per test. `VERIFIED`.

**Cleanup method (`@AfterEach cleanVideoFixtures`), exact order:**

1. If `doctor == null`, return immediately (no cleanup). `VERIFIED`.
2. Delete `jaas_participant_connections` where `virtual_session_id` belongs to appointments of this doctor. `VERIFIED`.
3. Delete `jaas_webhook_events` where `idempotency_key like 'e2e-%' OR virtual_session_id in (...)` for this doctor's sessions. Note: the `'e2e-%'` predicate is not scoped to the fixture key or doctor. `VERIFIED`.
4. Query whether any `appointment_cancellations` row exists for this doctor's appointments; **if true, return immediately** (early return). `VERIFIED`.
5. Delete reminders for those appointments. `VERIFIED`.
6. Delete notifications where `entity_type = 'APPOINTMENT'` and `entity_id` is one of those appointments. `VERIFIED`.
7. Delete `virtual_sessions` for those appointments. `VERIFIED`.
8. Delete `appointments` where `rescheduled_from_id` is in those appointments. `VERIFIED`.
9. Delete `appointments` where `doctor_id` is this doctor. `VERIFIED`.
10. Delete `availability_slots` where `doctor_id` is this doctor. `VERIFIED`.
11. Delete `doctors` row; delete `specialties` row. `VERIFIED`.
12. **No deletion of `users` (nor `roles`, `audit_logs`, `appointment_cancellations`) anywhere in this class.** `VERIFIED` (search found no `delete from users`, `userRepository.delete`, `delete from appointment_cancellations`, or audit deletion).

**Early-return consequences involving `appointment_cancellations`:**

- The test `cancellationReleasesTheRoom` calls `PATCH /appointments/{id}/cancel`; cancellation is a committed operation and creates an `appointment_cancellations` row for the appointment. `VERIFIED` from test flow and schema/table reference in cleanup. (The row existence is inferred from the cleanup query and cancellation endpoint; this Stage C did not connect to a DB.)
- When that row exists, cleanup stops at step 4. Connections and `e2e-%` webhook events are already deleted in steps 2–3, but the following remain in the database: `appointment_cancellations`, cancelled appointment and any second visit (`appointment` + `secondVisit`), virtual sessions, reminders, notifications for those appointments, availability slots, doctor, specialty, and all users created by setup/tests. `VERIFIED` from cleanup order / `INFERRED` exact row list.
- Even for tests that do **not** create a cancellation, full cleanup never deletes user rows; at minimum the four setup users per test remain, plus any users created inside tests. `VERIFIED`.
- The early return is clearly intentional to avoid deleting cancellation history protected by foreign keys/audit requirements; it is only safe on a disposable database. `INFERRED`.
- `@AfterEach` runs after a failed assertion under normal JUnit behavior, but cleanup is not transactional/finally-enclosed inside one SQL transaction: each `jdbcTemplate.update` auto-commits separately. If a delete fails (for example FK restriction or interrupted connection), earlier deletes remain and remaining cleanup steps do not run. If the JVM/process is interrupted, no cleanup runs. `VERIFIED` source / `INFERRED` failure behavior.
- The `idempotency_key like 'e2e-%'` deletion is global to the DB, not restricted to the doctor/fixture; a concurrent or prior test with an `e2e-` key could have its events deleted. `VERIFIED` SQL / `INFERRED` concurrency hazard.

#### B. `JaasWebhookPostgresTransactionTest` — 7 tests, shared DB, `NOT_SUPPORTED`

**Fixture creation (`@BeforeEach seedOneVisit`):** creates two users (`patient`, `doctorUser`), one specialty, doctor, slot, appointment, and virtual session per test; unique `fixtureKey = FIXTURE_SEQUENCE + "-" + UUID`; sets probe user id. Seven tests exercise commit/rollback/claim behavior using `claimService`/`processor`/`JdbcTemplate`; some tests call `jdbcTemplate.update` to manipulate `next_attempt_at`/`claimed_at`. `VERIFIED`.

**Transaction behavior:** `@DataJpaTest` + `@Transactional(NOT_SUPPORTED)`; real commits to shared PostgreSQL, no rollback. `VERIFIED`.

**Cleanup method (`@AfterEach cleanWebhookFixtures`), exact order:**

1. If `doctor == null`, return immediately. `VERIFIED`.
2. Delete `jaas_participant_connections` for sessions of this doctor's appointments. `VERIFIED`.
3. Delete `jaas_webhook_events` where `idempotency_key like 'key-pg-tx-<fixtureKey>%' OR virtual_session_id in (...)`; key pattern is fixture-scoped. `VERIFIED`.
4. If `appointment_cancellations` exists for this doctor's appointments, return early. `VERIFIED`.
5. Delete reminders, notifications (APPOINTMENT entity), virtual sessions, rescheduled appointments, appointments by doctor, availability slots, doctor, specialty. `VERIFIED`.
6. **No deletion of users** (two setup users per test remain even after full cleanup). `VERIFIED` (no users/roles/audit/cancellation deletion found).

**Early-return and leftovers:**

- The current 7 test method names (`joinAndStatusCommitTogether`, `connectionIsInvisibleUntilTheAttemptCommits`, `failedHandlerRollsBackTheConnection`, `failedAttemptCanBeRetried`, `staleClaimTokenCannotFinishTheEvent`, `twoWorkersClaimOneRow`, `anotherRoomWritesNoConnection`) do not indicate a cancellation flow; however, the early-return path exists and would leave the appointment/session/reminder/notification/slot/doctor/specialty rows if a fixture has a cancellation (while connections/events were already deleted). `VERIFIED` source / `INFERRED` for future/added tests.
- Even on a clean test, the two users created per test are not deleted; seven tests leave at least fourteen committed user rows per run, plus any rows from failed/interrupted cleanup or failed assertion before cleanup completes. `VERIFIED`/`INFERRED`.
- No transactional rollback protects partial test failures; `@AfterEach` runs on normal assertion failure but cleanup itself is a sequence of autocommit deletes; a failure mid-cleanup or process interruption leaves rows. `VERIFIED` source / `INFERRED`.

#### C. `AttendanceReportPostgresIntegrationTest` — 20 tests, shared DB, rollback

**Fixture creation (`@BeforeEach seedOneFinishedVisit`):** creates users with fixed emails/national IDs, a specialty with fixed suffix based on App ID, doctor, slot/room, confirmed appointment, and completed virtual session; flushes entity manager. It relies on unique constraints not conflicting across tests because each test rolls back. `VERIFIED`.

**Transaction behavior:** `@DataJpaTest` default transactional test; each test runs in a transaction that rolls back, but **Flyway keeps its schema in place** (class Javadoc explicitly says the database must be disposable). `VERIFIED`.

**Cleanup:** no `@AfterEach`; rollback handles DML. Tests `visitWithoutSessionRow` calls `connectionRepository.deleteAll()` and `virtualSessionRepository.deleteAll()` inside the rolled-back test transaction; these are global deletes (not fixture-scoped) and are safe sequentially because of rollback, but hazardous if another test/class runs concurrently on the same shared database. `VERIFIED` source / `INFERRED` concurrency hazard. No early-return cancellation cleanup path in this class. Flyway schema and history remain after the class; fixed fixture values would collide if tests ever committed or if parallel execution occurred. `VERIFIED`/`INFERRED`.

#### D. Other PG classes with committed state / incomplete cleanup (non-video)

The following PG classes do not wrap all tests in rollback and have no DB cleanup hook (or clean only files); they can leave committed rows in the shared `HAMYAR_PG_TEST_URL` database: `AppointmentExpiryPostgresIntegrationTest` (third test), `AppointmentPaymentExpirySchedulerPostgresIntegrationTest`, `AppointmentPaymentHoldPostgresIntegrationTest`, `CommissionPolicyImmutabilityPostgresIntegrationTest`, `DoctorWithdrawalPostgresIntegrationTest`, `FinancialPostgresConcurrencyIntegrationTest`, `MedicalDocumentPostgresIntegrationTest` (files cleaned, DB rows remain), `PrescriptionDocumentPostgresIntegrationTest` (files cleaned, DB rows remain). They generally use UUID suffixes to avoid key collisions, but rows accumulate. `VERIFIED` source / `INFERRED` accumulation.

### 6.3 Cleanup completeness conclusion

- Sequential execution is required for all shared-database PostgreSQL tests. `VERIFIED` risk / `PROPOSED` enforcement.
- Parallel execution must be explicitly prohibited for the shared-DB group; no repository configuration enables parallelism (`backend/pom.xml` has no Surefire/Failsafe parallel/fork configuration; no `junit-platform.properties` exists), but an external runner or JVM property could enable it. `VERIFIED` current config / `INFERRED` external risk.
- Cleanup completeness must be verified before a test environment can be considered reusable. Given the early-return cancellations, undeleted users, global `e2e-%` deletion, and committed rows in multiple classes, the only safe default is to treat every run as using a fresh disposable database/container and recreate/drop it afterward. If any in-place reuse is ever approved, the owner must require post-run verification of fixture leftovers, scratch databases, and restored schema/marker state. `PROPOSED`.
- Do not change cleanup code in Stage C. The early return and fixture-scoped cleanup design should be preserved unless a later authorized change stage explicitly revisits it. `VERIFIED` no changes made.

---

## 7. Concurrency Risks

| Risk | Evidence | Assessment | Label |
|---|---|---|---|
| Parallel JUnit classes/methods on shared DB | 15 PG classes share `HAMYAR_PG_TEST_URL`; no per-class DB/schema isolation; many commit data | Parallel execution can cause fixture collisions, shared-row interference, lock contention, and cleanup deleting another test's data | `VERIFIED` source / `INFERRED` impact |
| No parallel config in repo | No `maven-surefire-plugin` parallel/fork settings in `backend/pom.xml`; no `junit-platform.properties`; JUnit 5 defaults sequential | Sequential is the default, but external runner/system properties must be checked and disabled | `VERIFIED` |
| Global deletes in cleanups | E2E deletes all `jaas_webhook_events` with `idempotency_key like 'e2e-%'` (not fixture-scoped); AttendanceReport calls `connectionRepository.deleteAll()` and `virtualSessionRepository.deleteAll()` | Can remove or lock rows from other tests/classes if parallel or reused; sequential rollback/order matters | `VERIFIED` SQL |
| Committed rows from non-rollback tests | Classes 4 (third test), 5, 6, 8, 10, 11, 12, 13, 16, 17 have committed writes; several have no DB cleanup | Reuse accumulates state; unique suffixes reduce collisions but fixed fixtures and global counts can be affected | `VERIFIED` source / `INFERRED` |
| Migration tests create/drop databases on server | `CREATE DATABASE` and `DROP DATABASE ... WITH (FORCE)` via `/postgres`; random names | Must not run concurrently with other DB activity on that server; wrong credentials/server is destructive; leftover scratch DB risk on failure/interruption | `VERIFIED` source / `INFERRED` |
| Startup Flyway concurrency | Multiple Spring contexts concurrently applying Flyway to same shared DB/schema could race | Another reason to prohibit parallel classes/processes and use fresh DB | `INFERRED` |
| Multiple Maven invocations / test runs | Nothing prevents two local processes from sharing exported `HAMYAR_PG_TEST_URL` | Require single-runner lock/port/database per run and explicit confirmation | `PROPOSED` |
| Testcontainers coexistence | `AuthLifecycleIntegrationTest` starts isolated PG16+Redis containers; not gated by PG env | Safe from shared DB data, but consumes Docker resources/ports; run in its own group with Docker authorized | `VERIFIED` source / `INFERRED` resource risk |
| Feature branch concurrency tests not in working tree | Stage A verified `JaasRoomSettlementConcurrencyTest` and `SessionCallStartConcurrencyTest` exist only on feature branch `4ad5133`/`dcc1c2e`; not in working tree | Current suite has no direct room-settlement/call-start concurrency tests; do not count branch tests as current coverage | `VERIFIED` Stage A / not re-run |
| Test state after failed assertions / interruption | Not all cleanups are in one transaction; no guaranteed process-level teardown hooks in tests; committed writes remain | Stop-and-reset procedure required; verify leftovers before any rerun; recreate DB/container rather than debugging in a dirty shared DB | `INFERRED` from cleanup analysis |

**Explicit concurrency determinations:**

1. **Sequential execution required:** Yes. Run non-migration PostgreSQL tests strictly sequentially in one test process against one fresh disposable database. `PROPOSED`.
2. **Parallel execution explicitly prohibited:** Yes. Do not enable JUnit parallel execution, Surefire forks sharing one DB, or concurrent test commands against the same database/server. `PROPOSED`.
3. **Separate databases/server required:** Migration-upgrade tests require separate random scratch DBs and should use a separate disposable PG server/container and separate authorization; Testcontainers provides its own containers; a fresh database per overall run is required for the shared group. `PROPOSED` / `VERIFIED` scratch DB behavior.
4. **Cleanup completeness verification required before reuse:** Yes. Current cleanup leaves user rows and cancellation-related rows and uses rollback-only/Flyway-persistent schema in places; treat the database/container as single-use unless full reset and post-run verification are approved. `VERIFIED` gaps / `PROPOSED` rule.

---

## 8. Proposed Test Execution Sequence

No group below was executed in Stage C. All are `PROPOSED` steps for a later, separately authorized stage. Run one group at a time, record the baseline before each group, never edit source/config during a test stage, and stop on any stop condition.

### Group 1 — Static inspection and preflight checks

| Field | Plan |
|---|---|
| Prerequisites | Owner authorization; current baseline re-check (`git status`, branch/HEAD/stash); test-count/manifest confirmation; verify no unexpected working-tree change from Stage C snapshot; verify tool availability read-only. |
| Required environment | No test env needed for static inspection. For a future PG preflight, only the approved disposable test environment may be checked; do not connect to app/prod/staging DB. Presence of secret variable names only; never print values. |
| Database impact | None in static step. Future preflight against approved disposable DB is read-only and must verify host/port/database/marker/version/role before any test. `PROPOSED`. |
| External-service dependency | None. |
| Expected isolation | Inspection only; no JVM/npm/Docker start in static step. |
| Stop conditions | Unexpected HEAD/branch/status/diff/stash change; missing tools; missing owner approval; PG target missing confirmation/marker/allowlist; proposed guard checks fail; `.env`/secret inspection would be required. |
| Required regression coverage | Baseline manifest and known-issue list recorded (including `SessionServiceTest` prior error, Refund version assertion, untracked `V43`/test reports). |

### Group 2 — Backend pure unit tests

| Field | Plan |
|---|---|
| Prerequisites | Owner authorization for local test execution; baseline recorded; test runner restricted to pure unit/Mockito classes (exclude Spring, H2, PG, Testcontainers). |
| Required environment | Java 25 (`25.0.4.1`), Maven `3.9.12`/wrapper; no `HAMYAR_PG_TEST_*`; no `JAAS_*`; no Docker needed. |
| Database impact | None. |
| External-service dependency | None; mocks/clock/unit values only. |
| Expected isolation | In-process unit tests, no Spring context/database/network. |
| Stop conditions | Compilation/test command errors; any test starting Spring context/DB/Docker/network; unexpected failures beyond known baseline; secret/env access error. Known `SessionServiceTest.readingInsideTheWindowStartsTheSession` mismatch must be accepted by owner or treated as failure/stop; do not fix code in this stage. |
| Required regression coverage | 43 pure unit + 31 Mockito files / 650 `@Test`: session/JaaS token/service unit, appointment/payment/wallet/auth/notification/reminder/availability service rules, DTO/mapper/entity/route contracts (`EndpointRouteCoverageTest`, `EntityModelTest`, `DtoRulesTest`). |

### Group 3 — Backend H2 tests

| Field | Plan |
|---|---|
| Prerequisites | Owner authorization; Group 2 baseline decision; H2 tests selected explicitly (14 `@DataJpaTest` + 23 `@WebMvcTest` + 2 `@SpringBootTest` H2), excluding `AuthLifecycleIntegrationTest` and all PG-gated classes. |
| Required environment | Java 25/Maven; default `backend/src/test/resources/application.properties`: H2 in-memory, `create-drop`, Flyway disabled; no PG/JaaS env required; no Docker. |
| Database impact | None external; temporary in-memory H2 databases dropped with context/process. |
| External-service dependency | None; Redis/SMTP/external clients mocked; no Gemini/JaaS calls. |
| Expected isolation | Per-process in-memory H2; context caching per test class; tests do not exercise Flyway/PG constraints. |
| Stop conditions | Any connection attempt to non-H2 database or external host; context tries Docker/Testcontainers; test failures outside agreed baseline; unexpected stack trace indicating real network/DB. |
| Required regression coverage | 39 files / 381 `@Test`: controller/security slices, repository queries, webhook/attendance H2 behavior, ticket H2 flow, context load. |

### Group 4 — Frontend Vitest tests

| Field | Plan |
|---|---|
| Prerequisites | Owner authorization; baseline recorded; existing `frontend/node_modules` and `frontend/package-lock.json` present (do not install packages without separate approval). |
| Required environment | Node `v22.22.1`, npm `9.2.0`; happy-dom; no backend, DB, Docker, PG vars, or JaaS credentials. |
| Database impact | None. |
| External-service dependency | None expected; all API calls/Jitsi/media mocked/stubbed. |
| Expected isolation | Single-process Vitest + happy-dom; setup file replaces localStorage; no real browser/media/network. |
| Stop conditions | Any real HTTP request to backend/external Jitsi/JaaS; missing mocked module failure; test failures in JaaS/auth/appointment/booking suites; package install required. Optional `tsc --noEmit` only if separately included/authorized. |
| Required regression coverage | 39 files / 294 source test calls; focus JaaS meeting/AppointmentDetailPage join flow, payment/booking UI, auth/CSRF fetch behavior, notifications/reminders, role routing. Prior saved targeted run (3 files/53 tests/type-check exit 0) is `REPORTED`, not a substitute for current full execution. |

### Group 5 — Testcontainers-based integration tests

| Field | Plan |
|---|---|
| Prerequisites | Explicit owner authorization to let Testcontainers start Docker containers (starting/stopping Docker is prohibited in Stage C); Docker daemon accessible; local `postgres:16-alpine` and `redis:7-alpine` images available (verify read-only before run); separate from Groups 2–4 commands. |
| Required environment | `AuthLifecycleIntegrationTest` only; no `HAMYAR_PG_TEST_URL` or JaaS vars; Docker socket; random host ports; test-profile properties. |
| Database impact | Disposable PostgreSQL 16 and Redis 7 containers only; no shared/external database; schema Flyway-applied inside container. |
| External-service dependency | Docker daemon and local/possibly registry images only; no JaaS/external HTTP. |
| Expected isolation | Strong: per-class containers, fresh random ports, class-scoped lifecycle; 4 tests share container state within the class and container is removed after class. |
| Stop conditions | Docker unavailable (test skips — record as skipped, not pass); image pull/network/resource failure; container startup/leak; test failure; unexpected Docker state change outside test containers. |
| Required regression coverage | Authentication lifecycle, refresh rotation/reuse detection, cookie/CSRF/security endpoints over real HTTP + PostgreSQL + Redis (4 tests). |

### Group 6 — PostgreSQL integration tests (non-migration)

| Field | Plan |
|---|---|
| Prerequisites | Owner authorization; approved disposable PG16 environment per section 5; all normal test env vars provided only to test process; explicit confirmation + marker/allowlist/preflight guard approved/enforced; single runner; no admin vars needed for this group; fresh database per run; no real JaaS/JAAS vars in test process. |
| Required environment | `HAMYAR_PG_TEST_URL`, `HAMYAR_PG_TEST_USERNAME`, `HAMYAR_PG_TEST_PASSWORD` (names only; values set securely by owner/future runner); proposed confirmation variable/marker; Java/Maven; network only loopback test PG. |
| Database impact | Real Flyway V1–V44 schema (including current untracked V43) and DDL/DML; many tests commit rows; E2E/webhook cleanup partial; AttendanceReport schema persists; migration scratch DBs are not part of this group. Must be disposable; drop/recreate after group. |
| External-service dependency | None to JaaS/Gemini/SMTP/Redis; test JaaS values/keys are synthetic/test-only; services mocked where needed. |
| Expected isolation | One shared disposable DB with other classes; sequential only; no parallel; no app DB reuse; Testcontainers class excluded. |
| Stop conditions | Guard/marker/allowlist failure; any target that is not approved disposable PG16; existing non-test data/schema; Flyway migration/validation failure; schema version conflict related to V43/Refund; any test failure (including E2E/webhook/attendance); cleanup/teardown error; leftover scratch or test rows; unexpected parallel process. |
| Required regression coverage | 15 non-migration PG classes / 128 `@Test`: assistant fallback flow/booking, nearby doctors, appointment detail/expiry/payment hold/pending/scheduler, commission policy immutability, doctor withdrawal, financial concurrency, medical/prescription documents, JaaS attendance report/webhook transaction/end-to-end attendance acceptance. |

### Group 7 — PostgreSQL migration-upgrade tests

| Field | Plan |
|---|---|
| Prerequisites | Separate owner authorization; separate disposable PG16 container/server per section 5.4; dedicated admin role with `CREATEDB` (no access to non-test data); all five `HAMYAR_PG_TEST_*` vars; separate migration confirmation guard; resolution/acceptance of Refund version assertion risk. |
| Required environment | `HAMYAR_PG_TEST_URL`, `HAMYAR_PG_TEST_USERNAME`, `HAMYAR_PG_TEST_PASSWORD`, `HAMYAR_PG_TEST_ADMIN_USERNAME`, `HAMYAR_PG_TEST_ADMIN_PASSWORD`; admin connects to `/postgres`; Java/Maven; no JaaS env. |
| Database impact | Creates and drops random databases `hamyar_refund_v32_<uuid>` and `hamyar_commission_v33_<uuid>`; seeds historical data and runs Flyway targets; server-level DDL; must run only on isolated disposable server. |
| External-service dependency | None. |
| Expected isolation | Separate random scratch databases, separate from shared test DB; run sequentially; verify teardown. |
| Stop conditions | Missing admin credentials/confirmation; target not separate disposable server; `CREATE DATABASE`/`DROP DATABASE` privilege error; Refund version assertion `"41"` vs current V44 failure (owner must decide whether to defer or handle in separately authorized change); leftover scratch DB; teardown failure; any test failure. |
| Required regression coverage | Refund V32→current upgrade data/claims; Commission V33→V34 historical policy preservation (2 tests). |

### Group 8 — JaaS mock/webhook regression gate

| Field | Plan |
|---|---|
| Prerequisites | Owner authorization; run offline JaaS slice separately after earlier groups to confirm the current JaaS contract; PG-backed JaaS subset must already have run in Group 6 with PG env or be explicitly marked blocked/skipped. No real JaaS credentials/env. |
| Required environment | Java 25/Maven; no `JAAS_*` variables required (test profile/in-test synthetic keys and secrets only); no real tenant; PG env only if re-running PG-backed subset (recommended not to duplicate; that subset belongs to Group 6). |
| Database impact | None for offline JaaS slice (Mockito/H2/MockMvc); PG-backed subset has the same disposable-DB impact as Group 6 and must use Group 6 environment only. |
| External-service dependency | None; webhook signatures computed locally with test-only secret; token signing uses `TestJaasKeys`; frontend uses mocked Jitsi loader. |
| Expected isolation | In-process H2/web slice with test profile; no Docker; no network. |
| Stop conditions | Any real JaaS URL/script/credential contact; test tries to load `.env`/real tenant; failure in token/signature/webhook/attendance/session regression; known `SessionServiceTest` error not accepted/resolved. |
| Required regression coverage | Offline JaaS files: 4 unit video classes (43 tests), 8 H2 video classes (107 tests), `SessionControllerTest` (7), `JaasWebhookControllerTest` (11), `AttendanceReportControllerTest` (9), `SessionServiceTest` (17, known error), `AttendanceReportServiceTest` (29) — 17 files / 223 `@Test` cross-cutting gate, some already run in Groups 2/3; PG-backed JaaS tests (`AttendanceReportPostgresIntegrationTest` 20, `JaasWebhookPostgresTransactionTest` 7, `JaasAttendanceEndToEndAcceptanceTest` 13) remain in Group 6 and are blocked without PG env. |

### Group 9 — Live JaaS and browser E2E

| Field | Plan |
|---|---|
| Prerequisites | Separate explicit owner authorization; confirmed non-production JaaS test tenant; credentials delivered safely; HTTPS/secure-context setup; public HTTPS webhook endpoint/tunnel if live webhook delivery is required; backend/frontend test stack started under separate authorization; browser automation installed/approved or approved manual two-browser plan with named testers; camera/mic devices or virtual media; disposable PG test DB if backend writes are involved. |
| Required environment | Real test `JAAS_ENABLED=true`, `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY` (PKCS#8), optional `JAAS_DOMAIN`, `JAAS_JWT_TTL_SECONDS`; `JAAS_WEBHOOK_SECRET` if webhook delivery; HTTPS origin; browser/media permissions; PG test env for backend; no production data/secrets. |
| Database impact | Backend PG writes against disposable test DB only; JaaS-side rooms/tokens created in test tenant; webhook events delivered. |
| External-service dependency | JaaS APIs/IFrame/WebRTC/media; optional public webhook tunnel; browser network/DNS. All external calls require explicit authorization. |
| Expected isolation | Test tenant/room only; no production tenant/patient data; temporary rooms/links; teardown/close rooms; test DB reset; no persistent external side effects beyond approved test tenant. |
| Stop conditions | Missing owner authorization/tenant confirmation; any credential not confirmed test-safe; secure context/camera/mic unavailable; browser permission failure; no automation and no approved manual plan; any real patient data exposed; external HTTP request not approved; PG guard failure; test failure in join/auth/token/media/webhook. |
| Required regression coverage | PRD §4.5 scenarios: doctor joins, patient joins same meeting, both communicate, unauthorized users rejected, expired JWT rejected, duplicate requests consistent, webhook updates session, disconnect handled; PRD §9 provider/failover scenarios only where implemented (currently future/partial; not present in working tree). No live verification was performed in Stage C. |

---

## 9. Regression Coverage Matrix

**Status key for this matrix:**

- **Existing test(s):** file/class exists in the current tree. Existence is `VERIFIED`; successful execution is **NOT implied**.
- **Existence known, execution unverified:** test source exists and was listed in section 4, but no current Stage C execution occurred. Only prior saved results are `REPORTED`.
- **Blocked by infrastructure:** PostgreSQL-gated tests cannot run until a disposable PG environment and authorization exist; live browser/JaaS E2E cannot run until tenant/browser prerequisites and authorization exist.
- **Missing:** no corresponding test/harness found in current tree (or only a future/unmerged branch test exists).

**Prior saved run context (`REPORTED`, not rerun in Stage C):**

- Backend targeted command in `PHASE-1-JAAS-AUDIT-REPORT.md`: exit 1, 342 tests, 0 failures, **1 error** (`SessionServiceTest.readingInsideTheWindowStartsTheSession`), 40 skipped (20 `AttendanceReportPostgresIntegrationTest` + 13 `JaasAttendanceEndToEndAcceptanceTest` + 7 `JaasWebhookPostgresTransactionTest`). Selected classes: video tests, `SessionControllerTest`, `SessionServiceTest`, `AttendanceReportControllerTest`, `AttendanceReportServiceTest`, `AppointmentServiceTest`, `PaymentServiceTest`. `REPORTED`.
- Frontend targeted command in the same report: exit 0, 3 files / 53 tests passed (`JaasMeeting.test.tsx` 4, `AppointmentDetailPage.test.tsx` 32, `DoctorBookingPage.test.tsx` 17); type-check exit 0. `REPORTED`.
- All other test classes/39-file frontend suite were not run in that saved run; current execution is `NOT VERIFIED`. `VERIFIED` from saved reports only.

| Area | Existing tests | Missing tests / gaps | Existence known; execution unverified | Blocked by unavailable infrastructure |
|---|---|---|---|---|
| **Appointment lifecycle** | `AppointmentServiceTest` (49), `AppointmentControllerTest` (17), `BookingProposalServiceTest` (7), `BookingProposalServiceCandidateTest` (6), `AppointmentPaymentExpiryProcessorTest` (8), `AppointmentPaymentExpiryServiceTest` (5), `AppointmentPaymentExpirySchedulerTest` (2), `AppointmentPaymentHoldDomainTest` (7), `AppointmentPaymentExpiryPropertiesTest` (5), `AppointmentPaymentPropertiesTest` (3), `AppointmentListQueryTest` (6 H2), `AppointmentMapperTest` (22); PG: `AppointmentDetailPostgresIntegrationTest` (2), `AppointmentExpiryPostgresIntegrationTest` (3), `AppointmentPaymentHoldPostgresIntegrationTest` (2), `AppointmentPendingPaymentPostgresIntegrationTest` (1), `AppointmentPaymentExpirySchedulerPostgresIntegrationTest` (7), `AssistantFallbackPostgresIntegrationTest` (6); frontend `DoctorBookingPage.test.tsx` (17), `AppointmentDetailPage.test.tsx` (32), `usePaymentCountdown.test.tsx` (5), `appointmentService.test.ts` (4). E2E cancellation/reschedule tests inside blocked `JaasAttendanceEndToEndAcceptanceTest`. | Live booking→payment→video browser/API journey; working-tree room-settlement concurrency test (feature branch `JaasRoomSettlementConcurrencyTest`/`SessionCallStartConcurrencyTest` not in working tree, H2-only); full lifecycle across all transitions on PostgreSQL is partial; cancellation/reschedule E2E blocked. | All non-PG appointment tests except `AppointmentServiceTest` (49 passed in prior saved targeted run, `REPORTED`); `AppointmentMapperTest` may be included? not in prior saved selected list; treat unverified. Current full execution unverified. | PG appointment/assistant classes: 21 tests blocked (2+3+2+1+7+6); E2E cancellation/reschedule portions of 13 blocked tests. |
| **Payment functionality** | `PaymentServiceTest` (41), `WalletServiceTest` (7), `WalletPaymentSecurityTest` (23), `PaymentGatewayConfigurationTest` (11), `MockPaymentGatewayTest` (6), `PaymentStatusMigrationTest` (2; SQL-text unit), `CancellationFinancialServiceWalletRefundTest` (6), `RefundClaimServiceTest` (1), `RefundCompletionServiceTest` (7), `RefundOutboxWorkerTest` (3), `RefundQueryServiceTest` (5), `DoctorWithdrawalServiceTest` (8), `FinancialLedgerLockOrderTest` (2), `CommissionPolicyServiceTest` (10), `AdminServiceTest` (11, auth/admin-adjacent); PG: `FinancialPostgresConcurrencyIntegrationTest` (42), `DoctorWithdrawalPostgresIntegrationTest` (6), `CommissionPolicyImmutabilityPostgresIntegrationTest` (11), `RefundMigrationUpgradePostgresIntegrationTest` (1), `CommissionPolicyMigrationUpgradePostgresIntegrationTest` (1), appointment payment PG classes (overlap above); frontend `WalletPage.test.tsx` (6), `DoctorPricingPage.test.tsx` (16), payment parts of `AppointmentDetailPage.test.tsx`. | Real external payment gateway is not configured/tested (mock gateway by design; outside current scope); live browser payment→video flow; `RefundMigrationUpgradePostgresIntegrationTest` has stale version assertion `"41"` vs 44 migrations; migration path coverage only V32→current/V33→34, not every migration step; no combined video-payment live E2E. | All non-PG payment/wallet/refund tests except `PaymentServiceTest` (41 passed in prior saved targeted run, `REPORTED`); current run unverified. | PG financial/withdrawal/commission/migration/appointment-payment classes: 74 tests across 9 classes (including overlapping appointment classes; 42 Financial + 6 DoctorWithdrawal + 11 CommissionImmutability + 1 RefundMigration + 1 CommissionMigration + 2 Hold + 1 Pending + 7 Scheduler + 3 Expiry; migration group separately authorized). |
| **Authentication** | `AuthServiceTest` (20), `AuthControllerTest` (16), `JwtAccessTokenIssuerTest` (12), `JwtRefreshTokenIssuerTest` (9), `AuthCookieServiceTest` (5), `OtpServiceTest` (2), `AccessTokenStoreTest` (3), `AccessTokenStoreFailureTest` (2), `RefreshRotationTest` (5), `JwtAuthenticationFilterTest` (1), `JwtSecretGuardTest` (4), `CsrfProtectionTest` (9), `CsrfTokenSyncTest` (4), `SecurityCorsTest` (8), `SecurityProdCookieTest` (2), `AdminAuthorizationTest` (5), `AuthMapperTest` (4); Testcontainers `AuthLifecycleIntegrationTest` (4); frontend `LoginWireframe.test.tsx` (4), `RegisterWireframe.test.tsx` (4), `PasswordResetWireframe.test.tsx` (3), `authHttpIntegration.test.ts` (12), `authService.test.ts` (12). | Real JaaS-side rejection of expired/forged/stolen tokens; live browser cookie/CSRF/Jitsi flow; no PostgreSQL non-container auth test class (Testcontainers covers real PG+Redis lifecycle); auth behavior with production secret configuration not run. | All auth unit/web/Testcontainers tests unverified in current Stage C; none was in prior saved targeted run. Testcontainers requires Docker authorization and was not executed. | Live browser/JaaS auth tests blocked; Testcontainers is not blocked by `HAMYAR_PG_TEST_URL` but needs Docker authorization (Docker is available). |
| **Existing JaaS behavior** | 15 video test classes / 190 `@Test` (150 offline across 4 unit + 8 H2 + 3 PG/integration? precisely: 4 unit 43, 8 H2 107, 3 PG 40), `SessionControllerTest` (7), `SessionServiceTest` (17; known error), `AttendanceReportControllerTest` (9), `AttendanceReportServiceTest` (29 H2); frontend `JaasMeeting.test.tsx` (4), `AppointmentDetailPage.test.tsx` (32, JaaS join subset); `jitsiExternalApi.ts` loader is mocked, no direct test. | Direct tests for `jitsiExternalApi.ts` (script URL/caching/failure/retry); working-tree room-settlement concurrency tests absent (branch-only H2 tests); live JaaS token/room/IFrame; webhook updating `virtual_sessions` status on join/leave is not found in video services (only status filtering/event status updates) and is untested; `SessionServiceTest` known mismatch. | All offline JaaS tests except `SessionServiceTest` were in the prior saved targeted run (video tests + SessionController + AttendanceReportController + AttendanceReportServiceTest), reported passing except `SessionServiceTest` error; current execution unverified. PG-backed 3 video classes blocked. | 40 video PG tests: `AttendanceReportPostgresIntegrationTest` 20, `JaasWebhookPostgresTransactionTest` 7, `JaasAttendanceEndToEndAcceptanceTest` 13; live JaaS/browser all blocked. |
| **Notifications** | `NotificationServiceTest` (6), `NotificationControllerTest` (5), `NotificationMapperTest` (2), `ReminderServiceTest` (33), `ReminderDispatchSchedulerTest` (6), `ReminderControllerTest` (7), `ReminderMapperTest` (7); notification assertions inside PG appointment tests (blocked); frontend `NotificationsPage.test.tsx` (3), `RemindersPage.test.tsx` (7). | No dedicated PostgreSQL notification/reminder integration test class; real SMTP delivery not tested (logging stub/Mailpit is app infrastructure, not test env); cross-instance scheduler duplicate delivery not tested; notification privacy/log-redaction test not found. | All offline notification/reminder tests unverified in current Stage C (not in prior saved targeted run). | Notification assertions inside blocked PG appointment tests; live email/notification browser flow blocked. |
| **Availability and scheduling** | `AvailabilitySlotServiceTest` (9), `AvailabilitySlotControllerTest` (8), `FirstAvailableSlotQueryTest` (3 H2), `DoctorServiceTest` (12), `NearbyDoctorsPostgresIntegrationTest` (4 PG), slot/booking portions of `AppointmentServiceTest` (49), `AppointmentExpiryPostgresIntegrationTest` (3 PG), `AppointmentPaymentHoldPostgresIntegrationTest` (2 PG), `AppointmentPendingPaymentPostgresIntegrationTest` (1 PG), `AppointmentPaymentExpirySchedulerPostgresIntegrationTest` (7 PG); frontend `DoctorBookingPage.test.tsx` (17), `DoctorPricingPage.test.tsx` (16), `DoctorProfilePage.test.tsx` (21), `MySchedulePage.test.tsx` (1). | Feature-branch `4ad5133` availability-slot validation/locking changes and their tests are absent from working tree; no direct PG schedule-slot lock concurrency test in working tree (appointment expiry concurrency only); no live schedule/calendar E2E. | All offline availability/doctor tests except prior-run `AppointmentServiceTest` (49, `REPORTED`) are unverified; PG slot tests blocked. | `NearbyDoctorsPostgresIntegrationTest` 4 + appointment PG classes covering slots/expiry/hold/pending/scheduler (15 tests; overlapping lifecycle count) blocked; E2E cancellation/reschedule blocked. |
| **Session creation and room assignment** | `SessionServiceTest` (17; known error), `SessionControllerTest` (7), `JaasRoomServiceTest` (7 Mockito; URL/rotation logic), `JaasTokenIssuerTest` (16), `JaasSignatureVerifierTest` (15), `JaasRoomBindingHandlerTest` (13 H2), `JaasAttendanceEndToEndAcceptanceTest` (13 PG: token/same-room/cancel/reschedule checks blocked), `AppointmentMapperTest` (22 maybe maps session info), frontend `JaasMeeting.test.tsx` (4), `AppointmentDetailPage.test.tsx` (32, join flow mocked Jitsi/API). | Working-tree concurrency-safe room settlement test absent (feature branch `JaasRoomSettlementConcurrencyTest`, `SessionCallStartConcurrencyTest` not present; branch tests H2-only); direct `jitsiExternalApi` loader tests absent; no live JaaS room/token/IFrame verification; no real doctor/patient join or communication; `SessionServiceTest` fails by source/saved evidence; `virtual_sessions` call-start fields/V43 unused in working-tree entity (feature branch only). | Offline tests in this area were included in prior saved targeted run (video tests, SessionController, SessionService, frontend JaasMeeting/AppointmentDetailPage) and are `REPORTED` pass except `SessionServiceTest` error; current execution unverified. | `JaasAttendanceEndToEndAcceptanceTest` (13) and `AttendanceReportPostgresIntegrationTest` (20) token/room/report portions blocked; live JaaS/browser blocked. |
| **Webhook processing and attendance reporting** | Offline: `JaasSignatureVerifierTest` (15), `JaasWebhookControllerTest` (11), `JaasWebhookIntakeServiceTest` (3), `JaasWebhookProcessingTest` (9), `JaasWebhookProcessingSchedulerTest` (5), `JaasWebhookProcessingStateServiceTest` (11), `JaasRoomBindingHandlerTest` (13), `JaasParticipantIdentityTest` (19), `JaasParticipantConnectionTest` (13), `JaasAttendanceServiceTest` (26), `JaasConnectionDurationServiceTest` (13), `AttendanceReportServiceTest` (29), `AttendanceReportControllerTest` (9); PG: `AttendanceReportPostgresIntegrationTest` (20), `JaasWebhookPostgresTransactionTest` (7), `JaasAttendanceEndToEndAcceptanceTest` (13). | Live JaaS webhook delivery and webhook signature from real provider; updating `virtual_sessions` state on join/leave (PRD 4.3) not found as an implemented webhook behavior; cleanup leftovers (users/early-return cancellation rows) unverified for reuse; PG-backed transaction/attendance tests skipped; no browser attendance UI test. | Offline webhook/attendance tests included in prior saved targeted run (video.*Test, SessionControllerTest, SessionServiceTest, AttendanceReportControllerTest, AttendanceReportServiceTest) reported pass except `SessionServiceTest` error; current execution unverified. | All 40 PG-backed JaaS/webhook/attendance tests blocked by missing `HAMYAR_PG_TEST_URL`/disposable DB and authorization. |

**Scope note:** PRD §4.5 scenarios that require two-party communication, live JaaS token rejection, live webhook delivery, and disconnect/reconnect have no live or browser coverage. The 17 PRD §9 multi-provider scenarios mostly relate to future phases; `Testing-Strategy.md` identifies many as partial or must-be-written, and current code/tests do not implement provider selection/failover/reconnect. No implementation work is proposed in Stage C.

---

## 10. Authorization Matrix

**No authorization is granted by this Stage C task.** Each future activity requires explicit owner approval. Credentials must never be printed or committed; test values must be non-production and test-only. `VERIFIED` governance requirement from `backend/docs/project_instructions.md` and PRD §13.

| Activity | Authorized by Stage C? | Exact owner decision(s) required before activity | Required conditions / evidence before start |
|---|---|---|---|
| **Read-only repository/environment inspection** (baseline/status/list files; read source/docs/tests; env names only; read-only Docker inspection) | **Only Stage C read-only scope**; no further authorization beyond a new owner request | Owner confirms scope of any further read-only inspection; decides whether new reports may be written; confirms no secret contents will be read | No database connection, no tests/builds, no Docker changes, no Git state changes, no `.env` contents; report-only write permission if requested |
| **Local test execution without external services** (backend pure unit/Mockito and H2/WebMvc/SpringBoot H2; frontend Vitest; optional type-check; no Docker/DB/external network) | **No** | 1) Owner explicitly authorizes a later test-execution stage; 2) Owner approves exact test groups/commands and current dirty working tree (31 modified, 17 untracked after this report) as the test baseline; 3) Owner decides whether known `SessionServiceTest.readingInsideTheWindowStartsTheSession` error is accepted as a known failure or whether test execution waits for a separate approved fix stage (Stage C does not authorize code/test edits); 4) Owner confirms no package installs and no external network; 5) Owner approves whether `tsc --noEmit` is included; 6) Owner specifies reporting/evidence retention for test outputs | Baseline recorded; Java 25/Maven/Node/npm present; `node_modules`/lockfile present; test profile confirms H2/create-drop/Flyway off; no `JAAS_*`/`HAMYAR_PG_TEST_*` values passed; stop rules accepted; no source/config edits during stage |
| **Starting a disposable PostgreSQL test environment** | **No** | 1) Owner approves starting a test-only PostgreSQL 16 container/server (or equivalent isolated disposable server); 2) Owner approves exact image (`postgres:16-alpine` recommended), container/network/volume policy (ephemeral/no named volume), loopback host port, database/role naming, and teardown procedure; 3) Owner approves how test credentials are generated/passed without exposing them and confirms they are not reused from app `.env` files; 4) Owner confirms app containers/volumes are not modified; 5) If remote/server rather than local Docker, owner approves host/security/network scope | Approved environment is PostgreSQL 16 with `btree_gist`; separate from `hamyar-hibernate-db-1`/`hamyar-presentation-db-1`; loopback-only port; no persistent volume; teardown plan; explicit confirmation gate/marker design accepted; no app database referenced |
| **PostgreSQL integration tests** (15 non-migration classes / 128 tests, including JaaS PG attendance/webhook/E2E) | **No** | 1) Owner approves the disposable PG environment from the row above; 2) Owner approves the three normal test variable names and values set securely in the test process; 3) Owner approves fail-fast protection design/enforcement (explicit confirmation, host/port allowlist, DB-name allowlist, server marker/version/role check) and decides whether implementing code guards is a separate authorized change or an external runner/preflight check is used; 4) Owner approves sequential single-runner execution and prohibits parallel/JUnit parallel; 5) Owner accepts that tests run Flyway and some classes commit rows/leave fixture rows, and approves fresh disconnect/recreate teardown; 6) Owner confirms no real JaaS env in the test process | All guard/preflight checks pass; target is fresh disposable PG16 DB; no app/staging/prod URL; single runner; admin variables not present for this group; stop conditions and reset procedure accepted; no cleanup code changes assumed |
| **Migration-upgrade tests requiring administrative privileges** (`RefundMigrationUpgradePostgresIntegrationTest`, `CommissionPolicyMigrationUpgradePostgresIntegrationTest`) | **No** | 1) Owner separately approves migration test execution; 2) Owner approves a separate disposable PG16 server/container and dedicated admin role (prefer `CREATEDB`, not superuser; no access to non-test data); 3) Owner approves all five test variable names including `HAMYAR_PG_TEST_ADMIN_USERNAME`/`HAMYAR_PG_TEST_ADMIN_PASSWORD` and secure provisioning; 4) Owner approves destructive `CREATE DATABASE`/`DROP DATABASE ... WITH (FORCE)` on that isolated server only; 5) Owner decides whether to run Refund test despite its `"41"` vs current V44 version-assertion conflict or defer it pending a separately authorized change/review; 6) Owner approves teardown/verification of no leftover `hamyar_refund_v32_*`/`hamyar_commission_v33_*` DBs | Separate disposable server/container confirmed; separate migration confirmation gate; admin credentials scoped only to that server; normal test role lacks `CREATEDB`; fresh environment; teardown plan; owner decision on known version assertion documented |
| **Live JaaS API calls** (tokens, room/tenant operations, backend/frontend pointing to real JaaS) | **No** | 1) Owner explicitly authorizes external JaaS API calls in a later stage; 2) Owner confirms a non-production/test JaaS tenant and provides test credentials securely (`JAAS_ENABLED=true`, `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY`, optional domain/TTL); 3) Owner approves test room creation/token issuance, rate/cost limits, data/room cleanup, and authorized operator(s); 4) Owner approves starting any backend/frontend services needed for live testing and their isolation from app/production data; 5) Owner confirms no production tenant/patient data is used | Test tenant confirmation; credentials present only in approved secret mechanism (not printed/committed); external-call scope/limits documented; backend/frontend test stack configured with disposable test DB; live run has rollback/cleanup plan |
| **Live webhook delivery** (real JaaS webhook events delivered to a reachable endpoint) | **No** | 1) Owner explicitly authorizes live webhook delivery and configures the test tenant webhook; 2) Owner provides `JAAS_WEBHOOK_SECRET` securely and approves a public/HTTPS test endpoint or tunnel (for example an approved temporary tunnel); 3) Owner approves inbound/outbound traffic, tunnel lifetime, test room/event scope, and cleanup of tunnel/tenant webhook configuration; 4) Owner confirms no production webhook endpoint/secret is used | Test tenant webhook configured only for approved test endpoint; secret not printed/committed; HTTPS endpoint reachable; test database disposable and teardown ready; no unapproved external requests |
| **Real-browser and two-participant media testing** (real Jitsi IFrame/WebRTC, camera/mic) | **No** | 1) Owner explicitly authorizes real-browser testing and chooses browser automation (Playwright/Cypress or equivalent) or an approved manual two-browser verification plan with named testers; 2) Owner approves installing browser automation dependencies/browsers if automated (package installation is prohibited now and needs separate authorization); 3) Owner approves HTTPS/secure-context setup (local certificate/domain or approved tunnel) and two independent participant sessions; 4) Owner approves camera/mic use (physical or virtual media), browser permissions, and privacy/consent handling; 5) Owner approves test tenant credentials/webhook prerequisites from the rows above; 6) Owner defines pass/fail evidence and screenshot/recording retention without PII | Approved tooling/manual plan; secure context verified; two sessions and camera/mic available; test tenant only; disposable test DB if backend writes; explicit external-call authorization; no production/patient data |

**Governance boundary:** No push, merge, commit, branch switch, rebase, migration change, test/config modification, or infrastructure preparation is authorized by Stage C. The owner must separately authorize any later change stage if safeguards or test fixes are needed. `VERIFIED` PRD §13/project instructions.

---

## 11. Blocking Prerequisites

### 11.1 Blocking all test execution

1. **Explicit owner review and test-execution authorization** for a later stage, with exact groups/commands and acceptance of the current dirty working tree. No Stage D or execution is authorized now. `BLOCKED` (approval).
2. **Decision on known working-tree failure:** `SessionServiceTest.readingInsideTheWindowStartsTheSession` has a source-level contract mismatch and prior saved error. Owner must decide whether offline execution proceeds with a documented known failure or waits for a separately authorized fix. `VERIFIED` mismatch / `BLOCKED` decision.
3. **Working-tree disposition/contract ambiguity** from Stage A: disabled-JaaS behavior (`503`/`updateLink`), `room` vs `roomName`, untracked `V43` vs tracked `V44`, feature branch divergence, and stashes remain unresolved. Test expectations depend on which contract is authoritative. `VERIFIED` Stage A facts / `BLOCKED` decision.

### 11.2 Blocking PostgreSQL integration tests (15 non-migration classes)

1. No dedicated disposable PostgreSQL test environment is running; only app DB containers (persistent, no host port) and an exited validation container exist. `VERIFIED`.
2. All required variable names are absent from the current process environment: `HAMYAR_PG_TEST_URL`, `HAMYAR_PG_TEST_USERNAME`, `HAMYAR_PG_TEST_PASSWORD`. `VERIFIED`.
3. No fail-fast guard exists beyond `jdbc:postgresql:.*`; owner must approve the safeguard design/enforcement and decide whether adding guards is a separate authorized change or an external preflight wrapper is used. `VERIFIED` gap / `BLOCKED` approval.
4. No owner approval to start a test container/server or use loopback port/ephemeral storage; teardown and target-verification plan must be approved. `BLOCKED`.
5. `RefundMigrationUpgradePostgresIntegrationTest` (migration group) has a likely `"41"` vs V44 version assertion failure; even though it is in the migration group, it also affects confidence in shared schema/version assumptions and must be clarified before migration testing. `VERIFIED` source / `INFERRED` failure.
6. Current tests require `btree_gist`; the test database must permit/enable it (V1 migration runs `CREATE EXTENSION IF NOT EXISTS btree_gist`), so the role/privilege setup or extension pre-provisioning must be decided. `VERIFIED` migration fact / `BLOCKED` environment setup.

### 11.3 Blocking migration-upgrade tests

1. `HAMYAR_PG_TEST_ADMIN_USERNAME` and `HAMYAR_PG_TEST_ADMIN_PASSWORD` are absent; a dedicated admin role with create/drop database rights on a separate disposable PG16 server/container is not provisioned. `VERIFIED`.
2. Separate owner authorization for destructive `CREATE DATABASE`/`DROP DATABASE ... WITH (FORCE)` is missing. `BLOCKED`.
3. Refund version assertion mismatch (`"41"` vs latest V44) requires owner decision; Commission test targets only V33→V34. `VERIFIED` source / `BLOCKED` decision.
4. Teardown/leftover-DB risk on failure/interruption must be addressed by separate server/container and verification. `INFERRED` risk / `BLOCKED` approval.

### 11.4 Blocking Testcontainers group

1. Docker is available (`29.9.3`, Compose `v5.7.0`, local `postgres:16-alpine` observed in Stage B; Stage C read-only state shows app containers and stopped validation container). `VERIFIED`.
2. Starting containers via Testcontainers is not authorized by Stage C and must be approved for the Testcontainers group; image availability for both PG16 and Redis may require pull/network if not local. `BLOCKED` authorization / `PARTIALLY VERIFIED` images.

### 11.5 Blocking offline JaaS mock tests

- No PostgreSQL/external JaaS is required for the offline JaaS slice; test-only keys/secrets are in source/test setup. The main blockers are owner test-execution authorization and the `SessionServiceTest` known mismatch decision. `PARTIALLY VERIFIED`.
- PG-backed JaaS/webhook tests (3 classes / 40 tests) are blocked by the PostgreSQL prerequisites above. `BLOCKED`.

### 11.6 Blocking live JaaS and browser E2E

1. No test JaaS tenant confirmation/credentials in process env (`JAAS_ENABLED`, `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY`, optional `JAAS_DOMAIN`/`JAAS_JWT_TTL_SECONDS`). `.env`/`backend/.env` contents unknown and not read. `BLOCKED`.
2. No `JAAS_WEBHOOK_SECRET`/public HTTPS webhook endpoint or approved tunnel for live webhook delivery. `BLOCKED`.
3. No browser automation dependency/configuration or approved manual two-browser test plan. `NOT VERIFIED` / `BLOCKED`.
4. No HTTPS/secure-context setup, camera/mic permission/device setup, or two independent participant sessions. `NOT VERIFIED` / `BLOCKED`.
5. No explicit owner authorization for external JaaS calls, token/room creation, or inbound webhook delivery. `BLOCKED`.

### 11.7 Non-blocking observation

Local tooling needed for offline tests is present (`java` 25.0.4.1, Maven 3.9.12, Node 22.22.1, npm 9.2.0, `frontend/node_modules`, `frontend/package-lock.json`). Stage C did not run them. `VERIFIED` availability / `NOT VERIFIED` execution.

---

## 12. Unresolved Questions

1. **Working-tree disposition / contract authority:** Should test execution use the current mixed working tree exactly as-is, or wait for owner disposition of the 31 modified/16 untracked files and the feature branch? Which contract is authoritative: disabled-JaaS `503` + `updateLink` always `422`, `roomName` rename, and untracked `V43` vs feature-branch `room`/call-start? `VERIFIED` ambiguity from Stage A.
2. **Known `SessionServiceTest` failure:** Is `readingInsideTheWindowStartsTheSession` expected to fail on the current tree, and should offline test execution record it as a known failure, or wait for a separately authorized fix stage? `VERIFIED` source mismatch / `BLOCKED` owner decision.
3. **Refund migration version assertion:** `RefundMigrationUpgradePostgresIntegrationTest` expects Flyway current version `"41"` while 44 migration files (`V1`–`V44`) exist and no Flyway target property is configured. Is this a stale test, is there an external Flyway target mechanism not found, or should the test be deferred/updated in a separately authorized change? `VERIFIED` source facts / `INFERRED` failure risk.
4. **Disposable PostgreSQL environment choice and ownership:** Should the owner provide a local ephemeral Docker container (`postgres:16-alpine`), a remote disposable PostgreSQL 16 server, or both for migration tests? Who generates/provides credentials and confirms they are not reused from `.env` files? `BLOCKED` decision.
5. **Safeguard implementation placement:** The current tests have no safety guards beyond the JDBC URL regex. Should fail-fast guards be implemented in a later separately authorized code-change stage (which Stage C does not propose in detail), or enforced by an owner-approved external preflight/runner wrapper without changing tests? `PROPOSED` options / `BLOCKED` decision.
6. **Admin privilege scope:** Is `CREATEDB` on a dedicated disposable server sufficient without superuser? How will the admin role be isolated from app/prod databases? `PROPOSED` / `BLOCKED` approval.
7. **Migration test grouping:** Should the two migration-upgrade tests be deferred entirely until the Refund assertion and admin server setup are settled, or run as a separate approved group with expected failures documented? `BLOCKED`.
8. **`.env`/`backend/.env` contents:** They exist but were not read; are they test-safe, app-dev-only, or production credentials? What approved secret-handling process will check/use test credentials without printing values? `UNKNOWN`.
9. **JaaS live scope:** Does the owner want manual two-browser verification or automated browser testing (which would require installing browser tooling in a separately authorized dependency step)? Which test tenant and webhook delivery method will be used? `BLOCKED` decision.
10. **Camera/mic and secure context:** Are physical camera/mic devices available for two participants, or are virtual media devices acceptable? What HTTPS/local-domain setup is approved for the frontend? `NOT VERIFIED` / `BLOCKED`.
11. **Test environment reuse:** Is fresh disposable DB/container per run mandatory (recommended), or will the owner ever approve in-place reuse after verifying cleanup completeness? `PROPOSED` recommendation / decision required.
12. **Cleanup behavior:** Should the intentional early return for `appointment_cancellations` and the non-deletion of users remain as-is for disposable-DB runs, or be revisited in a later separately authorized change stage? Stage C does not change them. `VERIFIED` behavior / owner decision.
13. **JaaS token/webhook test scope:** Should live E2E validate only join/media, or also real JaaS rejection of expired/forged tokens, live webhook delivery, and session-state updates? PRD 4.5/4.3 coverage is currently incomplete. `VERIFIED` gaps / owner scope decision.
14. **Prior saved results:** Are earlier saved pass results (342 tests/1 error/40 skipped backend; 53 frontend tests/type-check exit 0) acceptable as prior context only, or must every non-PG test be rerun fresh after owner authorization? Stage C did not rerun them; current status is unverified. `REPORTED`.

---

## 13. Final Recommendation and Readiness Conclusion

### 13.1 Readiness summary

| Area | Readiness | Evidence | Blocking prerequisite |
|---|---|---|---|
| Static/preflight planning | `VERIFIED` ready as plan only | Baseline, source inventory, cleanup/concurrency analysis complete; only Stage C report created | Owner review; future execution authorization |
| Backend pure unit tests (74 files / 650 `@Test`) | `PARTIALLY VERIFIED` | Java 25/Maven 3.9.12; Mockito/JUnit tests self-contained; known `SessionServiceTest` error in prior saved run; not run in Stage C | Owner authorization; decision on known failure/working tree; no code edits in test stage |
| Backend H2/web tests (39 files / 381 `@Test`) | `PARTIALLY VERIFIED` | Test profile H2/create-drop/Flyway off; no PG/Docker/external; `AuthLifecycleIntegrationTest` must be excluded from H2 group | Owner authorization; explicit group selection/stop conditions; accept no Flyway/PG coverage |
| Frontend Vitest tests (39 files / 294 source test calls) | `PARTIALLY VERIFIED` | Vitest/happy-dom setup, node_modules/lockfile present, API/Jitsi/media mocked; prior 53-test targeted run reported pass; not run in Stage C | Owner authorization; no installs/network; decide optional type-check |
| Testcontainers (`AuthLifecycleIntegrationTest`, 4 tests) | `PARTIALLY VERIFIED` | Only Testcontainers class; PG16/Redis images; class-scoped containers; Docker available; not run/started in Stage C | Explicit Docker/Testcontainers authorization; image/port/resource check; teardown verification |
| PostgreSQL integration tests (non-migration, 15 classes / 128 `@Test`) | `BLOCKED` | All 17 PG classes gated by absent `HAMYAR_PG_TEST_URL`; disposable PG16 env absent; weak regex-only gate; cleanup/leftover issues; shared DB needs sequential run | Approved fresh disposable PG16 DB, 3 normal env vars securely provided, fail-fast guards/confirmation/marker, sequential runner, teardown, owner authorization |
| PostgreSQL migration-upgrade tests (2 classes / 2 `@Test`) | `BLOCKED` | Require all five vars including admin; create/drop scratch DBs with `WITH (FORCE)`; Refund expects version 41 while 44 migrations exist; no admin server/creds | Separate disposable PG16 server/container + dedicated admin role/creds, separate authorization, Refund version conflict decision, teardown verification |
| JaaS mock/webhook tests (offline) | `PARTIALLY VERIFIED` | Local HMAC/test keys, MockMvc/Mockito/H2; no external JaaS required; prior targeted run reported pass except known `SessionServiceTest` error; not run in Stage C | Owner authorization; known failure decision; explicit offline-only run (no real JaaS env) |
| JaaS PG-backed webhook/attendance/E2E (3 classes / 40 `@Test`) | `BLOCKED` | `AttendanceReportPostgresIntegrationTest` (20), `JaasWebhookPostgresTransactionTest` (7), `JaasAttendanceEndToEndAcceptanceTest` (13) PG-gated; cleanup early-return/users leftover; shared DB | Same PG16 disposable DB and authorization as PG integration; cleanup/completeness verification; sequential run |
| Browser E2E | `NOT VERIFIED` / `BLOCKED` | No Playwright/Cypress/Puppeteer/Selenium, no e2e harness, no HTTPS secure-context setup, no camera/mic test | Owner scope decision, approved tooling/manual plan, HTTPS setup, browser/media infrastructure, authorization |
| Live JaaS / two-participant video testing | `BLOCKED` | All `JAAS_*` names absent from process env; `.env` not read; no webhook public endpoint; no two-browser/camera/mic setup; no external calls made | Confirmed non-production test tenant/credentials, optional webhook secret + HTTPS endpoint/tunnel, explicit external-call authorization, two-browser/media verification, disposable test DB |

### 13.2 Recommended next steps (no implementation, no execution in Stage C)

1. **Owner review of this Stage C report.** Confirm scope and authorize only the specific next activity. `PROPOSED`.
2. **Decide the offline baseline first:** authorize Groups 1–4 (backend pure unit/H2 and frontend Vitest) without Docker/DB/external JaaS, after deciding how to handle the known `SessionServiceTest` error and the working-tree contract/`V43` ambiguity. These groups do not require secrets or external services, but still need explicit execution authorization. `PROPOSED`.
3. **Separately decide Testcontainers authorization** (Group 5) for `AuthLifecycleIntegrationTest` because it starts Docker containers; keep it out of broad default test commands until approved. `PROPOSED`.
4. **Separately decide and provision a disposable PostgreSQL 16 test environment** with section 5 safeguards (loopback port, ephemeral storage, dedicated DB/role, explicit confirmation/marker/allowlist, sequential run, teardown verification), then authorize Group 6 non-migration PG tests. If safeguards require code/test changes, treat that as a separate, explicitly authorized change stage; Stage C does not implement or propose implementation details. `PROPOSED`.
5. **Separately decide migration-upgrade test approach:** prefer a separate disposable PG16 container/server + dedicated admin role; first resolve/accept the Refund version-assertion conflict; never share the admin role or server with non-test data. `PROPOSED`.
6. **Run Group 8 as a focused offline JaaS regression gate** after owner authorization, and keep PG-backed JaaS webhook/attendance/E2E verification in Group 6 with the disposable database; never point any JaaS test at a real tenant unless Group 9 is separately authorized. `PROPOSED`.
7. **Defer Group 9 live JaaS/browser E2E** until a test tenant, explicit external-call authorization, webhook endpoint/secret if required, browser tooling or approved manual plan, HTTPS/secure context, and camera/mic setup exist. `BLOCKED`.

### 13.3 Final safety statement

- **No test or build was run** in Stage C. `VERIFIED`.
- **No database connection was made.** `VERIFIED`.
- **No Docker state was changed** (no container/service started, stopped, created, or removed; only read-only inspection). `VERIFIED`.
- **No external service, JaaS endpoint, or webhook was contacted.** `VERIFIED`.
- **No source or configuration file was modified** (no source, tests, config, environment, or existing documentation changed). `VERIFIED`.
- **No Git state was changed** (no stage, commit, branch, merge, rebase, stash, checkout, reset, clean, restore, or cherry-pick operation). `VERIFIED`.
- **No secret value was read or printed** (`env` names were checked without values; `.env`/`backend/.env` contents were not read; synthetic test-only values are not reproduced in this report). `VERIFIED`.
- **No file other than the Stage C report was created:** `PHASE-0-STAGE-C-TEST-SAFETY-AND-EXECUTION-PLAN.md`.
- **No authorization is granted** for test execution, PostgreSQL setup, migration tests, live JaaS, browser/media testing, code/config changes, pushing, or merging. Do not start Stage D, implement any recommendation, execute tests, prepare infrastructure, or push/merge without explicit owner review and approval. `VERIFIED`.
