# Phase 0 — Stage D3: Working Tree Change-Set Classification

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
**Stage:** Phase 0 — Stage D3 (Working Tree Change-Set Classification)
**Mode:** Strictly read-only classification. No source, test, migration, configuration, or existing documentation file was changed. No build, test, type check, DB connection, SQL/Flyway command, Docker action, external request, secret read, or Git mutation was performed. Only this report was created.

**Evidence labels:** `VERIFIED` (observed in current files/Git), `PARTIALLY VERIFIED` (source evidence only, not executed), `NOT VERIFIED` (not established), `BLOCKED` (cannot establish under read-only rules), `OWNER DECISION REQUIRED`, `RECOMMENDATION ONLY`.

**Sources reused and re-verified:** Stage A, Stage C, Stage D1, Stage D2 reports; current working tree, `main`, `feat/jaas-01-doctor-call-start`, and diffs. Earlier counts were not assumed; all baseline facts below were re-checked.

---

## 1. Executive Summary

1. **Baseline `main` is unchanged.** Branch `main`, HEAD, `main`, and `origin/main` all equal `11eba3e1a14950e810b93d3604988e3271030eeb`. Working tree before this report: **31 modified tracked files, 19 untracked files, 0 staged files, 4 stashes**. Unstaged diff: `31 files changed, 1321 insertions(+), 139 deletions(-)`. `VERIFIED`
2. **The working-tree change set is JaaS-centric but does not match the approved Phase 1 contract.** The main conflicts are: disabled JaaS now returns `503 SRV-002` and skips promotion; `PUT /session/link` always returns `422 BIZ-010`; `meeting.room` was renamed to `meeting.roomName` (breaking); frontend no longer retrieves virtual session information unless the user clicks Join. These conflict with the mandatory owner decisions. `VERIFIED`
3. **Classification counts (50 inventoried files before this report):**
   - **APPROVED FOR PHASE 1: 3 files** — `JaasRoomServiceTest.java`, `JaasMeeting.tsx`, `JaasMeeting.test.tsx`.
   - **OUT OF SCOPE FOR PHASE 1: 13 files** — `V43__jaas_doctor_call_start.sql`, 8 Phase 0/Phase 1 audit reports, multi-provider target docs (`Architecture.md`, `17-video-provider-architecture.md`), `backend/docs/PRD.md`, `backend/docs/project_instructions.md`.
   - **NEEDS REVIEW: 34 files** — all remaining modified tracked files (30) plus `Progress.md`, `Testing-Strategy.md`, `docs/features/jaas-deployment.md`, and `frontend/src/services/jitsiExternalApi.ts`.
4. **Doctor Call Start is isolated to `V43` in the working tree.** The working tree has no `CallState`, `startCall`, or `POST /session/start` source code; only untracked `V43` is copied from the feature branch and is byte-identical to it. It is classified OUT OF SCOPE. `VERIFIED`
5. **Migration `V44` is a tracked `main` migration and is not modified.** It touches `doctor_reviews` only and has no dependency on `V43`. Actual database Flyway history is `NOT VERIFIED`; no DB connection was made. `VERIFIED` for repository state.
6. **No recommendation here is an approval of implementation.** The classifications are review findings. File separation, edits, test adaptation, migration execution, and Phase 1 start require explicit owner authorization. `RECOMMENDATION ONLY`

---

## 2. Current Repository / Git Baseline

| Item | Observed value | Label |
|---|---|---|
| Repository root | `/run/media/hossein_hb/F1/programing/software_analysis_and_design/hamyar-health` | `VERIFIED` |
| Current branch | `main` | `VERIFIED` |
| HEAD / `main` / `origin/main` | `11eba3e1a14950e810b93d3604988e3271030eeb` | `VERIFIED` |
| Staged changes | none (`git diff --cached` empty) | `VERIFIED` |
| Modified tracked files | 31, unstaged (`M`) | `VERIFIED` |
| Untracked files before this report | 19 (`??`) | `VERIFIED` |
| Unstaged diff | `31 files changed, 1321 insertions(+), 139 deletions(-)` | `VERIFIED` |
| Stashes | 4: `stash@{0}`, `stash@{1}` on `99d033d`; `stash@{2}` on `e339045`; `stash@{3}` on `90fb306` | `VERIFIED` |
| Modification timestamp for tracked files | Only checksums/content inspected; no timestamps used as provenance | — |
| Feature branch | `feat/jaas-01-doctor-call-start` at `4ad5133bd9baac59b78ba3574aa6461703cc3b0f` | `VERIFIED` |
| Feature branch divergence | `5` commits only on `main`, `2` only on feature; merge base `47793f03d1b2fc6e5ad0fe907d40607c0c3dc279` | `VERIFIED` |
| Feature-only commits | `dcc1c2e feat(jaas): allow doctors to start virtual appointment calls`; `4ad5133 fix(jaas): harden room settlement and availability slots` | `VERIFIED` |
| `main` commits since merge base | `b59e23d`, `436687b`, `3e5454d`, `78b6528`, `11eba3e` | `VERIFIED` |
| Current `main` migrations | `V1`…`V44` tracked; `V43__jaas_doctor_call_start.sql` present on disk only as untracked, absent from `main` | `VERIFIED` |
| Actual DB Flyway state | Not inspected; DB connections prohibited | `BLOCKED` / `NOT VERIFIED` |
| Tests/builds in this stage | None executed | `VERIFIED` |

**Stage A/D1/D2 baseline comparison:** The 31 modified tracked files, diff line counts, and 4 stashes match prior reports. Untracked count grew from 18 to 19 only because the Stage D2 report was added. This Stage D3 report adds one more untracked file after the inventory below. `VERIFIED`

**Prior findings reused:**
- Stage A: all 31 modified files have working-tree content unique relative to `main` and the feature branch; only untracked `V43` matches Git history (SHA-256 `e25f0291c9f64b2a566cb15faca1ea12947e0fe319249ab6533f9509c151795c`). `VERIFIED` in Stage A; re-verified for `V43`.
- Stage D1/D2: `room`→`roomName` is breaking; disabled-JaaS `503` conflicts with `main`/feature behavior; `SessionServiceTest.readingInsideTheWindowStartsTheSession` has a saved historical error. `PARTIALLY VERIFIED` (source evidence; no rerun).
- Stage C: PostgreSQL tests require disposable DB/admin credentials; live JaaS/browser E2E is blocked. `BLOCKED` for execution.

---

## 3. Inventory

### 3.1 Modified tracked files (31, all `M`)

Configuration / backend production (7):
1. `.env.example`
2. `backend/src/main/resources/application.properties`
3. `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java`
4. `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java`
5. `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java`
6. `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java`
7. `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java`

Backend tests (4):
8. `backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java`
9. `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java`
10. `backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java`
11. `backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java`

Frontend (3):
12. `frontend/src/features/appointments/AppointmentDetailPage.tsx`
13. `frontend/src/features/appointments/AppointmentDetailPage.test.tsx`
14. `frontend/src/services/appointmentService.ts`

Backend architecture docs (17):
15. `backend/docs/backend-architecture/README.md`
16. `backend/docs/backend-architecture/01-system-overview.md`
17. `backend/docs/backend-architecture/02-overall-architecture.md`
18. `backend/docs/backend-architecture/03-modules-and-packages.md`
19. `backend/docs/backend-architecture/04-architectural-layers.md`
20. `backend/docs/backend-architecture/05-api-and-endpoints.md`
21. `backend/docs/backend-architecture/06-authentication-and-authorization.md`
22. `backend/docs/backend-architecture/07-database-architecture.md`
23. `backend/docs/backend-architecture/08-redis-and-caching.md`
24. `backend/docs/backend-architecture/09-email-and-notifications.md`
25. `backend/docs/backend-architecture/10-configuration-and-startup.md`
26. `backend/docs/backend-architecture/11-business-execution-flows.md`
27. `backend/docs/backend-architecture/12-module-dependencies.md`
28. `backend/docs/backend-architecture/13-error-handling-and-validation.md`
29. `backend/docs/backend-architecture/14-testing-architecture.md`
30. `backend/docs/backend-architecture/15-architectural-evaluation.md`
31. `backend/docs/backend-architecture/16-developer-learning-roadmap.md`

### 3.2 Untracked files (19, all `??`)

Source / test / migration / feature docs (7):
1. `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql`
2. `frontend/src/features/appointments/JaasMeeting.tsx`
3. `frontend/src/features/appointments/JaasMeeting.test.tsx`
4. `frontend/src/services/jitsiExternalApi.ts`
5. `docs/features/jaas-deployment.md`
6. `backend/docs/backend-architecture/17-video-provider-architecture.md`
7. `backend/docs/PRD.md`

