# Phase 0 — Final Baseline Refresh & Environment Readiness Audit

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
**Mode:** Read-only. No source code, migration, configuration, database, branch, or test state was changed. No `git fetch`, pull, checkout, reset, stash, rebase, merge, cherry-pick, or push was run. No test was rerun. No database connection was made. No external JaaS API was called. Only this report was created.

**Labels**

| Label | Meaning in this report |
|---|---|
| `VERIFIED` | Observed directly in the current working tree, Git database, environment, Docker state, or saved files during this audit. |
| `REPORTED` | Recorded in an earlier report or saved test output; not rerun here. |
| `INFERRED` | A conclusion from code, Git history, or a read-only merge simulation; not reproduced by an executed test or runtime check. |
| `UNKNOWN` | Not established because the required environment, credential, database connection, or external service was unavailable. |

**Snapshot note:** All repository evidence below was captured **before** this report was created: **31 modified tracked files, 13 untracked files, 0 staged changes**. Creating this report adds `PHASE-0-FINAL-READINESS-REPORT.md` as a 14th untracked file.

---

## 1. Repository State Refresh

### 1.1 Identity and base

| Item | Evidence | Label |
|---|---|---|
| Repository root | `/run/media/hossein_hb/F1/programing/software_analysis_and_design/hamyar-health` | `VERIFIED` |
| Current branch | `main` | `VERIFIED` |
| HEAD | `11eba3e1a14950e810b93d3604988e3271030eeb` | `VERIFIED` |
| HEAD subject | `feat(financial): implement commission policy management` | `VERIFIED` |
| HEAD author/date | `hossein_hb <h.habibi.401@proton.me>`, `2026-12-19 16:43:08 +0330` | `VERIFIED` |
| Tracking state | `## main...origin/main`; `main` and `origin/main` both resolve to `11eba3e1a14950e810b93d3604988e3271030eeb` | `VERIFIED` |
| Git user | `hossein_hb <h.habibi.401@proton.me>` | `VERIFIED` |

### 1.2 Working tree status

- **Modified tracked files: 31.** `VERIFIED`.
- **Untracked files: 13** before this report (12 original items plus `PHASE-0-AUDIT-EVIDENCE.md`). `VERIFIED`.
- **Staged changes: 0.** `git diff --cached --name-status` is empty. `VERIFIED`.
- **Unstaged diff statistics:** `31 files changed, 1321 insertions(+), 139 deletions(-)`. `VERIFIED`.

**Modified tracked files (31):**

```text
.env.example
backend/docs/backend-architecture/01-system-overview.md
backend/docs/backend-architecture/02-overall-architecture.md
backend/docs/backend-architecture/03-modules-and-packages.md
backend/docs/backend-architecture/04-architectural-layers.md
backend/docs/backend-architecture/05-api-and-endpoints.md
backend/docs/backend-architecture/06-authentication-and-authorization.md
backend/docs/backend-architecture/07-database-architecture.md
backend/docs/backend-architecture/08-redis-and-caching.md
backend/docs/backend-architecture/09-email-and-notifications.md
backend/docs/backend-architecture/10-configuration-and-startup.md
backend/docs/backend-architecture/11-business-execution-flows.md
backend/docs/backend-architecture/12-module-dependencies.md
backend/docs/backend-architecture/13-error-handling-and-validation.md
backend/docs/backend-architecture/14-testing-architecture.md
backend/docs/backend-architecture/15-architectural-evaluation.md
backend/docs/backend-architecture/16-developer-learning-roadmap.md
backend/docs/backend-architecture/README.md
backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java
backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java
backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java
backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java
backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java
backend/src/main/resources/application.properties
backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java
backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java
backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java
backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java
frontend/src/features/appointments/AppointmentDetailPage.test.tsx
frontend/src/features/appointments/AppointmentDetailPage.tsx
frontend/src/services/appointmentService.ts
```

**Untracked files (13 before this report):**

```text
Architecture.md
PHASE-0-AUDIT-EVIDENCE.md
PHASE-1-JAAS-AUDIT-REPORT.md
Progress.md
Testing-Strategy.md
backend/docs/PRD.md
backend/docs/backend-architecture/17-video-provider-architecture.md
backend/docs/project_instructions.md
backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql
docs/features/jaas-deployment.md
frontend/src/features/appointments/JaasMeeting.test.tsx
frontend/src/features/appointments/JaasMeeting.tsx
frontend/src/services/jitsiExternalApi.ts
```

**Other state checks:**

- Conflict markers in `backend/src` and `frontend/src`: none found. `VERIFIED`.
- Suspicious tracked file `tatus -sbgit status -sbgit status -sb` still exists in the Git index. `VERIFIED`.
- No `.env` or `backend/.env` is tracked; both are ignored by `.gitignore`. `VERIFIED`.

### 1.3 Branches and stashes

**Local branches: 26.** `VERIFIED`.

```text
backup/pre-stage13-footer-cleanup|6edfed2|
chore/no-task-integrate-working-changes|ced76d7|
feat/HM-02-review-moderation|b69879c|
feat/HM-03-admin-doctor-management|2c39653|
feat/HM-04-doctor-account-control|8efea1e|
feat/HM-05-doctor-public-profile|0caeee1|
feat/HM-06-review-submission-ui|8f55e4d|
feat/HM-07-appointment-details|dc0852b|
feat/HM-08-patient-medical-file-upload|5568ba3|
feat/HM-09-doctor-prescription-upload|40b3005|
feat/HM-10-patient-name-display|1df172a|
feat/appointment-expiry|4f26ee0|
feat/appointment-expiry-scheduler|bda6a10|
feat/appointment-payment-confirm|e9d6e31|
feat/appointment-payment-final-qa|497eee9|
feat/appointment-payment-hold-db|001929e|
feat/appointment-pending-payment|0a5aea6|
feat/appointment-pricing|8def408|
feat/auth-email-notification|136b099|
feat/doctor-pricing-ui|21599e4|
feat/jaas-01-doctor-call-start|4ad5133|
feat/patient-booking-payment-ui|f1ebbee|
fix/auth-lifecycle-test-infrastructure|7e2a16e|
integrate/appointment-payment-chain|cd6a27a|
main|11eba3e|origin/main
restructure-history|50561ab|
```

**Remote-tracking refs in the local Git database: 24.** `VERIFIED`. No fetch was run.

```text
origin|11eba3e
origin/chore/no-task-integrate-working-changes|99d033d
origin/docs/B1-15-docker-setup-v2|ab2a74e
origin/docs/B1-16-test-plan|c7310b3
origin/docs/B1-16-test-plan-v2|ae3ce38
origin/experiment/hibernate-schema|dcd266a
origin/feat/B1-07-schema-and-erd|b7f551a
origin/feat/B1-07-schema-v2|143a6cd
origin/feat/B1-15-docker-environment|3405004
origin/feat/B2-02-flyway-migrations|8b969eb
origin/feat/B2-09-doctor-appointment-tables|984127b
origin/feat/B2-10-dockerize-full-stack|78832ad
origin/feature/backend-database-integration|0b67b19
origin/feature/wallet-payment|317fe3f
origin/main|11eba3e
origin/test/backend-test-coverage|c9207a9
university|5568ba3
university/docs/B1-15-docker-setup-v2|ab2a74e
university/docs/B1-16-test-plan|c7310b3
university/docs/B1-16-test-plan-v2|ae3ce38
university/feat/B1-07-schema-and-erd|b7f551a
university/feat/B1-07-schema-v2|143a6cd
university/feat/B1-15-docker-environment|3405004
university/main|5568ba3
```

**Stashes: 4, untouched.** `VERIFIED`.

```text
stash@{0}: WIP on chore/no-task-integrate-working-changes: 99d033d test(video): add end-to-end attendance acceptance tests
stash@{1}: WIP on chore/no-task-integrate-working-changes: 99d033d test(video): add end-to-end attendance acceptance tests
stash@{2}: WIP on main: e339045 test: expand backend test coverage
stash@{3}: WIP on main: 90fb306 feat(auth): implement 3-step email OTP flow for registration and password reset
```

### 1.4 Comparison with `PHASE-0-AUDIT-EVIDENCE.md`

| Item | Previous report | Current state | Difference |
|---|---|---|---|
| Branch / HEAD | `main` @ `11eba3e` | `main` @ `11eba3e` | None (`VERIFIED`) |
| `main` vs `origin/main` | Equal | Equal | None (`VERIFIED`) |
| Modified tracked files | 31 | 31 | None; same paths (`VERIFIED`) |
| Untracked files | 12 before report; 13 after report | 13 | Expected: `PHASE-0-AUDIT-EVIDENCE.md` is now an existing untracked file (`VERIFIED`) |
| Staged changes | 0 | 0 | None (`VERIFIED`) |
| Unstaged diff | `31 files, +1321/-139` | `31 files, +1321/-139` | None (`VERIFIED`) |
| Local branches | 26 | 26 | None; same commits (`VERIFIED`) |
| Remote refs | 24 | 24 | None (`VERIFIED`) |
| Stashes | 4 | 4 | None (`VERIFIED`) |
| Feature branch | `4ad5133`, 2 ahead / 5 behind `main` | Same | None (`VERIFIED`) |
| Migration directory | 44 files in working tree | 44 files | None (`VERIFIED`) |
| `V43` / `V44` | V43 untracked, V44 tracked | Same | None (`VERIFIED`) |
| Saved Surefire failure | `SessionServiceTest` 1 error | Same saved report still present | None; tests were not rerun (`REPORTED`/`VERIFIED` from saved file) |

**Meaningful differences:** none in code, migrations, branches, or environment state. The only repository change since the previous snapshot is the presence of `PHASE-0-AUDIT-EVIDENCE.md` itself. Creating this report will make 14 untracked files. `VERIFIED`.

---

## 2. JaaS Feature Branch Assessment

### 2.1 Branch comparison

| Item | Evidence | Label |
|---|---|---|
| `main` | `11eba3e` feat(financial): implement commission policy management | `VERIFIED` |
| `feat/jaas-01-doctor-call-start` | `4ad5133` fix(jaas): harden room settlement and availability slots | `VERIFIED` |
| Merge base | `47793f0` Merge branch `feat/HM-09-doctor-prescription-upload` into main | `VERIFIED` |
| Divergence | `main` is 5 commits ahead; feature branch is 2 commits ahead (`git rev-list --left-right --count main...feature` = `5 2`) | `VERIFIED` |
| Commits only on feature branch | `4ad5133`, `dcc1c2e` | `VERIFIED` |
| Commits only on `main` | `11eba3e`, `78b6528`, `3e5454d`, `436687b`, `b59e23d` | `VERIFIED` |
| Full branch diff | `71 files changed, 2674 insertions(+), 2227 deletions(-)` | `VERIFIED` |

### 2.2 Commit `dcc1c2e` — `feat(jaas): allow doctors to start virtual appointment calls`

`15 files changed, 1177 insertions(+), 67 deletions(-)`. `VERIFIED`.

Production/API/migration changes:

- `SessionController.java`: adds `POST /appointments/{id}/session/start` (`startCall`) and updated session API docs.
- `SessionInfoResponse.java`, `CallState.java` (new): adds `callState` (`NOT_STARTED`, `WAITING_FOR_DOCTOR`, `STARTED`) and `callStartedAt` fields.
- `VirtualSession.java`: adds `callStartedAt` / `callStartedByUserId` mapped to `call_started_at` / `call_started_by_user_id`, and `startCall(...)`.
- `AppointmentMapper.java`: `toSessionInfo(...)` signature adds `callState` and `callStartedAt`.
- `SessionService.java`: locks appointment row for update in `session()`, adds `startCall()` with appointment lock, doctor/patient waiting rules, idempotent call start, and persists `callStartedAt`/`callStartedByUserId`.
- `AppointmentService.java`: one-line change, `complete()` uses `findByIdAndDoctorUserIdForUpdate` instead of `findByIdAndDoctorUserId`.
- `V43__jaas_doctor_call_start.sql` (new): adds columns, FK, and checks to `virtual_sessions`.

Tests changed/added: `SessionCallStartConcurrencyTest` (new, 376 lines, 5 `@Test`), `SessionServiceTest` (+402 lines, 38 `@Test` on branch), `SessionControllerTest`, `EndpointRouteCoverageTest`, `AppointmentMapperTest`, `AppointmentServiceTest`, `JaasAttendanceEndToEndAcceptanceTest`.

**Relevance:** directly implements the doctor-initiated call workflow and the V43 schema needed by that workflow. `VERIFIED` (code) / `INFERRED` (scope relevance: the PRD Phase 1 text emphasizes completing existing JaaS, not specifically a mandatory doctor-start gate).

### 2.3 Commit `4ad5133` — `fix(jaas): harden room settlement and availability slots`

`17 files changed, 1296 insertions(+), 43 deletions(-)`. `VERIFIED`.

Production changes:

- `JaasRoomService.java`: adds `@Transactional(propagation = MANDATORY)`, `EntityManager` slot reload with `PESSIMISTIC_WRITE`, `rotateGeneratedRoom(...)`, `lockSlot(...)`; room settlement and rotation now lock the slot row and reload it.
- `AppointmentService.java`: reschedule locks both previous and target slot rows in ascending id order (appointment → smaller slot id → larger slot id); cancellation/reschedule rotation delegates to `roomService.rotateGeneratedRoom(appointment)`.
- `SessionService.java`: only +4 lines; `openIfVirtual(...)` locks the appointment via `findByIdForUpdate` before creating the session/settling the room.
- `AvailabilitySlotService.java`, `AvailabilitySlotController.java`, DTOs (`CreateSlotRequest`, `BulkCreateSlotsRequest`, `UpdateSlotRequest`), `AvailabilitySlotRepository.java`: slot updates use `findByIdAndDoctorUserIdForUpdate`; validates `meetingUrl` (HTTPS, max 500, not allowed on `IN_PERSON`); rejects client-supplied meeting URL when JaaS is enabled (`422 BIZ-010`).
- `JaasRoomServiceTest.java` updated; new `JaasRoomSettlementConcurrencyTest` (440 lines, 6 `@Test`); new `AvailabilitySlotControllerTest`; `AvailabilitySlotServiceTest` +255 lines; `DtoValidationTest` +48 lines; `SessionServiceTest` +6 lines; `JaasAttendanceEndToEndAcceptanceTest` +193 lines.

**Relevant vs unrelated:**