Planning / governance / audit documentation (12):
8. `Architecture.md`
9. `Progress.md`
10. `Testing-Strategy.md`
11. `backend/docs/project_instructions.md`
12. `PHASE-0-AUDIT-EVIDENCE.md`
13. `PHASE-0-FINAL-READINESS-REPORT.md`
14. `PHASE-0-STAGE-A-GIT-DISPOSITION-REPORT.md`
15. `PHASE-0-STAGE-B-TEST-ENVIRONMENT-READINESS-REPORT.md`
16. `PHASE-0-STAGE-C-TEST-SAFETY-AND-EXECUTION-PLAN.md`
17. `PHASE-0-STAGE-D1-JAAS-CONTRACT-RECONCILIATION-REPORT.md`
18. `PHASE-0-STAGE-D2-OWNER-DECISION-AND-PHASE-1-ENTRY-GATE.md`
19. `PHASE-1-JAAS-AUDIT-REPORT.md`

**Approved decision constraints applied:** Phase 1 is JaaS stabilization only; Doctor Call Start and feature branch excluded; DB baseline `main`; V43 excluded; DB is source of truth for persisted session information; info retrievable when JaaS unavailable; stored info must not look joinable without route; promotion follows domain rules independent of JaaS; joinability separate from lifecycle; `PUT /session/link` must not fail merely because JaaS disabled; `room` preserved with no breaking API changes; migrations tests preserved and reviewed; PostgreSQL tests use disposable DB; `SessionServiceTest.readingInsideTheWindowStartsTheSession` preserved and adapted to both modes.

---

## 4. Classification Table

### 4.1 Modified source, configuration, tests, and frontend (14 files)

| Path | Git | Change summary (actual diff) | Feature / behavior | Classification | Reason | Dependencies / conflicts | Evidence | Recommended disposition |
|---|---|---|---|---|---|---|---|---|
| `.env.example` | `M` | Comments only (`+6/-4`): says JaaS is the only provider; disabled/misconfigured virtual session requests answer `503 SRV-002`. No variable/default changed. | Config documentation for JaaS | **NEEDS REVIEW** | Documents `503` on disabled JaaS, which conflicts with approved requirement that persisted session info is retrievable and `PUT /session/link` works when JaaS is disabled. | Conflicts with approved disabled-JaaS contract; matches working-tree `SessionService` change. | Lines 17–22; diff hunk `@@ -14,10 +14,12 @@`. | Keep disabled-JaaS note out of Phase 1 until contract is corrected; then update comment to approved behavior. Do not include as-is. |
| `backend/src/main/resources/application.properties` | `M` | Comment block for `hamyar.jaas.*` only (`+4/-4`); no property key/default changed. Says disabled → `503 SRV-002`. | Configuration comments for JaaS | **NEEDS REVIEW** | Same conflict: comment encodes unapproved `503` behavior. | Same as `.env.example`; property values unchanged. | Lines 74–78; diff `@@ -71,10 +71,10 @@`. | Update comment after contract fix; do not retain as-is. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java` | `M` | Javadoc only (`+5/-5`); says disabled session endpoint answers `503 SRV-002`. No field or startup validation changed. | JaaS config documentation | **NEEDS REVIEW** | Javadoc conflicts with approved disabled-JaaS behavior; no functional need for this change. | Conflicts with `SessionService` contract decision; coupled to `.env.example`/`application.properties`. | Lines 8–12; diff hunk `@@ -5,11 +5,11 @@`. | Revert/avoid as-is or rewrite to approved contract when authorized. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java` | `M` | OpenAPI/Javadoc only (`+15/-8`): adds `503 SRV-002` response; says `PUT /session/link` always answers `422 BIZ-010`; describes `meeting` as room name. No route/signature change. | Session API documentation | **NEEDS REVIEW** | Encodes `503` and always-`422` policies that conflict with approved disabled-JaaS decisions; also documents room naming tied to the breaking rename. | Conflicts with owner contract; branch `dcc1c2e` adds `POST /session/start` here (excluded). | Lines 59–78, 96–98; diff `@@ -56,11 +56,14 @@`, `@@ -70,7 +70,9 @@`, `@@ -88,9 +88,9 @@`. | Revert/rework docs to approved contract; exclude call-start endpoint additions if branch is touched later. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java` | `M` | Javadoc/Schema text only (`+4/-3`): `meeting` said to be returned for virtual visits; `503` when unconfigured. No record component change. | Session response documentation | **NEEDS REVIEW** | Text conflicts with approved disabled-JaaS retrieval; links to `503` behavior. | Coupled to `SessionService` and `SessionMeetingResponse` rename. | Lines 10–14, 29–33; diff hunks `@@ -9,11 +9,12 @@`, `@@ -28,7 +28,7 @@`. | Align description with approved contract; keep additive fields compatible. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java` | `M` | Renames record component `String room` → `String roomName` (`+4/-4`); Javadoc/Schema wording changes. | Public API JSON contract (`meeting.room` → `meeting.roomName`) | **NEEDS REVIEW** | **Breaking API change.** Approved decision requires preserving `room`, no rename/removal; `roomName` only if genuinely required and additive. | Conflicts with `main`/feature (`room`); forces changes in `SessionControllerTest`, `SessionServiceTest`, `JaasAttendanceEndToEndAcceptanceTest`, `appointmentService.ts`, frontend tests. | `SessionMeetingResponse.java:26`; `main` at `:26` has `String room`; Stage A/D1 findings; JSON tests at `SessionControllerTest.java:69,82` and `JaasAttendanceEndToEndAcceptanceTest.java:308,310`. | Restore `String room`; if `roomName` is needed, add it additively only after owner approval and update OpenAPI/tests/frontend deliberately. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` | `M` | Three hunks: Javadoc (`JaaS only`, `503`); `session()` throws `IntegrationUnavailableException` when `!jaasProperties.isEnabled()` and moves `startIfScheduled` after guard; `updateLink()` always throws `BusinessRuleViolationException` (`422 BIZ-010`) removing disabled write. | Core JaaS session behavior | **NEEDS REVIEW** | **Conflicts with all disabled-JaaS owner decisions:** no persisted session info returned; promotion skipped when disabled; `PUT /session/link` fails solely because JaaS is disabled. Also breaks preserved `readingInsideTheWindowStartsTheSession` test. | Depends on `JaasProperties`; conflicts with `main`/feature behavior; drives `SessionServiceTest` error and frontend `503` handling. | `SessionService.java:102–105` guard/throw; `:106` promotion after guard; `:132–148` updateLink always throws; `main` `:99–105`, `:141–150`; saved Surefire error at `SessionService.java:103` / test `:250`. | Do not retain as-is. Rework in authorized Phase 1: retrieve persisted info when disabled; promote regardless of JaaS; updateLink persists subject to existing auth/status/validation; keep JaaS-enabled flow unchanged. |
| `backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java` | `M` | Adds import; changes two assertions `$.meeting.room` → `$.meeting.roomName`; adds `unconfiguredJaasIsUnavailable` expecting `503 SRV-002` and no `joinUrl`. | Controller/API test | **NEEDS REVIEW** | Tests the breaking field rename and unapproved `503` disabled contract; does not test approved disabled info retrieval. | Depends on `SessionMeetingResponse` rename and `SessionService` behavior; conflicts with owner decisions. | Lines 69, 82, 93–103; `main` assertions at lines 68, 81 use `$.meeting.room`. | Rework tests after contract fix: keep `room` assertions; replace `503` test with disabled-info/joinability tests; preserve existing controller coverage. |
| `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java` | `M` | Imports added; asserts `meeting().roomName()`; replaces `disabledJaasKeepsThePreviousResponse` with `disabledJaasRefusesTheVirtualSession` expecting exception; adds `updateLinkIsAlwaysRefused`; does not enable JaaS in preserved `readingInsideTheWindowStartsTheSession`. | Service tests | **NEEDS REVIEW** | Tests conflict with approved disabled-JaaS contract and enforce always-`422` update policy; preserved promotion test still fails under current implementation per saved report; missing disabled retrieval and disabled promotion tests. | Depends on `SessionService`; `readingInsideTheWindowStartsTheSession` at `:242–255` is in error per saved Surefire report; `main` disabled test expected stored `joinUrl` (`main:212–223`). | Working lines 125–128, 214–255; saved `backend/target/surefire-reports/ir.ArkByte.hamyar.service.SessionServiceTest.txt` (17 run, 0 fail, 1 error; error at `SessionService.java:103` / test `:250`), historical only. | Preserve promotion test; adapt to approved contract and test both JaaS-enabled and disabled behavior; add disabled info/promotion/updateLink tests; keep `room` accessor. |
| `backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java` | `M` | JSON path assertions changed `$.meeting.room` → `$.meeting.roomName` (`+2/-2`). | JaaS acceptance test | **NEEDS REVIEW** | Follows breaking rename; conflict with preserve-`room` decision. | Depends on `SessionMeetingResponse` rename; requires PostgreSQL/disposable DB for execution (`BLOCKED` for run). | Lines 308, 310; diff hunk `@@ -305,9 +305,9 @@`. | Restore `$.meeting.room` assertions after contract fix; rerun only with authorized test DB later. |
| `backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java` | `M` | Adds one test (`+10`): `roomUrlFollowsTheJaasFormat` asserts `https://8x8.vc/{APP_ID}/{room}`, `roomOf(url(room)) == room`, and URL without App ID is not recognized. | JaaS room URL test | **APPROVED FOR PHASE 1** | Directly tests existing JaaS room URL contract; additive test only; no Doctor Call Start, no API break, no unrelated behavior. | Depends on existing `JaasRoomService`/`MeetingUrlGenerator`; no conflict with owner decisions. | Lines 59–67; Stage D1/D2 context. | Keep as Phase 1 test; review assertion style in authorized test stage if desired. |
| `frontend/src/features/appointments/AppointmentDetailPage.tsx` | `M` | Large JaaS UI diff (`+174/-44`): stops auto-fetching session for VIRTUAL visits (only fetch on Join click); adds `handleJoinMeeting`, token/domain/appId/roomName validation, expiry check, `503`/`403 AUTH-012`/`BIZ-004` handling; renders Join button and `JaasMeeting`; removes raw `joinUrl` display for virtual visits. | Frontend JaaS join flow / appointment detail | **NEEDS REVIEW** | Mixed scope: JaaS join UI is Phase 1-relevant, but change depends on `meeting.roomName` (breaking) and conflicts with approved requirement to show persisted session information when JaaS is unavailable (VIRTUAL auto-fetch skipped at `:125–132`; `503` becomes join error at `:439–442`). | Depends on `appointmentService.ts` `roomName`, `JaasMeeting.tsx`, and backend `503` behavior; touches appointment detail UI also used for payment/cancel/regression flows. | Lines 125–132, 379–445, 698–765; test names changed at `AppointmentDetailPage.test.tsx:264,676`. | Split/rework in Phase 1: keep additive JaaS join UI; consume preserved `room`; preserve persisted session info display and lifecycle behavior when JaaS unavailable; keep payment/cancel behavior unchanged. |
| `frontend/src/features/appointments/AppointmentDetailPage.test.tsx` | `M` | Extensive JaaS test fixture/update (`+322` area): mocks `jitsiExternalApi`, adds `FakeJitsiMeetExternalAPI`, changes wallet-payment session test to lazy join, adds join/error/expiry/leave/duplicate-click tests, updates `roomName` fixtures/assertions. | Frontend appointment/JaaS tests | **NEEDS REVIEW** | Aligned with unapproved lazy-fetch/`roomName` behavior; does not test persisted session info when JaaS disabled; modifies tests around payment/cancel flows. | Depends on `AppointmentDetailPage.tsx`, `appointmentService.ts`, `JaasMeeting.tsx`, `jitsiExternalApi` mock; conflicts with approved contract. | Test cases at lines 264, 676, 817, 850, 886, 911, 934, 956, 981; `jaasSession` fixture `:191–208`; payment test changes `:264–289`. | Rework tests to approved contract: verify disabled persisted info view, preserved payment behaviors, `room` compatibility; keep leave/error/duplicate tests where valid. |
| `frontend/src/services/appointmentService.ts` | `M` | Extracts `SessionMeetingInfo` and renames `meeting.room` → `meeting.roomName` (`+16/-?` diff). | Frontend API type contract | **NEEDS REVIEW** | Frontend type now expects breaking `roomName`; conflicts with preserve-`room` decision and `main` interface (`room` at `main:172`). | Depends on backend JSON field; used by `AppointmentDetailPage.tsx` and tests. | Lines 165–178; `main` lines 169–175 have `room?: string`. | Restore `room` in type (or add optional additive `roomName` only if approved); update callers after contract fix. |