| Change | Relevance | Label |
|---|---|---|
| Slot/appointment locking, `JaasRoomService` lock/rotation, `openIfVirtual` appointment lock, reschedule lock ordering | Directly relevant to room-settlement concurrency and avoiding room rotation races (PRD "duplicate room creation requests safely", "duplicate requests do not create inconsistent rooms") | `INFERRED` |
| Rejecting client-supplied room URL when JaaS enabled | Relevant to the existing "server-managed room / `422 BIZ-010`" contract | `INFERRED` |
| General slot DTO validation (HTTPS scheme, max length, IN_PERSON no URL, bulk/update validation tests) | Broader availability-slot API hardening; changes behavior for non-video slot editing and is not required by the JaaS Phase 1 work | `INFERRED` |
| `AvailabilitySlotControllerTest` and parts of `DtoValidationTest` | Mixed: some cover JaaS-managed URL rules, some cover general slot validation | `INFERRED` |

### 2.4 Commit dependencies

1. **`dcc1c2e` is self-contained against its base `47793f0`.** Its parent is `47793f0`; it adds its own `CallState`, changes all `toSessionInfo` callers in its commit, and uses repository lock methods (`findByIdForUpdate`, `findByIdForPartyForUpdate`, `findByIdAndDoctorUserIdForUpdate`) that exist on `main` now and were not added by this commit. `VERIFIED`/`INFERRED`.
2. **`4ad5133` depends on `dcc1c2e`.** History is linear (`dcc1c2e` → `4ad5133`). `4ad5133` modifies the `SessionServiceTest` created/extended by `dcc1c2e` (hunks at branch line ~608), adds assertions using `CallState` and `response.callState()` in `JaasRoomSettlementConcurrencyTest`, and its `SessionService.openIfVirtual` comment refers to the lock order used by `SessionService.startCall`/GET from `dcc1c2e`. `4ad5133` cannot be applied alone onto `main` without compile/test failures. `VERIFIED` from commit diffs.
3. `4ad5133` does **not** touch `V43` or add any migration. `VERIFIED`.
4. Both commits are built on `47793f0`; they do not include the five later `main` commits (review moderation `78b6528`, commission policy `11eba3e`, assessment fix `436687b`, payment/schedule fix `b59e23d`, merge `3e5454d`). `VERIFIED`.

### 2.5 Room-settlement concurrency implementation completeness

**Implementation (feature branch only; not on `main` or in the current working tree):**

- `JaasRoomService.roomFor` and `rotateGeneratedRoom` require an active transaction (`Propagation.MANDATORY`), load the slot through `EntityManager`, call `refresh(slot, PESSIMISTIC_WRITE)`, then read/rotate and save `meeting_url`. `VERIFIED`.
- `SessionService.session` and `startCall` lock the appointment row for update (`findByIdForPartyForUpdate` / `findByIdAndDoctorUserIdForUpdate`); `openIfVirtual` also locks the appointment; `AppointmentService` reschedule and `AvailabilitySlotService.update` lock slot rows. Lock order is documented and implemented as appointment → slot (reschedule locks two slots in ascending id order). `VERIFIED`.
- `AvailabilitySlotService` rejects client-supplied `meetingUrl` while JaaS is enabled, so a concurrent slot edit cannot replace a managed room through the normal update path.

**Assessment:** The identified race from the prior audit (two transactions reading a missing room, generating different rooms, and one overwriting the other; slot edit racing a join) is addressed in the inspected paths. `INFERRED` from code; not executed. Remaining limits:

- No cleanup/backfill migration or database constraint prevents two slots/rooms from sharing a URL (existing non-unique index remains), but managed rooms are 128-bit random and the room is per slot. `VERIFIED`.
- Implementation is only on the unmerged feature branch; the working tree (`main`) still has the unlocked `roomFor`. `VERIFIED`.
- The branch's `JaasRoomSettlementConcurrencyTest` and `SessionCallStartConcurrencyTest` run on **H2** (`jdbc:h2:mem:...;LOCK_TIMEOUT=500`, `@DataJpaTest`, `@AutoConfigureTestDatabase(replace = NONE)`, `@Transactional(propagation = NOT_SUPPORTED)`), **not** on PostgreSQL. Real PostgreSQL row-lock/deadlock/isolation behavior is therefore not covered by those two classes. `VERIFIED`.
- No test was run in this audit. Test pass/fail on the feature branch is `UNKNOWN`.

### 2.6 Sufficiency of concurrency tests

| Test class | Tests | Scope | Sufficiency |
|---|---:|---|---|
| `SessionCallStartConcurrencyTest` | 5 | Two concurrent doctor starts are idempotent; patient GET vs doctor start; start vs complete consistency | Good unit/H2 race coverage using two-thread `CountDownLatch` and separate transactions (`VERIFIED` structure). `UNKNOWN` whether they pass; H2-only (`VERIFIED`). |
| `JaasRoomSettlementConcurrencyTest` | 6 | Concurrent legacy settlements share one room; slot update racing GET is refused; slot update waits on slot lock; concurrent `openIfVirtual` settles one room | Good unit/H2 race coverage for stated races (`VERIFIED` structure). H2-only; not PostgreSQL proof; no explicit PostgreSQL deadlock/isolation test (`VERIFIED`). |

**Conclusion:** The concurrency tests are meaningful and target the main races, but they are not sufficient to prove PostgreSQL concurrency behavior and have not been executed in this audit. `INFERRED`/`UNKNOWN`.

### 2.7 Migration changes required by the feature branch

- The feature branch adds exactly one migration: `V43__jaas_doctor_call_start.sql` in `dcc1c2e`. `VERIFIED`.
- Because `dcc1c2e` maps `call_started_at` and `call_started_by_user_id` in `VirtualSession` and production config uses `spring.jpa.hibernate.ddl-auto=validate`, the migration is **required** for the feature branch to run against PostgreSQL. `INFERRED`.
- The feature branch does not contain `V44__review_moderation_status.sql` because it predates `78b6528` on `main`; no branch commit deletes `V44`. `VERIFIED` (`git log main -- V44...` shows only `78b6528`; `git ls-tree` on branch has no V44).

### 2.8 Conflicts with `main`

- **Read-only merge simulation (`git merge-tree --write-tree --no-messages main feat/jaas-01-doctor-call-start`) exits 0:** no textual merge conflicts. `VERIFIED`.
- Old `git merge-tree` reports only two "changed in both" paths: `backend/src/main/java/ir/ArkByte/hamyar/appointment/mapper/AppointmentMapper.java` and `backend/src/test/java/ir/ArkByte/hamyar/mapper/AppointmentMapperTest.java`; changes are in different regions (import/`toSessionInfo` on the branch, `moderationStatus` in review mapping on `main`) and auto-merge. `VERIFIED`.
- **Non-conflict risks:**
  - Merging the branch into `main` keeps `V44` (from `main`) and adds `V43` (from branch); both are in the same directory. On a database already at `V44`, `V43` is an out-of-order migration unless renumbered or Flyway out-of-order is enabled. `INFERRED`.
  - The working tree is dirty and modifies overlapping JaaS files (`SessionService`, `SessionController`, `SessionInfoResponse`, tests). Merge/cherry-pick would require handling those uncommitted changes first. `VERIFIED`.
  - The branch uses the legacy disabled-JaaS behavior (`startCall`/`session` return legacy slot `joinUrl` when JaaS is disabled), while the current working tree changes disabled JaaS to throw `503 SRV-002`. The branch's `SessionServiceTest` (38 tests) does not reflect the uncommitted contract. `VERIFIED` from branch vs working-tree source.
  - The branch lacks five `main` commits, including review moderation (`78b6528`/`V44`) and commission policy. Its tests do not include the newer `main` tests. `VERIFIED`.

### 2.9 Evidence-based recommendation for branch disposition

`INFERRED` recommendation, for owner decision:

1. **Do not merge the branch as-is while the working tree is dirty.** First decide the fate of the 31 modified/13 untracked files and the failing `SessionServiceTest`.
2. **Treat the two commits as one stacked series** (`dcc1c2e` first, then `4ad5133`). Do not cherry-pick `4ad5133` alone.
3. **Split scope before integration:**
   - Keep the room-settlement/slot-locking hardening (from `4ad5133`) with Phase 1 JaaS stabilization if the owner accepts the extra slot-validation behavior.
   - Separately review the doctor-call-start feature (`dcc1c2e` plus the call-state parts of `4ad5133`) as a Phase 1 addition or a separate change, because it is a new feature (`POST /appointments/{id}/session/start`, new response fields) not explicitly required by the PRD Phase 1 functional list.
4. **Resolve migration numbering before any integration:** keep `V44` on `main`; either renumber the branch migration to `V45__jaas_doctor_call_start.sql` (or equivalent) or confirm no database has applied `V44` and allow out-of-order. A fresh deployment with both `V43` and `V44` is order-safe only if no database is already past `V43`.
5. **Run the branch tests (unit/H2 plus PostgreSQL-gated E2E) after rebasing/cherry-picking** and add a PostgreSQL concurrency verification for room settlement and call start before accepting the concurrency hardening.

---

## 3. Migration Readiness

### 3.1 File inventory by ref

| Ref | Count | Version set | Notes |
|---|---:|---|---|
| Working tree | 44 | `V1`–`V44` contiguous | `V43` untracked; `V44` tracked and unmodified; `V43` SHA-256 equals feature branch file (`e25f0291c9f64b2a566cb15faca1ea12947e0fe319249ab6533f9509c151795c`). `VERIFIED` |
| `main` | 43 | `V1`–`V42`, `V44` | No `V43`; `V44` added by `78b6528` (`feat(reviews): improve admin review moderation`). `VERIFIED` |
| `feat/jaas-01-doctor-call-start` | 43 | `V1`–`V43` | `V43` added by `dcc1c2e`; no `V44` because branch predates `78b6528`. `VERIFIED` |

Exact migration paths relevant here:

- `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql`
- `backend/src/main/resources/db/migration/V44__review_moderation_status.sql`

`V43` exact SQL adds to `virtual_sessions`: `call_started_at TIMESTAMPTZ`, `call_started_by_user_id BIGINT`, FK `fk_vsessions_call_started_by` to `users(id) ON DELETE RESTRICT`, check `ck_vsessions_call_start_pair` (both null or both non-null), check `ck_vsessions_call_start_status` (`call_started_at` only for `IN_PROGRESS`/`COMPLETED`/`CANCELLED`). `VERIFIED`.

`V44` exact SQL alters `doctor_reviews` (adds `moderation_status`/`moderated_at`, migrates `is_approved`, drops old constraint/column/indexes, adds new constraints/indexes). `VERIFIED`.

### 3.2 Is `V43` required by existing code?

| Code state | Requires `V43`? | Evidence |
|---|---|---|
| Current working tree / `main` `VirtualSession.java` | **No** | No `callStartedAt`, `callStartedByUserId`, `startCall`, `CallState`, or `startCall` controller endpoint in working-tree production code. `V43` is untracked and unused on `main`. `VERIFIED` |
| Feature branch (`dcc1c2e` / `4ad5133`) | **Yes** | `VirtualSession` maps `call_started_at` and `call_started_by_user_id`; production uses `ddl-auto=validate`. Without `V43`, Hibernate validation against PostgreSQL fails. `VERIFIED`/`INFERRED` |

### 3.3 Can `V43` safely coexist with `V44`?

- SQL objects are disjoint: `V43` changes only `virtual_sessions`; `V44` changes only `doctor_reviews`. There is no table, constraint, or index name overlap. `VERIFIED`.
- Version numbers are distinct (`43` and `44`). In the working tree the directory is contiguous `V1`–`V44`. A fresh database applying `V1`→`V44` in order has no conflict (`INFERRED`; migrations were not executed).
- A read-only merge simulation of `main` + feature branch is clean and would result in both `V43` and `V44` present; no migration file conflict. `INFERRED` from `git merge-tree` exit 0 and three-way semantics.

### 3.4 Is migration history consistent?

**Not fully consistent across refs.** `VERIFIED`:

- `main` has a gap at `V43` and tracks `V44`.
- The working tree has a lower-numbered untracked `V43` alongside tracked `V44`.
- The feature branch has `V43` and lacks `V44`.
- If any deployed/test database has already applied `V44`, applying `V43` later is out-of-order. No `spring.flyway.out-of-order` property exists in `backend/src/main/resources/application.properties`; no custom `Flyway` configuration class was found in `backend/src/main/java` or non-test configuration. Spring Boot default Flyway behavior applies versioned migrations in order; out-of-order migrations fail validation unless explicitly enabled. `VERIFIED` for configuration absence; `INFERRED` for effect.
- Existing saved DB state / `flyway_schema_history` is `UNKNOWN` (no connection made).

### 3.5 Can a database test environment verify this?

**Not in the current environment.** Default tests use H2 `create-drop` with `spring.flyway.enabled=false` (`backend/src/test/resources/application.properties`). PostgreSQL-gated tests override `spring.flyway.enabled=true` and `ddl-auto=validate` (for example `JaasAttendanceEndToEndAcceptanceTest` lines 112–114) and are skipped without `HAMYAR_PG_TEST_URL`. There are 17 test classes gated by `HAMYAR_PG_TEST_URL`, including migration-upgrade tests (`RefundMigrationUpgradePostgresIntegrationTest`, `CommissionPolicyMigrationUpgradePostgresIntegrationTest`) and JaaS PostgreSQL tests. `VERIFIED`. With a disposable PostgreSQL 16 database and `HAMYAR_PG_TEST_URL`, the working-tree V1–V44 sequence, V43+V44 coexistence, and schema validation could be tested. No migration was executed in this audit.

---

## 4. PostgreSQL Test Environment Readiness

### 4.1 Environment and Docker evidence

| Check | Result | Label |
|---|---|---|
| `HAMYAR_PG_TEST_URL` in shell | **UNSET** | `VERIFIED` |
| `HAMYAR_PG_TEST_URL` in root `.env` / `backend/.env` / compose env | Not present (checked key names only) | `VERIFIED` |
| `HAMYAR_PG_TEST_USERNAME` / `HAMYAR_PG_TEST_PASSWORD` | Not set in shell or `.env` files; tests default to username `postgres` and empty password when unset (`JaasAttendanceEndToEndAcceptanceTest`) | `VERIFIED` |
| Docker daemon | Reachable (`docker ps` works) | `VERIFIED` |
| Running DB containers | `hamyar-hibernate-db-1` and `hamyar-presentation-db-1`, both `postgres:16-alpine`, running/healthy, `5432/tcp` inside container with **no host port mapping** (`{"5432/tcp":null}`) | `VERIFIED` |
| Running DB purpose | Part of live application stacks (`hamyar-hibernate`, `hamyar-presentation`) with persistent data/volumes; not dedicated disposable test databases; not host-reachable | `VERIFIED` |
| Exited validation container | `hamyar-pg16-validation`, `postgres:16-alpine`, `Exited (0)` 10 days ago, no port mappings, DB `hamyar_pg16_migration_validation`, user `hamyar`; not started and not modified in this audit | `VERIFIED` |
| Local image | `postgres:16-alpine` is present | `VERIFIED` |
| `psql` client | `/usr/bin/psql` is installed | `VERIFIED` |
| Testcontainers | Only `AuthLifecycleIntegrationTest` uses `@Testcontainers(disabledWithoutDocker = true)`; the PostgreSQL integration/E2E tests use `HAMYAR_PG_TEST_URL` | `VERIFIED` |
| Dedicated disposable test DB available now | **No** running disposable DB with host URL/credentials | `VERIFIED` |