### 4.2 Modified backend architecture documentation (17 files)

All 17 files are `M`, contain Persian documentation additions (guide + As-Is + To-Be + Gap + changes), and are mixed-scope: they update module-wide counts, describe the multi-provider target (future phases), and assert working-tree behavior (`V43` columns, `roomName`, disabled `503`, always-`422`) that is not the approved Phase 1 baseline. They are classified **NEEDS REVIEW** because mixed-scope documentation must be separated and corrected before Phase 1.

| Path | Git | Summary / behavior | Classification | Reason / dependencies | Recommended disposition |
|---|---|---|---|---|---|
| `backend/docs/backend-architecture/README.md` | `M` | Adds As-Is/To-Be/Gap, count refresh (28 controllers, 44 entities, V1–V44, 134 test files), links doc 17. | **NEEDS REVIEW** | Mixed Phase 1 vs future-phase content; repeats unapproved counts/`V43`/`503` claims. | Split Phase 1-relevant updates; remove/correct unapproved claims; keep doc 17 out of Phase 1 unless approved. |
| `backend/docs/backend-architecture/01-system-overview.md` | `M` | As-Is JaaS-only, target provider selection/fallback, counts incl. V43 columns, corrections. | **NEEDS REVIEW** | Mixed scope + relies on untracked `V43` and unapproved working-tree behavior. | Separate/correct after contract decisions; do not present V43 as current baseline. |
| `backend/docs/backend-architecture/02-overall-architecture.md` | `M` | As-Is modular monolith/JaaS; To-Be provider port/selection/failover; gap. | **NEEDS REVIEW** | Future-phase target plus current-behavior claims; mixed scope. | Keep future-phase design separate from Phase 1 stabilization docs. |
| `backend/docs/backend-architecture/03-modules-and-packages.md` | `M` | Module list 16 packages; video/JaaS component summary; To-Be provider components. | **NEEDS REVIEW** | Mixed scope; describes multi-provider target and may treat working tree as baseline. | Separate Phase 1 JaaS facts from Phase 2–4 design. |
| `backend/docs/backend-architecture/04-architectural-layers.md` | `M` | As-Is layers; says `SessionService.session` runs `startIfScheduled` and `updateLink` always `422`; mentions `roomName`. | **NEEDS REVIEW** | Documents behavior that conflicts with approved disabled contract; mixed scope. | Correct to approved contract before merging. |
| `backend/docs/backend-architecture/05-api-and-endpoints.md` | `M` | As-Is/To-Be endpoint docs; cross-references session contract and target APIs. | **NEEDS REVIEW** | Mixed scope; may encode `503`/`422`/`roomName` and future endpoints. | Split Phase 1 API compatibility notes from future endpoints; verify against OpenAPI. |
| `backend/docs/backend-architecture/06-authentication-and-authorization.md` | `M` | As-Is auth/authorization summary and To-Be provider security. | **NEEDS REVIEW** | Mixed scope; broad doc refresh beyond Phase 1; must preserve auth behavior. | Separate unrelated auth doc refresh; verify no behavior change implied. |
| `backend/docs/backend-architecture/07-database-architecture.md` | `M` | Says 44 migrations, JaaS tables, `V43` columns/constraints, target `VirtualSession` fields. | **NEEDS REVIEW** | Presents untracked `V43` as current schema; conflicts with `main` baseline and migration decision. | Remove/correct V43-as-current claims; separate future migration design. |
| `backend/docs/backend-architecture/08-redis-and-caching.md` | `M` | Guide + As-Is/To-Be/Gap refresh. | **NEEDS REVIEW** | Mixed scope; not required for JaaS stabilization. | Exclude from Phase 1 change set or review separately. |
| `backend/docs/backend-architecture/09-email-and-notifications.md` | `M` | Guide + As-Is/To-Be/Gap refresh. | **NEEDS REVIEW** | Mixed scope; touches notification documentation unrelated to JaaS; no notification behavior change in working tree. | Exclude/separate; confirm no notification behavior change. |
| `backend/docs/backend-architecture/10-configuration-and-startup.md` | `M` | Guide + JaaS config/startup claims. | **NEEDS REVIEW** | Mixed scope; may repeat disabled `503` behavior. | Correct JaaS section after owner contract; exclude unrelated edits. |
| `backend/docs/backend-architecture/11-business-execution-flows.md` | `M` | Adds flows incl. JaaS/session and future phases. | **NEEDS REVIEW** | Mixed scope; large (+88) documentation addition, not required for JaaS stabilization. | Separate Phase 1 flow docs from future-phase flows. |
| `backend/docs/backend-architecture/12-module-dependencies.md` | `M` | Adds dependency description incl. video module and target architecture. | **NEEDS REVIEW** | Mixed scope; future-phase design. | Split/review separately. |
| `backend/docs/backend-architecture/13-error-handling-and-validation.md` | `M` | Adds error/validation docs incl. `422 BIZ-010`, `503 SRV-002`. | **NEEDS REVIEW** | Encodes unapproved disabled `503`/always-`422` policy; mixed scope. | Correct after contract decision; exclude unrelated edits. |
| `backend/docs/backend-architecture/14-testing-architecture.md` | `M` | Adds testing architecture incl. video/JaaS tests and gaps. | **NEEDS REVIEW** | Mixed scope; claims test coverage/current behavior not executed in this phase. | Review against actual tests; separate Phase 1 test docs. |
| `backend/docs/backend-architecture/15-architectural-evaluation.md` | `M` | Adds evaluation of video slice + target architecture. | **NEEDS REVIEW** | Mixed scope; future-phase evaluation and current-tree assumptions. | Separate Phase 1 assessment from Phase 2–4 design. |
| `backend/docs/backend-architecture/16-developer-learning-roadmap.md` | `M` | Adds current counts/roadmap and future topics. | **NEEDS REVIEW** | Mixed scope; not required for JaaS stabilization; repeats unverified counts. | Exclude/separate; verify counts before any future update. |