### 4.2 What is missing

1. A **dedicated disposable PostgreSQL 16 database** reachable from the host (for example, a new container publishing `127.0.0.1:<port>:5432`, separate from `hamyar-hibernate` and `hamyar-presentation`).
2. `HAMYAR_PG_TEST_URL` set for the test process, for example `jdbc:postgresql://127.0.0.1:<port>/<test_db>`.
3. Test database credentials: `HAMYAR_PG_TEST_USERNAME` and `HAMYAR_PG_TEST_PASSWORD` if not using the test default (`postgres` / empty password). These must be supplied by the project owner; secrets must not be committed or printed.
4. Explicit authorization to run the previously skipped PostgreSQL-gated tests and any migration check; this audit did not connect to or modify any database.
5. Confirmation that the database is disposable and may be migrated/cleared by tests. Never use `hamyar-hibernate-db-1` or `hamyar-presentation-db-1` for this purpose.

**Readiness:** **NOT READY.** `VERIFIED`.

---

## 5. JaaS E2E Environment Readiness

### 5.1 Configuration surface

`backend/src/main/resources/application.properties` maps:

```text
hamyar.jaas.enabled=${JAAS_ENABLED:false}
hamyar.jaas.app-id=${JAAS_APP_ID:}
hamyar.jaas.api-key-id=${JAAS_API_KEY_ID:}
hamyar.jaas.private-key=${JAAS_PRIVATE_KEY:}
hamyar.jaas.jwt-ttl-seconds=${JAAS_JWT_TTL_SECONDS:3600}
hamyar.jaas.domain=${JAAS_DOMAIN:8x8.vc}
hamyar.jaas.webhook-secret=${JAAS_WEBHOOK_SECRET:}
hamyar.jaas.webhook-timestamp-tolerance-seconds=${JAAS_WEBHOOK_TIMESTAMP_TOLERANCE_SECONDS:300}
hamyar.jaas.webhook-processing-max-attempts=${JAAS_WEBHOOK_MAX_ATTEMPTS:5}
hamyar.jaas.webhook-processing-claim-lease-seconds=${JAAS_WEBHOOK_CLAIM_LEASE_SECONDS:300}
hamyar.jaas.webhook-processing-retry-base-seconds=${JAAS_WEBHOOK_RETRY_BASE_SECONDS:30}
hamyar.jaas.webhook-processing-batch-size=${JAAS_WEBHOOK_BATCH_SIZE:50}
```

`VERIFIED`. The root `compose.yaml` passes the same `JAAS_*` names to `backend` with safe defaults (`JAAS_ENABLED:-false`, empty App ID/key/private key/webhook secret, `8x8.vc`, TTL `3600`). `VERIFIED`.

### 5.2 Environment availability (names and shape only; no values or secrets printed)

| Location | JaaS configuration evidence | Label |
|---|---|---|
| Root `.env` (ignored, not tracked) | Contains only `GEMINI_API_KEY`, `HAMYAR_AUTH_JWT_SECRET`, `POSTGRES_PASSWORD`; **no JAAS variables** | `VERIFIED` |
| `backend/.env` (ignored, not tracked) | `JAAS_ENABLED=true`; `JAAS_APP_ID` non-empty (51 chars); `JAAS_API_KEY_ID` non-empty (58 chars); `JAAS_PRIVATE_KEY` non-empty, PEM-shaped (`-----BEGIN...`, 1732 chars). No `JAAS_DOMAIN` or `JAAS_WEBHOOK_SECRET` key (domain defaults to `8x8.vc`, webhook secret blank). | `VERIFIED` |
| Running `hamyar-hibernate-backend-1` container | `JAAS_ENABLED=false`; `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY`, `JAAS_WEBHOOK_SECRET` all **empty**; `JAAS_DOMAIN=8x8.vc`; `JAAS_JWT_TTL_SECONDS` set (4 chars). | `VERIFIED` |
| Test configuration | `TestJaasKeys` generates a throw-away 2048-bit RSA key pair in memory; PostgreSQL-gated `JaasAttendanceEndToEndAcceptanceTest` injects `hamyar.jaas.private-key=TestJaasKeys.pem()` and uses `MockMvc`, not a live JaaS tenant. | `VERIFIED` |
| `.env.example` | Placeholder entries exist for `JAAS_ENABLED`, `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY`, `JAAS_JWT_TTL_SECONDS`, `JAAS_DOMAIN`, `JAAS_WEBHOOK_SECRET`, webhook tuning. No real credentials. | `VERIFIED` |
| Deployment doc | `docs/features/jaas-deployment.md` documents required server env variables and states credentials come only from the 8x8 console. | `VERIFIED` |

### 5.3 JaaS readiness assessment

| Requirement | Status | Evidence |
|---|---|---|
| JaaS test configuration exists | **Yes, code/test configuration exists** | `JaasProperties`, `TestJaasKeys`, env wiring, test mock setup |
| Application identifiers configured for a test run | **Partially / not in active runtime** | `backend/.env` has non-empty App ID/API key ID/PEM-shaped private key, but the running backend container has all empty with `JAAS_ENABLED=false`; root `.env` has no JAAS keys; no webhook secret configured anywhere inspected. `VERIFIED` |
| A test tenant is available | **`UNKNOWN`** | No external API call or tenant validation was made; validity, ownership, and whether credentials are production or test credentials are unverified. |
| Browser-based E2E infrastructure exists | **No** | `frontend/package.json` has `vitest` and Testing Library only; no Playwright, Cypress, Puppeteer, Selenium, or E2E files were found. `JaasMeeting.test.tsx` mocks `jitsiExternalApi` with a fake `JitsiMeetExternalAPI`. Backend acceptance test uses `MockMvc`, not a browser. `VERIFIED` |
| Self-hosted Jitsi stack available | Not running | No Jitsi containers exist; `infra/jitsi/docker-compose.yaml` is present but this is Phase 3 scope and not a JaaS test tenant. `VERIFIED` |
| Safe test credentials available | **`UNKNOWN` / not verified** | An ignored `backend/.env` contains configured JaaS values, but no proof they are test-only, valid, or permitted for automated external calls; webhook secret is blank in inspected files/container. `VERIFIED` for presence/shape; validity `UNKNOWN` |

**What is missing before a controlled JaaS verification:**