### 4.3 Untracked files (19 files)

| Path | Git | Change summary / behavior | Classification | Reason / dependencies | Evidence | Recommended disposition |
|---|---|---|---|---|---|---|
| `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql` | `??` | Adds `call_started_at`, `call_started_by_user_id`, FK, pair/status constraints to `virtual_sessions` (Doctor Call Start migration). | **OUT OF SCOPE FOR PHASE 1** | Doctor Call Start is explicitly excluded; V43 is feature-branch-only, absent `main`, and must not be included/applied in Phase 1. | SHA-256 `e25f0291…` identical to `feat/jaas-01-doctor-call-start`; absent `main`; Stage A/D1/D2. | Do not stage/execute/delete in D3; owner decides disposition later (keep untracked or handle in separate call-start work). |
| `frontend/src/features/appointments/JaasMeeting.tsx` | `??` | New React component for JaaS IFrame meeting: loads external API, creates one instance with `roomName: appId/room`, listens `readyToClose`, cleans up/disposes, loading/error/retry/leave UI. | **APPROVED FOR PHASE 1** | Additive JaaS frontend integration directly supporting Phase 1; consistent with owner decisions; no Doctor Call Start; internal prop name does not change public API. | Lines 1–117; component tests exist in `JaasMeeting.test.tsx`. | Keep for Phase 1; integrate with preserved `room` mapping and run frontend tests in authorized stage. |
| `frontend/src/features/appointments/JaasMeeting.test.tsx` | `??` | New component tests (4 `it` cases): single instance/rerender, dispose/removeListener on unmount, `readyToClose` callback, load failure/retry. | **APPROVED FOR PHASE 1** | Direct tests for approved JaaS UI component; additive test only. | Test cases at lines 72, 96, 114, 128. | Keep; optionally extend direct loader tests later. |
| `frontend/src/services/jitsiExternalApi.ts` | `??` | New script loader: builds `https://{domain}/{appId}/external_api.js`, caches shared promise, injects script, cleans up on error, retry cache reset. | **NEEDS REVIEW** | JaaS-scoped and additive, but no direct tests exist (component tests mock it; Stage C confirmed no direct test); untracked origin unique to working tree; needs explicit verification of script loading/caching/error cleanup. | Lines 28–95; Stage C `4.6` states no direct `jitsiExternalApi.ts` tests. | Review and add focused tests/security check before Phase 1 inclusion; keep out until verified. |
| `docs/features/jaas-deployment.md` | `??` | New JaaS deployment guide (credentials, env vars, server setup, rooms, `503` when disabled, `PUT` always refused). | **NEEDS REVIEW** | Phase 1-relevant documentation, but states disabled JaaS answers `503` and `PUT /session/link` always refused, conflicting with approved owner decisions. | Lines 35, 41, 56–59, 70–71. | Correct to approved contract before Phase 1 inclusion; do not treat as approved baseline. |
| `backend/docs/backend-architecture/17-video-provider-architecture.md` | `??` | New 175-line Persian doc: current JaaS-only as-is and target multi-provider architecture, provider abstraction/selection, fallback, self-hosted Jitsi, failover, target fields. | **OUT OF SCOPE FOR PHASE 1** | Primarily future-phase (Phases 2–4) architecture design; not Phase 1 JaaS stabilization. Also contains inaccurate as-is claims (`V43`, `503`, `roomName`). | Sections `الف`/`ب`/`ج`; lines 17, 24, 28–29, 44, 166. | Exclude from Phase 1 change set; keep as future-phase design reference after correcting as-is claims separately. |
| `backend/docs/PRD.md` | `??` | 595-line PRD for multi-provider video calling, including Phase 1 JaaS requirements and Phases 2–4. | **OUT OF SCOPE FOR PHASE 1** | Requirements/reference document covering all phases, not a Phase 1 implementation change; provenance/ownership as an untracked file to confirm separately. | Headings `# Phase 1 — JaaS Completion` line 92; API compatibility lines 438–440; NFR compatibility line 529. | Keep as reference outside Phase 1 delivery; owner may decide repository tracking separately. |
| `backend/docs/project_instructions.md` | `??` | Process/development-order instructions for the project (phases, workflow, scope protection, commit rules). | **OUT OF SCOPE FOR PHASE 1** | Repository/process governance document, not JaaS stabilization code or Phase 1 deliverable. | Lines 1–68. | Keep outside Phase 1 code change set; owner decides tracking separately. |
| `Architecture.md` | `??` | 184-line Persian root architecture overview of multi-provider system: As-Is JaaS and To-Be provider model, Mermaid diagrams, references, mentions `V43`/`503`/`422`. | **OUT OF SCOPE FOR PHASE 1** | Entirely multi-provider/future-phase architecture summary, not Phase 1 stabilization; contains unapproved current-state claims. | Lines 9, 30, 44, 51, 58, 127. | Exclude from Phase 1 change set; keep for later architecture review and correct as-is claims separately. |
| `Progress.md` | `??` | 134-line Persian project progress/status document covering Phases 1–4, counts, completed docs, open gaps; calls `V43` part of Phase 1 status. | **NEEDS REVIEW** | Mixed-scope planning doc spanning all phases; contains `V43`/`503`/`422` claims and unverified test/status statements. | Lines 9–25, 27–40, 56, 77–109, 114. | Separate Phase 1 status from future phases; correct against approved decisions before any Phase 1 inclusion. |
| `Testing-Strategy.md` | `??` | 213-line Persian test strategy for multi-provider system, 17 scenarios, existing tests, phases, execution commands; treats `disabledJaasRefusesTheVirtualSession`/`503` as current and Phase 1 includes target fields/V45. | **NEEDS REVIEW** | Mixed-scope and conflicts with approved disabled contract/Phase 1 scope; test-execution instructions are not authorized. | Lines 11, 30–63, 73–140, 182–204; line 133 lists future fields/V45 in Phase 1. | Rework strategy to approved Phase 1 scope/contract before adoption; do not execute tests from it now. |
| `PHASE-0-AUDIT-EVIDENCE.md` | `??` | 1282-line Phase 0 read-only audit evidence report. | **OUT OF SCOPE FOR PHASE 1** | Audit/governance artifact, not Phase 1 implementation. | Header lines 1–8; Stage A inventory. | Keep as audit record; do not mix into Phase 1 delivery. |
| `PHASE-0-FINAL-READINESS-REPORT.md` | `??` | 604-line Phase 0 final readiness audit report. | **OUT OF SCOPE FOR PHASE 1** | Audit/governance artifact, not Phase 1 implementation. | Header lines 1–8. | Keep as audit record; do not mix into Phase 1 delivery. |
| `PHASE-0-STAGE-A-GIT-DISPOSITION-REPORT.md` | `??` | 400-line Stage A Git disposition audit report. | **OUT OF SCOPE FOR PHASE 1** | Audit/governance artifact, not Phase 1 implementation. | Header lines 1–14. | Keep as audit record; do not mix into Phase 1 delivery. |
| `PHASE-0-STAGE-B-TEST-ENVIRONMENT-READINESS-REPORT.md` | `??` | 376-line Stage B test environment readiness audit report. | **OUT OF SCOPE FOR PHASE 1** | Audit/governance artifact, not Phase 1 implementation. | Header lines 1–8. | Keep as audit record; do not mix into Phase 1 delivery. |
| `PHASE-0-STAGE-C-TEST-SAFETY-AND-EXECUTION-PLAN.md` | `??` | 709-line Stage C test safety and execution authorization plan. | **OUT OF SCOPE FOR PHASE 1** | Audit/planning artifact; grants no execution authorization, not Phase 1 implementation. | Header lines 1–8. | Keep as audit record/plan reference; do not treat as execution authorization. |
| `PHASE-0-STAGE-D1-JAAS-CONTRACT-RECONCILIATION-REPORT.md` | `??` | 352-line Stage D1 JaaS contract reconciliation audit report. | **OUT OF SCOPE FOR PHASE 1** | Audit/governance artifact, not Phase 1 implementation. | Header lines 1–8. | Keep as audit record; do not mix into Phase 1 delivery. |
| `PHASE-0-STAGE-D2-OWNER-DECISION-AND-PHASE-1-ENTRY-GATE.md` | `??` | 225-line Stage D2 decision/entry-gate report; records D1–D10 as unapproved. | **OUT OF SCOPE FOR PHASE 1** | Audit/decision-preparation artifact, not Phase 1 implementation; historical decisions superseded in part by current approved constraints prompt. | Header lines 1–8; decision rows 92–103. | Keep as audit record; use current owner-approved constraints for Phase 1. |
| `PHASE-1-JAAS-AUDIT-REPORT.md` | `??` | 499-line Phase 1 JaaS audit report (read-only audit). | **OUT OF SCOPE FOR PHASE 1** | Audit artifact, not implementation; describes pre-change risks/behavior. | Header lines 1–8. | Keep as audit record; do not mix into Phase 1 code delivery. |

---

## 5. Detailed Justification for Each Classification

### 5.1 APPROVED FOR PHASE 1 (3 files)

- **`backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java`** — Only adds `roomUrlFollowsTheJaasFormat` (`:59–67`) for existing JaaS room URL/room-extraction behavior. It does not introduce call-start, change API shape, or touch unrelated modules. `VERIFIED` source; test execution `NOT VERIFIED`. Recommendation: keep as Phase 1 test; verify assertion quality when tests are authorized.
- **`frontend/src/features/appointments/JaasMeeting.tsx`** — New JaaS meeting component (`:1–117`) that loads the Jitsi IFrame API, creates one instance, removes its listener, disposes on unmount, handles failures/retry/leave. Its `roomName` is an internal prop/Jitsi SDK option, not a public Hamyar API field. It is additive and directly supports Phase 1 frontend integration. `VERIFIED` source; no runtime verification. Recommendation: keep, but connect it through a mapping that preserves the API `room` field.
- **`frontend/src/features/appointments/JaasMeeting.test.tsx`** — Four component tests (`:72,96,114,128`) cover single instance/rerender, cleanup, `readyToClose`, and retry. Additive test-only change. `VERIFIED` source. Recommendation: keep; loader itself still needs direct tests.

### 5.2 OUT OF SCOPE FOR PHASE 1 (13 files)

- **`V43__jaas_doctor_call_start.sql`** — Doctor Call Start migration; explicitly excluded. It is untracked, absent from `main`, and byte-identical to the feature-branch file (SHA-256 `e25f0291c9f64b2a566cb15faca1ea12947e0fe319249ab6533f9509c151795c`). It alters `virtual_sessions` with call-start columns/FK/checks (`V43` lines 12–31). Do not include in Phase 1; do not execute. `VERIFIED`
- **`Architecture.md`, `backend/docs/backend-architecture/17-video-provider-architecture.md`** — Future multi-provider architecture/design (provider abstraction, centralized selection, self-hosted Jitsi, shared fallback, failover). They also contain as-is claims that conflict with `main`/approved decisions (`V43` columns, disabled `503`, always-`422`, `roomName`). They are not Phase 1 JaaS stabilization changes. Exclude from Phase 1 delivery; correct as-is claims separately if retained. `VERIFIED` by content inspection.
- **`backend/docs/PRD.md`, `backend/docs/project_instructions.md`** — Requirements and process-governance references, not Phase 1 implementation. They cover all phases and must not be treated as an implementation change set. Owner may decide later whether to track them. `VERIFIED`
- **Eight audit reports (`PHASE-0-*`, `PHASE-1-JAAS-AUDIT-REPORT.md`)** — Read-only audit/governance artifacts created in earlier stages. They must not be included in the Phase 1 code change set. Stage C/D2 reports explicitly grant no execution authorization. `VERIFIED`

### 5.3 NEEDS REVIEW (34 files)

**A. Backend contract and disabled-JaaS behavior (6 files).**
- `SessionService.java` is the central conflict. Working tree checks `!jaasProperties.isEnabled()` and throws `IntegrationUnavailableException` (`:102–105`) before `startIfScheduled` (`:106`), so a disabled-JaaS read neither returns persisted info nor promotes `SCHEDULED` to `IN_PROGRESS`. `updateLink` always throws `422 BIZ-010` (`:146–148`), removing disabled write. This conflicts with the mandatory decisions (DB source of truth; persisted info retrieval; promotion independent of JaaS; joinability separate; link update must not fail solely because JaaS is disabled). It is mixed with otherwise valid JaaS-enabled flow code; the file must not be approved as-is. `VERIFIED`
- `SessionMeetingResponse.java` renames `String room` (`main:26`) to `String roomName` (`:26`), a breaking JSON change. Owner decision: preserve `room`; add `roomName` only if genuinely required and additively. `VERIFIED`
- `SessionController.java`, `SessionInfoResponse.java`, `JaasProperties.java`, `.env.example`, and `application.properties` only carry documentation/comments that repeat the conflicting `503`/always-`422` policy (and `room name` wording). They are not functional fixes, but they would document an unapproved contract. Separate/revert until the contract is corrected. `VERIFIED`

**B. Backend tests aligned to conflicting contract (3 files).**
- `SessionControllerTest.java`, `SessionServiceTest.java`, `JaasAttendanceEndToEndAcceptanceTest.java` change `room` assertions to `roomName` and/or enforce `503`/always-`422` behavior. `SessionServiceTest` replaces the prior disabled test (`main:212–223` expected stored `joinUrl`) with `disabledJaasRefusesTheVirtualSession` (`:214–226`) and adds `updateLinkIsAlwaysRefused` (`:228–239`). The preserved `readingInsideTheWindowStartsTheSession` (`:241–255`) still never enables JaaS and has a saved historical error at `SessionService.java:103`/test `:250`. Tests do not cover the approved disabled-JaaS retrieval, disabled promotion, or disabled link update. `VERIFIED` source; historical test result only, no rerun. `PARTIALLY VERIFIED`

**C. Frontend JaaS flow and type contract (3 files).**
- `AppointmentDetailPage.tsx` mixes useful additive JaaS join UI with behavior conflicts: it skips session loading for all `VIRTUAL` appointments (`:125–132`), so persisted session info is not shown on page load; it treats `503` as join error (`:439–442`); it reads `meeting.roomName` (`:407`). It also modifies tests around wallet-payment behavior. Split: retain JaaS join/error/leave/expiry UI; restore retrieval/display of persisted session information when JaaS is unavailable; consume preserved `room`; keep appointment/payment/cancel behavior unchanged. `VERIFIED`
- `AppointmentDetailPage.test.tsx` is updated to the lazy-join/`roomName` behavior and adds many JaaS tests (`:817–1011`) plus changes the wallet payment session test (`:264–289`). It lacks disabled-info-view coverage and relies on `roomName`. Rework after contract decision. `VERIFIED`
- `appointmentService.ts` changes `SessionInfo.meeting.room` (`main:172`) to `SessionMeetingInfo.roomName` (`:168`). Breaking frontend contract alignment; restore `room` or use approved additive field. `VERIFIED`

**D. JaaS loader with test gap (1 file).**
- `jitsiExternalApi.ts` is JaaS-scoped and additive, but it has no direct tests (component tests mock `loadJitsiExternalApi`; Stage C confirmed no direct test file). It builds a remote script URL from server values and caches promises; this needs direct tests for URL construction, single-injection/cache, failure cleanup, and retry before approval. `VERIFIED` source; `NOT VERIFIED` runtime.

**E. Phase 1-relevant doc conflicting with approved decisions (1 file).**
- `docs/features/jaas-deployment.md` documents deployment steps, but states disabled JaaS returns `503` (`:35,:58–59`) and `PUT /session/link` is refused (`:70–71`). Must be corrected to the approved contract before inclusion. `VERIFIED`