1. A dedicated **non-production/test JaaS tenant** App ID, API key ID, PKCS#8 private key, and webhook signing secret (`whsec_...`), provided only through environment variables for a test run (not committed).
2. Confirmation whether the existing ignored `backend/.env` credentials belong to a usable test tenant; do not assume they are safe for automated room creation or calls.
3. If webhook acceptance is to be verified live: a publicly reachable webhook endpoint (or tunnel) that JaaS can call and a configured `JAAS_WEBHOOK_SECRET`.
4. Browser E2E infrastructure decision and setup (for example Playwright or a manual two-client browser check), since none exists in the repository.
5. Explicit owner authorization to make external JaaS API/browser calls and create/join temporary rooms. No live meeting or room operation was performed in this audit.

**Readiness:** **NOT READY** for live JaaS E2E; configuration skeleton exists, but active runtime is JaaS-disabled with empty credentials and no browser E2E tooling.

---

## 6. Documentation Consistency

Documents compared: `backend/docs/PRD.md`, `Architecture.md`, `Progress.md`, `Testing-Strategy.md`, `PHASE-0-AUDIT-EVIDENCE.md`, `PHASE-1-JAAS-AUDIT-REPORT.md`. All were read; line counts: PRD 595, Architecture 184, Progress 134, Testing-Strategy 213, Phase 0 evidence 1282, Phase 1 report 499.

### 6.1 Verified contradictions with repository state

| # | Document claim | Actual state | Label |
|---|---|---|---|
| 1 | `Architecture.md` line 5, `Progress.md` line 5, and `Testing-Strategy.md` line 9 say the PRD file does not exist in the workspace (referring to `PRD — Multi-Provider Video Calling System.txt`). | `backend/docs/PRD.md` exists (untracked, 595 lines) with title `PRD — Multi-Provider Video Calling System` and full Phase 1–4 requirements. A `.txt` file with that exact name does not exist, but a Markdown PRD does. | `VERIFIED` |
| 2 | `Architecture.md` line 44 lists `VirtualSession` as having `call_started_at` and `call_started_by_user_id` and links `V43`. | Working-tree/`main` `VirtualSession.java` has no call-start fields; `V43` is untracked; only the feature branch maps those columns. | `VERIFIED` |
| 3 | `Architecture.md` line 127 says disabled JaaS returns `503 SRV-002`; line 51 says `updateLink` always throws `422 BIZ-010`. | Matches the **uncommitted working tree** `SessionService`, not committed `main` at `11eba3e` (where disabled JaaS returned the stored link and `updateLink` behavior differed). | `VERIFIED` |
| 4 | `Progress.md` line 14 and `README` docs count **44 migrations (`V1`–`V44`)**. | True for the working tree (including untracked `V43`); committed `main` tracks only **43** migrations (`V1`–`V42` + `V44`). The count mixes refs. | `VERIFIED` |
| 5 | `Progress.md` line 37 says `V43__jaas_doctor_call_start.sql` adds call-start columns. | The file is untracked on `main` and unused by current `main` code; the change belongs to the feature branch. | `VERIFIED` |
| 6 | `Progress.md` line 11 and line 134 say backend code/migrations/config did not change in this stage, and line 51 says tests were not run. | Current working tree has 31 modified tracked files (including production Java `SessionService`, `SessionController`, DTOs, `JaasProperties`, `application.properties`, backend tests, frontend files); untracked JaaS frontend files, V43, and docs exist. Saved Surefire reports record a prior backend test run with 1 error, and `PHASE-1-JAAS-AUDIT-REPORT.md` records prior frontend test runs. | `VERIFIED` |
| 7 | `Testing-Strategy.md` line 14 says tests were not executed in that stage. | Same contradiction: saved Surefire reports and the Phase 1 report record executed targeted tests; however no test was rerun in this audit. | `VERIFIED` |
| 8 | `Testing-Strategy.md` Phase 1 scenario 10 says simultaneous join requests and `SessionService` room rotation concurrency have no direct tests. | True for `main`/working tree, but the feature branch contains `JaasRoomSettlementConcurrencyTest` and `SessionCallStartConcurrencyTest` (H2 tests). The doc ignores the feature branch. | `VERIFIED` |
| 9 | `PHASE-0-AUDIT-EVIDENCE.md` describes `V44__review_moderation_status.sql` as "deleted on feature branch" / a branch deletion. | `V44` was added on `main` by `78b6528` after the feature branch's base `47793f0`. No feature-branch commit deletes it; the branch simply predates it. Merging the branch would retain `V44` alongside `V43`. | `VERIFIED` |
| 10 | `PHASE-0-AUDIT-EVIDENCE.md` says the feature branch introduces conflicts with `main` (migration/branch conflict risk). | Read-only merge simulation exits 0 with no textual conflicts; only `AppointmentMapper.java` and `AppointmentMapperTest.java` are modified on both sides in different regions. The real risks are semantic: out-of-order `V43` after a deployed `V44`, dirty overlapping working-tree edits, and branch contract drift. | `VERIFIED` / `INFERRED` |
| 11 | `PHASE-0-AUDIT-EVIDENCE.md` snapshot says 12 untracked before the report / 13 after. | Current snapshot has 13 untracked because the report file itself is untracked; this report makes 14. No other change. | `VERIFIED` |
| 12 | `PHASE-1-JAAS-AUDIT-REPORT.md` says 11 untracked files. | Current snapshot has 13 untracked files (adds the Phase 0 evidence report and one other untracked artifact relative to that earlier snapshot); modified count remains 31. | `VERIFIED` |
| 13 | `Progress.md` line 14 says 15 video tests; `Testing-Strategy.md` says 15 video test files. | Matches working tree (`15` files in `backend/src/test/java/.../video`); feature branch adds `JaasRoomSettlementConcurrencyTest` (16), and counts ignore the branch. | `VERIFIED` |

### 6.2 Claims that do match the working tree

Verified counts from the current working tree: 28 `*Controller.java` files, 44 classes with an `@Entity` annotation (note: `grep '@Entity'` also matches `@EntityGraph` in repositories; exact `@Entity` classes = 44), 44 migration files in the directory, 134 backend `*Test*.java` files, 15 test files in the video package, 35 Java files in `video` main, 18 architecture docs, 39 frontend test files. `VERIFIED`. `Progress.md`/`Testing-Strategy.md` counts for controllers, entities, tests, video files, and docs match the working tree, not committed `main` for migrations.

### 6.3 Requirements vs implementation gaps (not textual contradictions)

- `backend/docs/PRD.md` section 4.3 line 122 requires webhook processing to "Update virtual session states." Current code still updates only `jaas_participant_connections` and event binding; `VirtualSession.status`/timestamps are not changed by webhook handlers (`PHASE-0-AUDIT-EVIDENCE.md` Part 5). `VERIFIED` in prior audit; not rechecked in this audit beyond saved report.
- PRD Phase 1 testing requires doctor and patient joining and communication; frontend JaaS files exist only untracked/uncommitted and no real browser/live JaaS test exists. `VERIFIED`/`UNKNOWN` for live behavior.
- `docs/features/jaas-deployment.md` says the backend validates credentials at startup when enabled; `JaasTokenIssuer` loads the private key in its constructor when `enabled` is true, so missing/invalid key likely fails startup. `INFERRED` (startup not run).

---

## 7. Phase 0 Readiness Decision

### 7.1 Repository baseline reliability

**NOT RELIABLE as a clean implementation baseline.** `VERIFIED`.

- Branch/HEAD are known and `main` matches `origin/main`.
- The working tree is mixed: 31 modified tracked files, 13 untracked files (before this report), no staged changes, and 4 untouched stashes.
- Critical JaaS production/test/frontend files are uncommitted or untracked.
- The saved targeted backend run has one deterministic error (`SessionServiceTest.readingInsideTheWindowStartsTheSession`), and no test was rerun here.
- No conflict markers; tracked artifact `tatus -sbgit status -sbgit status -sb` remains.