**F. Mixed-scope planning docs (2 files).**
- `Progress.md` spans Phases 1–4, claims `V43` is part of current Phase 1 status (`:37`), and restates `422`/`503` as current (`:56`). Separate approved Phase 1 items from future phases and correct claims. `VERIFIED`
- `Testing-Strategy.md` covers all phases, treats `disabledJaasRefusesTheVirtualSession`/`503` as the current JaaS-unavailable test (`:85`), and places future fields/migration `V45` in Phase 1 acceptance (`:133`). Rework to approved Phase 1 scope/contract; do not execute its commands without authorization. `VERIFIED`

**G. Modified backend architecture docs (17 files).** All 17 (`README.md`, `01`–`16`) were inspected: each adds a guide + As-Is/To-Be/Gap + changes section, with module-wide count updates and multi-provider target descriptions. They have mixed scope (Phase 1 vs future phases; unrelated module docs) and several state `V43` columns, `roomName`, disabled `503`, or always-`422` as current (`01:8`, `04:15`, `07`, `13`, `17`). They must be separated/corrected before Phase 1. `VERIFIED`

---

## 6. Approved-for-Phase-1 File List

1. `backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java`
2. `frontend/src/features/appointments/JaasMeeting.tsx`
3. `frontend/src/features/appointments/JaasMeeting.test.tsx`

**Condition:** These approvals are for the change content only; integration must use the preserved `room` contract, and test execution still requires separate authorization. `RECOMMENDATION ONLY`

## 7. Out-of-Scope File List (13)

1. `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql`
2. `Architecture.md`
3. `backend/docs/backend-architecture/17-video-provider-architecture.md`
4. `backend/docs/PRD.md`
5. `backend/docs/project_instructions.md`
6. `PHASE-0-AUDIT-EVIDENCE.md`
7. `PHASE-0-FINAL-READINESS-REPORT.md`
8. `PHASE-0-STAGE-A-GIT-DISPOSITION-REPORT.md`
9. `PHASE-0-STAGE-B-TEST-ENVIRONMENT-READINESS-REPORT.md`
10. `PHASE-0-STAGE-C-TEST-SAFETY-AND-EXECUTION-PLAN.md`
11. `PHASE-0-STAGE-D1-JAAS-CONTRACT-RECONCILIATION-REPORT.md`
12. `PHASE-0-STAGE-D2-OWNER-DECISION-AND-PHASE-1-ENTRY-GATE.md`
13. `PHASE-1-JAAS-AUDIT-REPORT.md`

## 8. Needs-Review File List (34)

**Modified (30):** `.env.example`; `backend/src/main/resources/application.properties`; `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java`; `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java`; `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java`; `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java`; `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java`; `backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java`; `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java`; `backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java`; `frontend/src/features/appointments/AppointmentDetailPage.tsx`; `frontend/src/features/appointments/AppointmentDetailPage.test.tsx`; `frontend/src/services/appointmentService.ts`; all 17 files under `backend/docs/backend-architecture/` (`README.md`, `01`–`16`).

**Untracked (4):** `Progress.md`; `Testing-Strategy.md`; `docs/features/jaas-deployment.md`; `frontend/src/services/jitsiExternalApi.ts`.

---

## 9. Protected-Area Impact Assessment

| Protected area | Change(s) affecting it | Necessary for JaaS stabilization? | Does it change existing behavior? | Safe to retain in Phase 1? | Required regression tests |
|---|---|---|---|---|---|
| Appointment lifecycle | `SessionService.session` promotion order (`:102–106`); `AppointmentDetailPage` skips VIRTUAL session fetch on load (`:125–132`); frontend appointment detail tests changed around payment/cancel (`AppointmentDetailPage.test.tsx:264–289`, etc.). | Promotion independence is required; lazy-fetch change is not required. | **Yes:** disabled reads no longer promote `SCHEDULED`; VIRTUAL detail pages no longer load session info automatically. | **No, not as-is.** Conflicts with approved decisions; must be reworked before Phase 1. | `SessionServiceTest.readingInsideTheWindowStartsTheSession` for both JaaS enabled and disabled; disabled read promotion; appointment status eligibility (PENDING/CONFIRMED vs cancelled/completed/expired); frontend appointment detail cancel/payment/load regressions. |
| Payment and wallet | `AppointmentDetailPage.tsx` shares appointment detail flow; `AppointmentDetailPage.test.tsx` changes wallet-payment session test (`:264–289`) and other payment tests remain. No backend payment/wallet file is modified in the working tree. | No payment change is needed for JaaS stabilization. | Frontend test expectations around session fetch after wallet payment changed; production payment code paths otherwise appear unchanged in actual diff. | **Caution:** payment behavior must remain intact; test change needs review. | Re-run existing wallet payment, countdown/expiry, insufficient-balance, duplicate-payment, cancel tests in authorized stage; verify no session fetch breaks payment confirmation UI. |
| Authentication and authorization | `SessionService.session` still uses `findByIdForParty`; `updateLink` still uses `findByIdAndDoctorUserId`; controller auth annotations unchanged. `AppointmentDetailPage` error handling for `403 AUTH-012`. No auth config/security file modified. | Preserving authorization is required; no auth changes are approved. | No direct auth logic change in working-tree diff; error handling/response behavior changed. | Mostly neutral, but must verify disabled-info path preserves party/ownership checks. | Tests for unauthorized party (`403 AUTH-011`/`RES-001`), anonymous `401 AUTH-002`, doctor ownership for `PUT`, window errors `403 AUTH-012`, and no secret/token leakage in disabled responses. |
| Existing JaaS integration | Backend session contract, DTO field rename, controller docs, tests, frontend join UI, new `JaasMeeting`/loader, docs. | Core target of Phase 1. | **Yes:** disabled response changed to `503`; `room` renamed; frontend join flow added/lazy fetch; tests changed. | **Only approved components** (`JaasMeeting*`, `JaasRoomServiceTest`) are safe content; backend contract changes need review/rework. | JaaS-enabled tokens/room/moderation/expiry; disabled persisted info; join/leave/error UI; room format; malformed/expired token handling; webhook regression (not modified but required). |
| Notifications and reminders | No notification/reminder source or test file modified in working tree. | No. | No direct code change observed. | Not affected by working tree; verify no accidental impact from doc/test changes. | Existing notification/reminder tests rerun in authorized phase; confirm no behavior change. |
| Availability and scheduling | No availability/scheduling production file modified in working tree. Feature branch `4ad5133` touches availability-slot files (out of Phase 1; not in working tree). | No. | No working-tree change observed; feature-branch changes excluded. | Not affected in working tree; keep feature-branch availability work out. | Existing availability-slot tests rerun; confirm no V43/feature-branch changes included. |
| Database migrations | Untracked `V43`; tracked `V44` untouched. Migration test version assertions stale (`41` vs `44`). | `V43` is Doctor Call Start, not needed; Phase 1 should not include it. | `V43` would alter schema if applied; not applied in this audit. `V44` remains baseline. | **No to V43 in Phase 1.** Keep `main` baseline and preserve tests. | Do not run migrations. Review migration test assertions per purpose and `main` baseline; any future migration execution requires read-only Flyway history verification first and disposable PostgreSQL for tests. |
| Existing frontend appointment flows | `AppointmentDetailPage.tsx`, its tests, `appointmentService.ts`. | JaaS join UI is required; removal of stored info view is not. | **Yes:** virtual session details no longer auto-load/shown; join button/iframe flow added; `roomName` type used. | **No, not as-is** due contract conflicts; retain additive join UI after separation. | Existing appointment detail tests (wallet, cancel, review, provider/role views, in-person address) plus new JaaS join/error/leave tests and disabled-info view tests. |
| Public API compatibility | `SessionMeetingResponse` `room`→`roomName`; tests and frontend type updated; OpenAPI `SessionInfoResponse` schema (`docs/api/openapi.yaml:23392–23440`) does not document `meeting` at all. | Preserving compatibility is required; rename is not approved. | **Yes:** breaking removal/rename of `meeting.room` for clients. | **No, not as-is.** Must preserve `room`; any `roomName` must be additive and approved. | JSON contract tests for `$.meeting.room` (doctor/patient), additive-field compatibility, unauthorized/error contracts, OpenAPI schema review. |

**Note:** A passing test does not prove unrelated behavior is unchanged; this stage ran no tests. All regression tests must be rerun/added only in an explicitly authorized Phase 1 test stage. `RECOMMENDATION ONLY`

---

## 10. JaaS Contract Compliance Assessment

| Approved contract requirement | Working-tree state | Compliance | Evidence |
|---|---|---|---|
| Hamyar Health DB is source of truth; persisted session info retrievable when JaaS unavailable | `session()` throws `IntegrationUnavailableException` when `!jaasProperties.isEnabled()` (`:102–105`), returning no persisted `joinUrl`/session info. Frontend skips virtual session fetch on load (`AppointmentDetailPage.tsx:125–132`) and shows `503` as join error (`:439–442`). | **NON-COMPLIANT** | `SessionService.java:102–105`; `AppointmentDetailPage.tsx:125–132`, `:439–442`; `docs/features/jaas-deployment.md:35,58–59`. |
| Stored session information must not be represented as joinable unless a valid connection route exists | Working tree avoids returning stored link by returning `503`; however it also withholds persisted info entirely. No separate joinability flag/route model exists. `joinUrl` remains in response shape for enabled flow. | **PARTIAL / NEEDS REVIEW** | `SessionService.java:99–107`; `SessionInfoResponse.java` record; no joinability field in current source found. |
| Session lifecycle promotion follows scheduling/domain rules regardless of JaaS availability; joinability separate from lifecycle | `startIfScheduled(appointment)` moved after disabled guard (`:106`), so disabled reads do not promote; saved test error confirms. Joinability is currently implied by token/meeting presence rather than separate lifecycle. | **NON-COMPLIANT** | `SessionService.java:102–106`; `SessionServiceTest.java:241–255`; saved Surefire error at `SessionService.java:103`/test `:250`. |
| `PUT /session/link` must not fail merely because JaaS disabled; persist subject to auth/status/validation | `updateLink()` always throws `BusinessRuleViolationException` (`422 BIZ-010`) after ownership/type/status checks (`:132–148`); disabled write path removed. | **NON-COMPLIANT** | `SessionService.java:132–148`; `main` allowed disabled write at `:141–150`; `SessionServiceTest.java:228–239`; `SessionController.java:96–98`. |
| Preserve `room` API field; no breaking changes | `SessionMeetingResponse` renamed `room`→`roomName` (`:26`); DTO/JSON tests and frontend type updated to breaking field. | **NON-COMPLIANT** | `SessionMeetingResponse.java:26`; `SessionControllerTest.java:69,82`; `JaasAttendanceEndToEndAcceptanceTest.java:308,310`; `appointmentService.ts:168`. |
| Doctor Call Start excluded; feature branch excluded; V43 excluded | Working tree has no call-start source code; untracked `V43` is Doctor Call Start migration; feature branch not merged. | **Compliant only if V43 stays out** | `V43` SHA match to feature; `grep` found no `CallState`/`startCall`/`call_started` references in working `backend/src/main` or `src/test` outside V43. `VERIFIED` source. |
| Preserve migration tests and `SessionServiceTest` promotion test | `SessionServiceTest.readingInsideTheWindowStartsTheSession` exists (`:241–255`) but has saved historical error; disabled test replaced; migration version assertions `41` vs `44` unchanged in working tree. | **NEEDS REVIEW / NOT VERIFIED** | Saved Surefire report (historical); `RefundMigrationUpgradePostgresIntegrationTest.java:77,139`; `AppointmentPaymentExpirySchedulerPostgresIntegrationTest.java:89`; `AppointmentPaymentHoldPostgresIntegrationTest.java:58`. |
| JaaS-enabled flow remains functional | Working tree keeps `withMeeting` token issuance/room service for enabled JaaS; frontend has join flow/tests (not executed). | **PARTIALLY VERIFIED** | `SessionService.java:110–127`; `AppointmentDetailPage.tsx:379–445`; tests exist; no execution. |

---

## 11. API Compatibility Assessment

- **Breaking change present:** `meeting.room` (`main`/feature contract) is renamed to `meeting.roomName` in `SessionMeetingResponse.java:26`. Any existing client reading `meeting.room` breaks. `VERIFIED`
- **Consumers updated in working tree:** backend tests (`SessionControllerTest.java:69,82`; `JaasAttendanceEndToEndAcceptanceTest.java:308,310`; `SessionServiceTest.java:128`), frontend type (`appointmentService.ts:168`), frontend mapping/tests (`AppointmentDetailPage.tsx:407`; `AppointmentDetailPage.test.tsx:200`). `VERIFIED`
- **Preserved `main` state:** `SessionMeetingResponse` has `String room` (`main:26`); controller tests assert `$.meeting.room` (`main` lines 68, 81); frontend type has `room?: string` (`main:172`). Feature branch also keeps `room` (Stage D1). `VERIFIED`
- **Additive option:** Owner allows `roomName` only if genuinely required and only additively. Working tree does not emit both; it replaces `room`. No evidence that additive `roomName` is required. `NOT VERIFIED` / `RECOMMENDATION ONLY`
- **OpenAPI documentation gap:** `docs/api/openapi.yaml:23392–23440` `SessionInfoResponse` lists `sessionType`, `locationAddress`, `joinUrl`, `startAt`, `endAt`, `status`; it has no `meeting` schema/property and no `room`/`roomName`. This predates this change-set (Stage D1); Phase 1 should document the preserved `room` contract and any approved additive field. `VERIFIED`
- **Compatibility recommendation:** Restore `room` in DTO/tests/frontend. Do not add `roomName` unless the owner confirms a concrete need; if added, emit both and update OpenAPI/tests/clients without removing `room`. Do not approve the current rename. `RECOMMENDATION ONLY`

---

## 12. Migration Disposition

| Item | Fact | Label |
|---|---|---|
| `V43__jaas_doctor_call_start.sql` | Untracked; SHA-256 `e25f0291c9f64b2a566cb15faca1ea12947e0fe319249ab6533f9509c151795c`; identical to `feat/jaas-01-doctor-call-start` (`dcc1c2e`, tip `4ad5133`); absent from `main`. Adds `call_started_at`, `call_started_by_user_id`, FK to `users`, pair/status checks. | `VERIFIED` |
| Classification | **OUT OF SCOPE FOR PHASE 1** — Doctor Call Start migration; excluded by owner decision. Do not include, apply, or delete in this stage. | `VERIFIED` / `RECOMMENDATION ONLY` |
| `V44__review_moderation_status.sql` | Tracked on `main` from `78b6528`; modifies `doctor_reviews` only (`moderation_status`, `moderated_at`, constraints/indexes); no dependency on `virtual_sessions` or `V43`. Working tree does not modify it. | `VERIFIED` |
| Other `main` migrations | `V1`…`V42` tracked; working tree adds no other migration. | `VERIFIED` |
| Flyway configuration | No `spring.flyway.out-of-order` or target override found in earlier audits; actual DB history unverified. | `VERIFIED` source; DB state `NOT VERIFIED` / `BLOCKED` |
| Migration tests | `RefundMigrationUpgradePostgresIntegrationTest.java:77,139` expect `"41"`; `AppointmentPaymentExpirySchedulerPostgresIntegrationTest.java:89` expect `"41"`; `AppointmentPaymentHoldPostgresIntegrationTest.java:58` expect `"44"`. Preserve tests; review expected versions against each test's purpose and `main` baseline; do not assume actual DB state. | `VERIFIED` source; execution `BLOCKED` |
| Execution rule | No migration/SQL/Flyway/DB command was run. Any future migration execution must first verify actual Flyway state read-only; PostgreSQL tests must use a separate disposable DB, never the project DB. | `RECOMMENDATION ONLY` |

---

## 13. Test Coverage and Regression-Test Requirements

### 13.1 Observed tests in the change set (not executed)

- `JaasRoomServiceTest.java:59–67` — new JaaS room URL format test. `VERIFIED` source.
- `SessionControllerTest.java:69,82,93–103` — changed `roomName` assertions and new `503` test. `VERIFIED` source.
- `SessionServiceTest.java:214–255` — disabled-JaaS refusal test, updateLink refusal test, preserved promotion test. Saved historical Surefire evidence: 17 tests, 0 failures, 1 error; error `readingInsideTheWindowStartsTheSession` at `SessionService.java:103` / test `:250` (`IntegrationUnavailableException`). `VERIFIED` source/artifact; no rerun.
- `JaasAttendanceEndToEndAcceptanceTest.java:308,310` — changed JSON path to `roomName`. Requires PostgreSQL/disposable DB for execution (`BLOCKED`). `VERIFIED` source.
- `AppointmentDetailPage.test.tsx` — 28 tests listed; JaaS additions at `:817,850,886,911,934,956,981`; changed payment-flow session test at `:264`. `VERIFIED` source.
- `JaasMeeting.test.tsx` — 4 tests (`:72,96,114,128`). `VERIFIED` source.
- `frontend/src/services/jitsiExternalApi.ts` — used by `JaasMeeting.tsx`; no direct test; mocked in component/page tests. `VERIFIED` source; Stage C finding confirmed.

### 13.2 Test gaps and required regression tests for Phase 1