### 7.2 Git and branch consistency

**INCONSISTENT.** `VERIFIED` for state, `INFERRED` for integration risk.

- `main` is clean relative to `origin/main`; the feature branch is 2 ahead / 5 behind and predates `V44` and five `main` commits.
- The current working tree is not a commit on either branch, and its JaaS contract (disabled JaaS → `503`) differs from the feature branch's contract (legacy link).
- Merge simulation of committed branches is textually conflict-free, but integration has semantic and migration-ordering risks.

### 7.3 Migration consistency

**INCONSISTENT across refs; runtime history `UNKNOWN`.** `VERIFIED` for files/configuration, `INFERRED` for Flyway behavior.

- Working tree: `V1`–`V44` contiguous (`V43` untracked).
- `main`: 43 tracked, `V1`–`V42` + `V44` (gap at 43).
- Feature branch: 43 tracked, `V1`–`V43` (no `V44`).
- `V43` touches only `virtual_sessions`; `V44` touches only `doctor_reviews`; they can coexist safely on a fresh ordered migration. Applying `V43` after a database already at `V44` is out-of-order and fails under default Flyway; no out-of-order property was found.
- `V43` is not needed by current `main` code; it is required by the feature branch's `VirtualSession` mapping.

### 7.4 PostgreSQL test readiness

**NOT READY.** `VERIFIED`.

- `HAMYAR_PG_TEST_URL` is unset; test username/password vars are unset (defaults exist in tests but no dedicated credentials were provided).
- Running PostgreSQL containers belong to live app stacks and have no host port mapping; they are not disposable and must not be used.
- A stopped validation container and the `postgres:16-alpine` image exist, and Docker and `psql` are available.
- 17 PostgreSQL-gated test classes, including all JaaS PostgreSQL E2E and migration-upgrade tests, are skipped without the environment. Actual schema/Flyway history is `UNKNOWN`.

### 7.5 JaaS E2E readiness

**NOT READY.** `VERIFIED` for environment shape; validity `UNKNOWN`.

- JaaS configuration keys and deployment docs exist; `backend/.env` (ignored) has `JAAS_ENABLED=true` and non-empty App ID, API key ID, and PEM-shaped private key.
- Root `.env` has no JaaS values; the running backend container has `JAAS_ENABLED=false` and empty App ID/key/private key/webhook secret.
- No webhook secret is configured in the inspected `.env` files/container.
- No test tenant validity is verified; no external calls were made.
- No browser E2E framework exists; frontend tests mock the Jitsi IFrame API; backend acceptance tests use `MockMvc` with generated test keys and are PostgreSQL-gated.

### 7.6 Documentation reliability

**LOW / PARTIAL.** `VERIFIED` contradictions.

- Documentation counts mostly match the working tree (28 controllers, 44 entities, 44 migration files in working tree, 134 test files, 15 video tests, 35 video Java files, 18 architecture docs).
- `Architecture.md`, `Progress.md`, and `Testing-Strategy.md` claim the PRD is absent, although `backend/docs/PRD.md` exists untracked.
- `Architecture.md` and `Progress.md` describe `V43`/doctor call-start/VirtualSession fields as current while those are feature-branch/uncommitted, and `Architecture.md` describes the uncommitted `503` behavior as if committed.
- `Progress.md`/`Testing-Strategy.md` say code was unchanged and tests were not run, contradicting the dirty working tree and saved test reports.
- The Phase 0 and Phase 1 audit reports have minor snapshot drift and one wording issue ("V44 deleted on feature branch" instead of "branch predates V44"; "conflict risk" overstates textual merge conflict).
- PRD requirements still exceed implemented behavior (webhook-to-session state updates, live E2E).

### 7.7 Remaining unknowns

| Item | Label |
|---|---|
| Actual PostgreSQL schema / `flyway_schema_history` on any deployed database | `UNKNOWN` |
| Whether any database has already applied `V44` (mount point for `V43` ordering decision) | `UNKNOWN` |
| Whether `feat/jaas-01-doctor-call-start` tests pass, including concurrency tests on PostgreSQL | `UNKNOWN` (H2 tests only, not run) |
| Whether `V43` + `V44` run cleanly under Flyway on PostgreSQL 16, and whether `V43` passes schema validation with current entities | `UNKNOWN` (not executed) |
| Whether the JaaS credentials in ignored `backend/.env` are valid, test-only, and belong to an available tenant | `UNKNOWN` |
| Whether real JaaS accepts tokens, rejects expired/unauthorized joins, and supports two-party media/reconnect | `UNKNOWN` |
| Whether webhook endpoint/secret configuration works with real JaaS deliveries | `UNKNOWN` |
| Full backend and frontend suite status after current uncommitted changes | `UNKNOWN` (only prior targeted runs recorded) |
| Whether the tracked `tatus...` artifact and stale Surefire reports will be cleaned up | `UNKNOWN` (no changes made) |

### 7.8 Required decisions from the project owner

1. **Baseline decision:** treat committed `main` (`11eba3e`), the current mixed working tree, or `feat/jaas-01-doctor-call-start` as the working baseline for the next step?
2. **Uncommitted work disposition:** which of the 31 modified tracked files and 13 untracked files should be kept, committed, split, or discarded? This includes untracked `V43`, frontend JaaS files, docs, and the failing `SessionServiceTest`.
3. **Test-contract decision:** for disabled JaaS, should the endpoint return `503 SRV-002` (current working tree) or the legacy slot link (feature branch/HEAD)? Update the test accordingly after approval.
4. **Feature branch disposition:** merge, rebase/cherry-pick (`dcc1c2e` then `4ad5133`), split doctor-call-start from room-settlement hardening, or defer? Confirm whether doctor call-start belongs in Phase 1 scope.
5. **Migration decision:** keep `V44` on `main` and renumber `V43` to `V45` (or later), or confirm no database is at `V44` and accept out-of-order migration? Confirm whether `V43` should remain untracked until the branch is integrated.
6. **PostgreSQL test environment:** provide a disposable PostgreSQL 16 URL and credentials (`HAMYAR_PG_TEST_URL`, `HAMYAR_PG_TEST_USERNAME`, `HAMYAR_PG_TEST_PASSWORD`), or authorize starting a dedicated disposable PG16 container with a `127.0.0.1` published port. Confirm the live app DBs must not be used, and authorize running PostgreSQL-gated tests.
7. **JaaS E2E environment:** confirm whether the ignored `backend/.env` credentials are valid test-tenant credentials; provide test-only tenant credentials and a webhook secret if needed; confirm whether the test tenant may be used for automated rooms/tokens.
8. **Browser E2E decision:** choose a browser verification method/tool (for example Playwright or a manual two-browser check) or explicitly defer real browser verification.
9. **Execution authorization:** explicitly authorize Phase 0 verification runs (tests, disposable database, controlled JaaS check) if evidence gaps are to be closed before implementation.
10. **Documentation updates:** approve a later correction pass for the contradictory PRD/V43/status statements and the two audit-report wording issues; no documentation was edited in this audit.

---

## Required Summary