1. **Disabled JaaS persisted-info contract:** add/adjust backend test proving an authorized party inside the window gets persisted session info from the DB when JaaS is disabled; verify no joinability claim/route that is invalid; verify non-party/unauthorized access remains rejected. `RECOMMENDATION ONLY`
2. **Promotion independence:** adapt `SessionServiceTest.readingInsideTheWindowStartsTheSession` to the approved contract and cover both JaaS-enabled and JaaS-disabled reads; assert `SCHEDULED`→`IN_PROGRESS` and `startedAt` regardless of JaaS availability. `RECOMMENDATION ONLY`
3. **Disabled `PUT /session/link`:** tests for authorized doctor persistence when JaaS is disabled; rejection still applies for wrong role/ownership, in-person, invalid status, invalid/too-long/non-HTTPS URL; JaaS-enabled policy remains as approved. `RECOMMENDATION ONLY`
4. **API compatibility:** controller/JSON tests for `$.meeting.room` for doctor and patient; if owner approves additive `roomName`, tests for both fields; preserve `401`/`403`/`404`/`409` contracts. `RECOMMENDATION ONLY`
5. **Frontend state/regression:** tests for persisted virtual session info display when JaaS unavailable; Join/leave/retry/expired-token/missing-auth errors; existing wallet payment, countdown, cancellation, review, in-person address, doctor view, and duplicate-action tests must still pass. `RECOMMENDATION ONLY`
6. **Loader security/behavior:** direct tests for `jitsiExternalApiScriptUrl` and `loadJitsiExternalApi` (DOM absent, existing global, caching, script attributes, load/error cleanup, retry). `RECOMMENDATION ONLY`
7. **JaaS/webhook/attendance regressions:** keep/re-run existing `JaasTokenIssuer`, `JaasRoomService`, `JaasWebhook*`, attendance-report unit/controller tests; PostgreSQL integration tests only in a disposable test DB after authorization. `RECOMMENDATION ONLY`
8. **Migration tests:** preserve existing migration tests; review `41`/`44` version expectations against each test's purpose and `main` baseline only after owner decision; never use the actual project DB. `RECOMMENDATION ONLY`
9. **OpenAPI/documentation verification:** confirm `SessionInfoResponse` schema matches preserved `room` contract and approved additive fields. `RECOMMENDATION ONLY`
10. **No test execution authorization:** Stage C/D2 restrictions remain; any later test run must be explicitly authorized and must satisfy disposable-DB and safety safeguards. `BLOCKED` until authorization.

---

## 14. Dependencies and Ordering Constraints

1. **Contract decision first:** restore `meeting.room` in `SessionMeetingResponse` and update all consumers/tests only after explicit Phase 1 authorization. The frontend `roomName` type and tests depend on this field.
2. **SessionService contract next:** rework disabled-JaaS read/promotion/updateLink behavior together with tests, because `SessionControllerTest`, `SessionServiceTest`, frontend `503` handling, `.env.example`, `application.properties`, `JaasProperties`, `SessionController`, and docs all depend on it.
3. **Frontend split:** integrate approved `JaasMeeting`/join UI through the preserved `room` mapping; restore persisted-info display and keep appointment/payment behavior; then update frontend tests and add missing disabled-info coverage. `jitsiExternalApi.ts` needs direct tests before approval.
4. **Docs after code/contract:** correct `docs/features/jaas-deployment.md` and the 17 modified architecture docs only after the contract is settled; separate multi-provider/future-phase content into the appropriate phase. `Progress.md`/`Testing-Strategy.md` are mixed-scope and need separation.
5. **Exclusions:** `V43` stays out of Phase 1; feature branch `feat/jaas-01-doctor-call-start` stays unmerged/untouched; `V44` and other `main` migrations remain unaffected. No migration is executed until Flyway history is verified read-only and tests use a disposable DB.
6. **Test execution:** only after contract rework and explicit authorization; offline tests first as approved; PostgreSQL only with disposable DB; live JaaS/browser E2E remains blocked by missing tenant/browser/HTTPS requirements. `RECOMMENDATION ONLY`

---

## 15. Unresolved Questions Requiring Owner Decisions

1. **Disabled-JaaS response shape:** when JaaS is disabled and the visit is inside the window, exactly how should persisted session info be returned while ensuring it is not represented as joinable? Options include `joinUrl` null with persisted metadata, an explicit joinability field, or another authorized representation; the owner must confirm the contract and JSON shape. `OWNER DECISION REQUIRED`
2. **Promotion scope when disabled:** confirm that the in-window read still promotes `SCHEDULED` to `IN_PROGRESS` when JaaS is disabled, and whether any response or error path must avoid the mutation; align with existing scheduling/domain rules. `OWNER DECISION REQUIRED`
3. **Disabled `PUT /session/link` details:** confirm persistence rules, validation, returned body (e.g., `meeting: null` vs persisted meeting info), and whether any managed-room policy remains while JaaS is enabled. `OWNER DECISION REQUIRED`
4. **`roomName` necessity:** confirm whether `roomName` is genuinely required at all; if yes, approve additive dual-field contract and OpenAPI change. Otherwise remove `roomName` from Phase 1 changes. `OWNER DECISION REQUIRED`
5. **Provenance/ownership of untracked docs:** confirm whether `PRD.md`, `project_instructions.md`, `Architecture.md`, `Progress.md`, `Testing-Strategy.md`, `17-video-provider-architecture.md`, and the eight audit reports should be tracked, kept as review artifacts, or excluded from Phase 1 delivery. `OWNER DECISION REQUIRED`
6. **Classification of `JaasMeeting.tsx`/test:** confirm approval of the additive component after confirming its internal `roomName` prop is mapped from the preserved `room` API field. `OWNER DECISION REQUIRED`
7. **Test execution and environment authorization:** confirm when offline tests may run, whether PostgreSQL tests get a disposable database/admin, and how migration version-test expectations (`41` vs `44`) will be resolved. `OWNER DECISION REQUIRED`
8. **`jitsiExternalApi.ts` approval:** confirm whether it is accepted after adding direct tests or should be treated as NEEDS REVIEW until then (current classification). `OWNER DECISION REQUIRED`

---

## 16. Recommended Next Action

1. Owner reviews this classification and confirms the open questions in Section 15, especially the disabled-JaaS response/promotion/updateLink contract and `room` preservation.
2. Do not start Phase 1, Stage D3 cleanup, or implementation from this report. Keep the working tree untouched until explicit authorization.
3. On Phase 1 authorization, separate the change set in this order: exclude `V43`/feature-branch call-start work; fix the API/DTO `room` contract; fix `SessionService` disabled behavior and tests; rework frontend to preserve persisted-info display while keeping approved JaaS join UI; then align docs and run authorized tests.
4. Preserve `V44` and all migration tests; verify actual Flyway state read-only before any future migration execution, and use a separate disposable PostgreSQL database for PG tests.
5. Stop after this report and wait for owner review. `RECOMMENDATION ONLY`

---

## Execution and Safety Declaration

This Stage D3 task was read-only except for creating this single report. Verified by tool usage and commands: no source, test, migration, configuration, or existing documentation file was edited, formatted, deleted, moved, or renamed; no tests, builds, type checks, or app startup were run; no PostgreSQL/DB connection, SQL, Flyway, or migration command was run; no Docker container state was changed; no JaaS/external service was called; no `.env` file, credential, token, or secret value was read or printed; no Git staging, unstaging, commit, amend, push, merge, checkout, rebase, cherry-pick, reset, clean, stash change, or Git config change was performed. Only `PHASE-0-STAGE-D3-WORKING-TREE-CHANGESET-CLASSIFICATION.md` was created.

---

## Final Verification (after report creation)

Re-ran `git status --short` after creating this report. Observed state:

- **Modified tracked files:** 31 (`M`), unchanged from baseline; unstaged diff unchanged at `31 files changed, 1321 insertions(+), 139 deletions(-)`.
- **Staged files:** 0.
- **Untracked files:** 20 — the 19 baseline untracked files plus only this new report (`PHASE-0-STAGE-D3-WORKING-TREE-CHANGESET-CLASSIFICATION.md`).
- **New file:** only `PHASE-0-STAGE-D3-WORKING-TREE-CHANGESET-CLASSIFICATION.md` (400 lines, 68,627 bytes at verification time).
- **HEAD / `main`:** unchanged at `11eba3e1a14950e810b93d3604988e3271030eeb`; **4 stashes** unchanged.
- **Discrepancies:** none observed. No pre-existing tracked or untracked file was modified or removed.

**Final disposition:** Stop here and wait for owner review. Phase 1, Stage D3 cleanup, implementation changes, push, and merge are not authorized by this report.