- **Current repository status:** Branch `main`, HEAD `11eba3e1a14950e810b93d3604988e3271030eeb` (`feat(financial): implement commission policy management`); `main` equals `origin/main`. Working tree: **31 modified tracked files, 13 untracked files (before this report), 0 staged**; unstaged diff `31 files changed, 1321 insertions(+), 139 deletions(-)`. Local branches: 26; remote-tracking refs: 24; stashes: 4 (untouched). This report adds a 14th untracked file. `VERIFIED`.

- **Differences from the previous audit:** None in code, branches, migrations, diff statistics, stashes, or HEAD. The working tree still matches `PHASE-0-AUDIT-EVIDENCE.md`; the only difference is that `PHASE-0-AUDIT-EVIDENCE.md` itself is now one of the 13 untracked files (previous snapshot had 12 untracked before its creation), and this new report adds one more. No test was rerun. `VERIFIED`.

- **Feature branch recommendation:** `feat/jaas-01-doctor-call-start` is 2 commits ahead (`dcc1c2e`, `4ad5133`) and 5 behind `main` (base `47793f0`). `dcc1c2e` is self-contained (doctor call-start API, call state, `VirtualSession` mapping, `V43`, tests incl. 5 concurrency tests). `4ad5133` depends on `dcc1c2e` and adds slot/appointment locking and room-settlement hardening (6 concurrency tests on H2) plus broader availability-slot validation. Read-only merge simulation shows no textual conflict (`AppointmentMapper.java` and `AppointmentMapperTest.java` both changed in different regions); risks are semantic: out-of-order `V43` after `main`'s `V44`, dirty overlapping working tree, and different disabled-JaaS contract. Recommendation (`INFERRED`): do not merge as-is; clean the working tree first, review/split doctor-call-start from room-settlement hardening, apply as a stacked series after rebasing, renumber the migration or decide `V44` ordering, and run PostgreSQL tests/concurrency checks.

- **Migration assessment:** Working tree has 44 files `V1`–`V44` contiguous (`V43` untracked, byte-identical to the feature branch file; `V44` tracked and unmodified). `main` tracks 43 (`V1`–`V42` + `V44`, gap at 43). Feature branch tracks 43 (`V1`–`V43`, lacks `V44` because it predates `78b6528`; no branch commit deletes `V44`). `V43` is not required by current `main` code; it is required by the feature branch's `VirtualSession` mapping. `V43` and `V44` touch different tables and can coexist on a fresh ordered database, but applying `V43` after an applied `V44` is out-of-order under default Flyway (no out-of-order property found). Actual database schema/Flyway history: `UNKNOWN`.

- **PostgreSQL readiness:** **NOT READY.** `HAMYAR_PG_TEST_URL` is unset and absent from `.env` files; test username/password are not configured (tests default to `postgres`/empty). Running `postgres:16-alpine` containers (`hamyar-hibernate-db-1`, `hamyar-presentation-db-1`) are live app databases with no host port mapping and must not be used. A stopped `hamyar-pg16-validation` container, the `postgres:16-alpine` image, Docker, and `/usr/bin/psql` exist. 17 test classes are PostgreSQL-gated (including 3 video classes totaling 40 skipped tests in the saved run). Owner must provide a disposable PG16 URL/credentials or authorize starting a disposable container, plus permission to run tests.

- **JaaS E2E readiness:** **NOT READY.** Config keys and env wiring exist. Ignored `backend/.env` has `JAAS_ENABLED=true`, non-empty App ID/API key ID, and a PEM-shaped private key (no `JAAS_WEBHOOK_SECRET` key); root `.env` has no JAAS keys; running backend container has `JAAS_ENABLED=false` and empty App ID/key/private key/webhook secret. Tenant validity/test ownership is `UNKNOWN`; no external JaaS call was made. No browser E2E infrastructure exists (no Playwright/Cypress/etc.; frontend Vitest mocks Jitsi IFrame; backend acceptance test is MockMvc and PostgreSQL-gated using in-memory `TestJaasKeys`). Owner must provide test-tenant credentials/webhook secret, authorize external calls, and choose a browser verification approach.

- **Documentation contradictions:** PRD claimed absent by `Architecture.md`/`Progress.md`/`Testing-Strategy.md` but `backend/docs/PRD.md` exists untracked; `Architecture.md` lists `VirtualSession` call-start fields/`V43` and `503`/`422` behavior that match the uncommitted/feature-branch state, not committed `main`; `Progress.md` counts 44 migrations and cites `V43` as current although `main` tracks 43 and V43 is untracked/feature-branch; `Progress.md` and `Testing-Strategy.md` say code was unchanged/tests not run while the tree has 31 modified files and saved test reports show a prior run; `PHASE-0-AUDIT-EVIDENCE.md` calls `V44` "deleted on feature branch" (actually branch predates it) and overstates textual merge conflict (merge simulation is clean); audit reports' untracked counts drifted (11 → 12/13 → 13 before this report) due to added report files. Verified counts that do match the working tree: 28 controllers, 44 `@Entity` classes, 44 migration files in working tree, 134 backend test files, 15 video test files, 35 video Java files, 18 architecture docs, 39 frontend test files.

- **Remaining Phase 0 blockers:**
  1. Dirty, mixed baseline (31 modified, 13 untracked, critical JaaS work uncommitted) and the saved `SessionServiceTest` error (`readingInsideTheWindowStartsTheSession`, `IntegrationUnavailableException` at `SessionService.java:103`).
  2. Unresolved feature-branch provenance/disposition and split of `dcc1c2e`/`4ad5133`.
  3. Migration ordering inconsistency (`V43` untracked/lower than tracked `V44`; branch lacks `V44`); no out-of-order configuration.
  4. No PostgreSQL test environment: `HAMYAR_PG_TEST_URL` unset; 40 saved skipped tests; live schema/Flyway history unknown.
  5. No JaaS test tenant verification, no webhook secret configured, no live/browser E2E infrastructure or authorization.
  6. Documentation not synchronized with the actual ref/state (PRD, V43, disabled-JaaS contract, test-run statements, audit wording).
  7. Feature-branch concurrency tests are H2-only and unexecuted; no PostgreSQL concurrency proof.
  8. Known code gap from prior audit: webhook events do not update `VirtualSession` state/timestamps although PRD section 4.3 requires it.

- **Exact decisions required from the project owner:**
  1. Baseline: committed `main` (`11eba3e`) vs dirty working tree vs feature branch.
  2. What to keep/commit/discard among the 31 modified and 13 untracked files (including untracked `V43` and frontend JaaS files).
  3. Disabled-JaaS contract: `503 SRV-002` vs legacy link; then update the failing test.
  4. Feature branch: merge/rebase/cherry-pick/split/defer, and whether doctor call-start is in Phase 1 scope.
  5. Migration: renumber `V43` to `V45` on top of `V44`, or confirm no database is at `V44` to allow out-of-order.
  6. PostgreSQL: provide `HAMYAR_PG_TEST_URL` (+ username/password) for a dedicated disposable PG16 DB, or authorize starting one; authorize running PG-gated tests.
  7. JaaS: confirm/provide test-tenant App ID, API key ID, private key, webhook secret (env only), and authorize external test calls.
  8. Browser E2E: select a tool/approach or explicitly defer.
  9. Authorize Phase 0 verification runs (tests, disposable DB, controlled JaaS check) if unknowns must be closed.
  10. Authorize a later documentation correction pass (not performed in this audit).

Wait for further instructions. No implementation, no commit, no push, no merge.
