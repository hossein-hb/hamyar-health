# Phase 0 — Repository Audit Evidence

---

> **Later status note (2026-12-29; added during Commit E):** This is a historical report written on 2026-12-20. Its working-tree state, findings and test results describe that earlier snapshot and were not rewritten. Current verified state:
>
> - Local commits on `main` are Commit A `3f64e8e` (self-hosted Jitsi components, disabled by default), Commit C `27c025f` (weekly weekday fix), Commit B `a692401` (guarded booking-room integration and V46) and Commit D `02c2967` (PostgreSQL test infrastructure). Nothing was pushed.
> - Phase 1 JaaS remains in place. Existing JaaS regression tests passed in the Commit B run. A live JaaS tenant and an end-to-end production call were not verified.
> - Phase 2 Shared Fallback Link remains implemented as a manual fallback, not automatic failover.
> - Phase 3 source-level work and automated tests are committed. `hamyar.jitsi.enabled=${HAMYAR_JITSI_ENABLED:false}` by default, so JaaS is the active runtime path. No frontend provider selection was added. Real two-browser calling, media quality, production deployment and external network access were not verified.
> - Phase 4 (centralized provider selection, automatic failover and controlled reconnection) is not implemented.
> - Migration risk: `V43__jaas_doctor_call_start.sql` is still untracked and out of order relative to committed V44 and V45. The full default Flyway chain is not considered safe while V43 is unresolved. V46 is committed and was tested with the chain excluding V43. The exact V44→V46 upgrade path still has no permanent automated regression test.
> - Verified runs: Commit A focused tests 102 passed; Commit C isolated test 1 passed and complete test class 10 passed; Commit B focused plus regression run 313 passed; Commit D combined run passed 120 tests (72 tests in the seven Commit D classes plus 48 regression tests). The full backend and frontend suites were not run in these commit stages.

**Project:** Hamyar Health — Multi-Provider Video Calling
**Audit date:** 2026-12-20
**Mode:** Read-only information gathering. No source code, migration, configuration, or test file was modified. No test was rerun in this phase. No commit, push, merge, reset, stash, or branch operation was performed. Only this report was created.

**Evidence snapshot:** Unless stated otherwise, all Git and file evidence below describes the working tree **before** this report was created. At that time the working tree had **31 modified tracked files**, **12 untracked files**, and **0 staged changes**. Creating this report adds one untracked file (`PHASE-0-AUDIT-EVIDENCE.md`), making 13 untracked files after the report is written.

**Evidence labels**

| Label | Meaning in this report |
|---|---|
| `VERIFIED` | Observed directly in the current working tree, Git database, saved test reports, or a command run during this phase. |
| `REPORTED` | Recorded in an earlier report or command output, but not rerun or independently re-observed in this phase. |
| `INFERRED` | A conclusion drawn from code or Git history, not reproduced by an executed test or runtime check. |
| `UNKNOWN` | Not established because required data, environment, credentials, or external service was unavailable. |

---

## Part 1 — Previous Audit Report

`PHASE-1-JAAS-AUDIT-REPORT.md` **exists** at the repository root. `VERIFIED`.

- Path: `PHASE-1-JAAS-AUDIT-REPORT.md`
- Git status: untracked (`?? PHASE-1-JAAS-AUDIT-REPORT.md`)
- Size/content: 499 lines, 12 sections, final label summary.
- It was located and read. The report contains the prior Phase 1 audit, PRD compliance matrix, defect/risk tables, exact regression commands, and the earlier test results.
- Nothing was reconstructed from assumptions. Where this Phase 0 report could not verify a prior statement, it is marked `REPORTED`, `INFERRED`, or `UNKNOWN`.

The prior report is the source for the earlier frontend test commands and results in Part 6; those commands were not rerun in Phase 0. Backend test counts were rechecked from the saved Surefire XML reports in `backend/target/surefire-reports`.

---

## Part 2 — Git Evidence

### 2.1 Repository root and identity

| Item | Evidence |
|---|---|
| Repository root | `/run/media/hossein_hb/F1/programing/software_analysis_and_design/hamyar-health` (`git rev-parse --show-toplevel`) |
| Git user name | `hossein_hb` (`git config user.name`) |
| Git user email | `h.habibi.401@proton.me` (`git config user.email`) |
| `origin` | `git@github.com:hossein-hb/hamyar-health.git` (fetch/push) |
| `university` | `ssh://git@git.kntu.ac.ir:44022/system-design-analysis/4051/team9/hamyar-health.git` (fetch/push) |
| Current branch | `main` (`git status -sb` header: `## main...origin/main`) |
| Current HEAD | `11eba3e1a14950e810b93d3604988e3271030eeb` |
| HEAD subject | `feat(financial): implement commission policy management` |
| HEAD author/date | `hossein_hb <h.habibi.401@proton.me>`, `2026-12-19T16:43:08+03:30` |
| Base branch | `main`; `main`, `origin/main`, and `git merge-base main origin/main` all resolve to `11eba3e1a14950e810b93d3604988e3271030eeb` |
| Tracking state | `main` tracks `origin/main`; no ahead/behind marker in `git status -sb` |

`VERIFIED` from Git commands. No fetch, pull, push, or remote change was run.

### 2.2 Local and remote branches

Local branches (`git branch --format='%(refname:short)|%(objectname:short)|%(upstream:short)'`):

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

Remote tracking refs in the local Git database (`git branch -r --format='%(refname:short)|%(objectname:short)'`):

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

`VERIFIED`. These remote refs were read from the local Git database; `git fetch` was not run.

### 2.3 Working tree status

`git status -sb` (branch header and entries, before this report):

```text
## main...origin/main
 M .env.example
 M backend/docs/backend-architecture/01-system-overview.md
 M backend/docs/backend-architecture/02-overall-architecture.md
 M backend/docs/backend-architecture/03-modules-and-packages.md
 M backend/docs/backend-architecture/04-architectural-layers.md
 M backend/docs/backend-architecture/05-api-and-endpoints.md
 M backend/docs/backend-architecture/06-authentication-and-authorization.md
 M backend/docs/backend-architecture/07-database-architecture.md
 M backend/docs/backend-architecture/08-redis-and-caching.md
 M backend/docs/backend-architecture/09-email-and-notifications.md
 M backend/docs/backend-architecture/10-configuration-and-startup.md
 M backend/docs/backend-architecture/11-business-execution-flows.md
 M backend/docs/backend-architecture/12-module-dependencies.md
 M backend/docs/backend-architecture/13-error-handling-and-validation.md
 M backend/docs/backend-architecture/14-testing-architecture.md
 M backend/docs/backend-architecture/15-architectural-evaluation.md
 M backend/docs/backend-architecture/16-developer-learning-roadmap.md
 M backend/docs/backend-architecture/README.md
 M backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java
 M backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java
 M backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java
 M backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java
 M backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java
 M backend/src/main/resources/application.properties
 M backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java
 M backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java
 M backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java
 M backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java
 M frontend/src/features/appointments/AppointmentDetailPage.test.tsx
 M frontend/src/features/appointments/AppointmentDetailPage.tsx
 M frontend/src/services/appointmentService.ts
?? Architecture.md
?? PHASE-1-JAAS-AUDIT-REPORT.md
?? Progress.md
?? Testing-Strategy.md
?? backend/docs/PRD.md
?? backend/docs/backend-architecture/17-video-provider-architecture.md
?? backend/docs/project_instructions.md
?? backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql
?? docs/features/jaas-deployment.md
?? frontend/src/features/appointments/JaasMeeting.test.tsx
?? frontend/src/features/appointments/JaasMeeting.tsx
?? frontend/src/services/jitsiExternalApi.ts
```

**All modified tracked files: 31** (the 31 `M` entries above):

- Configuration: `.env.example`
- Backend architecture docs (18): `backend/docs/backend-architecture/01-system-overview.md`, `02-overall-architecture.md`, `03-modules-and-packages.md`, `04-architectural-layers.md`, `05-api-and-endpoints.md`, `06-authentication-and-authorization.md`, `07-database-architecture.md`, `08-redis-and-caching.md`, `09-email-and-notifications.md`, `10-configuration-and-startup.md`, `11-business-execution-flows.md`, `12-module-dependencies.md`, `13-error-handling-and-validation.md`, `14-testing-architecture.md`, `15-architectural-evaluation.md`, `16-developer-learning-roadmap.md`, `README.md`
- Backend production code (5): `SessionController.java`, `SessionInfoResponse.java`, `SessionMeetingResponse.java`, `SessionService.java`, `JaasProperties.java`
- Backend config (1): `backend/src/main/resources/application.properties`
- Backend tests (4): `SessionControllerTest.java`, `SessionServiceTest.java`, `JaasAttendanceEndToEndAcceptanceTest.java`, `JaasRoomServiceTest.java`
- Frontend (3): `AppointmentDetailPage.test.tsx`, `AppointmentDetailPage.tsx`, `appointmentService.ts`

**All untracked files: 12** (before this report):

```text
Architecture.md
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

**Staged changes:** none. `git diff --cached --stat` and `git diff --cached --name-status` returned empty output. `VERIFIED`.

**Complete unstaged diff statistics** (`git diff --stat`):

```text
 .env.example                                       |  10 +-
 .../backend-architecture/01-system-overview.md     |  43 ++-
 .../02-overall-architecture.md                     |  43 ++-
 .../03-modules-and-packages.md                     |  51 +++-
 .../04-architectural-layers.md                     |  38 +++
 .../backend-architecture/05-api-and-endpoints.md   |  53 +++-
 .../06-authentication-and-authorization.md         |  40 +++
 .../backend-architecture/07-database-architecture.md |  56 ++++
 .../backend-architecture/08-redis-and-caching.md   |  32 ++
 .../backend-architecture/09-email-and-notifications.md |  29 ++
 .../backend-architecture/10-configuration-and-startup.md |  35 +++
 .../backend-architecture/11-business-execution-flows.md |  88 ++++++
 .../backend-architecture/12-module-dependencies.md |  36 +++
 .../backend-architecture/13-error-handling-and-validation.md |  45 +++
 .../backend-architecture/14-testing-architecture.md |  36 +++
 .../backend-architecture/15-architectural-evaluation.md |  53 ++++
 .../backend-architecture/16-developer-learning-roadmap.md |  33 +++
 backend/docs/backend-architecture/README.md        |  43 ++-
 .../hamyar/appointment/api/SessionController.java  |  23 +-
 .../appointment/api/dto/SessionInfoResponse.java   |   7 +-
 .../api/dto/SessionMeetingResponse.java            |   8 +-
 .../hamyar/appointment/service/SessionService.java |  31 +-
 .../hamyar/video/config/JaasProperties.java        |  10 +-
 backend/src/main/resources/application.properties  |   8 +-
 .../hamyar/controller/SessionControllerTest.java   |  17 +-
 .../ArkByte/hamyar/service/SessionServiceTest.java |  28 +-
 .../JaasAttendanceEndToEndAcceptanceTest.java      |   4 +-
 .../ArkByte/hamyar/video/JaasRoomServiceTest.java  |  10 +
 .../appointments/AppointmentDetailPage.test.tsx    | 322 +++++++++++++++++++--
 .../appointments/AppointmentDetailPage.tsx         | 212 +++++++++++---
 frontend/src/services/appointmentService.ts        |  16 +-
 31 files changed, 1321 insertions(+), 139 deletions(-)
```

**Other repository state:**

- Stashes: 4 existing entries; none were touched. `VERIFIED`.
  - `stash@{0}: WIP on chore/no-task-integrate-working-changes: 99d033d test(video): add end-to-end attendance acceptance tests`
  - `stash@{1}: WIP on chore/no-task-integrate-working-changes: 99d033d test(video): add end-to-end attendance acceptance tests`
  - `stash@{2}: WIP on main: e339045 test: expand backend test coverage`
  - `stash@{3}: WIP on main: 90fb306 feat(auth): implement 3-step email OTP flow for registration and password reset`
- Conflict markers: none found by `git grep -nE '^(<<<<<<<|=======|>>>>>>>)' -- backend/src frontend/src`. `VERIFIED`.
- Suspicious tracked file: `tatus -sbgit status -sbgit status -sb` is tracked in the repository; `git log -1 --oneline -- 'tatus*'` shows it was added in `22acc75 feat(reminder): add Groq LLM text parser and Whisper speech-to-text (B2-12, B2-13)`. It is not part of JaaS code. `VERIFIED`.

### 2.4 Relevant commit history

Recent `main` history (`git log --oneline --decorate -12`):

```text
11eba3e (HEAD -> main, origin/main, origin/HEAD) feat(financial): implement commission policy management
78b6528 feat(reviews): improve admin review moderation
3e5454d Merge remote-tracking branch 'origin/main'
436687b fix(assessment): resolve and persist recommended specialties
47793f0 Merge branch 'feat/HM-09-doctor-prescription-upload' into main
40b3005 (feat/HM-09-doctor-prescription-upload) feat(prescriptions): add doctor prescription document uploads
b59e23d fix(frontend): resolve appointment payment and daily schedule issues
fad0d1d test(assistant): add symptom analysis and fallback coverage
ebad1c3 feat(doctor): make registered profile information immutable
b7bf282 feat(assistant): improve deterministic appointment fallback
5568ba3 (university/main, university/HEAD, feat/HM-08-patient-medical-file-upload) feat(documents): allow patients to upload medical files for appointments
dc0852b (feat/HM-07-appointment-details) feat(appointments): add complete appointment details for patients and doctors
```

Video/JaaS-related commits observed with `git log --all --oneline --regexp-ignore-case --grep='jaas\|video\|meeting'` (excluding stash WIP entries):

```text
4ad5133 fix(jaas): harden room settlement and availability slots
dcc1c2e feat(jaas): allow doctors to start virtual appointment calls
1911f22 test: fix JaaS integration test fixture isolation and cleanup
b334ef8 chore(compose): pass JaaS webhook and payment callback env vars to backend
8e86592 Merge chore/no-task-integrate-working-changes into main (JaaS video, attendance); renumber JaaS migrations to V19-V24
99d033d test(video): add end-to-end attendance acceptance tests
387c10e test(video): harden attendance report integration
0c3f847 feat(video): include webhook state in attendance reports
9757369 feat(video): add attendance reports
9873772 feat(video): calculate per-participant attendance
0781390 feat(video): resolve JaaS participant identities
0b89b68 feat(video): calculate participant connection durations
dc8feda feat(video): track JaaS participant connections
48c1ad3 feat(video): bind JaaS events to virtual sessions
f590b7e feat(video): add reliable webhook event processing
7a4c97d feat(video): add secure JaaS webhook intake
87da8b5 fix(appointment): correct cancelled session timestamps
773098b test(video): assert the bare room shape instead of short substrings
73f3b92 test(appointment): check the rotated room with the generator predicate
5e2bb12 fix(appointment): rotate the meeting room on reschedule
78ed96d feat(appointment): return signed JaaS meeting access with session info
778046b feat(doctor): manage JaaS room names for virtual slots
5a204a9 feat(video): sign one-room JaaS tokens with documented claims
5edbd89 fix(config): keep the JaaS token TTL default consistent
1ee1826 feat(video): add JaaS configuration properties and environment wiring
a862a71 feat(infra): add pinned self-hosted Jitsi stack for video consultations (no-task)
```

`VERIFIED` from Git history. The two newest video commits (`4ad5133` and `dcc1c2e`) are only on `feat/jaas-01-doctor-call-start`, not on `main`.

### 2.5 Differences between `main` and `feat/jaas-01-doctor-call-start`

Branch divergence (`git log --oneline main..feat/jaas-01-doctor-call-start` and the reverse):

```text
Commits on feat/jaas-01-doctor-call-start not on main (2):
4ad5133 (feat/jaas-01-doctor-call-start) fix(jaas): harden room settlement and availability slots
dcc1c2e feat(jaas): allow doctors to start virtual appointment calls

Commits on main not on feat/jaas-01-doctor-call-start (5):
11eba3e feat(financial): implement commission policy management
78b6528 feat(reviews): improve admin review moderation
3e5454d Merge remote-tracking branch 'origin/main'
436687b fix(assessment): resolve and persist recommended specialties
b59e23d fix(frontend): resolve appointment payment and daily schedule issues
```

`git diff --stat main..feat/jaas-01-doctor-call-start` reports **71 files changed, 2674 insertions(+), 2227 deletions(-)**. `VERIFIED`.

Important committed differences:

| File/path | Branch change | State |
|---|---|---|
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` | Adds doctor call-start workflow and call state handling (feature branch diff: +175/-... lines across the file), including `startCall` and call-state response behavior. | Committed on feature branch in `dcc1c2e`; not on `main`. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java` | Adds `POST /appointments/{id}/session/start` and `startCall(...)`; feature branch restores legacy disabled-JaaS behavior described in its Javadoc. | Committed on feature branch in `dcc1c2e`; not on `main`. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/domain/CallState.java` | New enum/type for call-start state. | Committed in `dcc1c2e`; absent on `main`. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/domain/VirtualSession.java` | Adds call-start fields/behavior and maps V43 columns according to feature branch diff. | Committed in `dcc1c2e`; `main` entity lacks these fields. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasRoomService.java` | Adds `EntityManager` slot locking (`entityManager.find`, `refresh(..., PESSIMISTIC_WRITE)`), `@Transactional(propagation = MANDATORY)`, `rotateGeneratedRoom(...)`, and `lockSlot(...)`. | Committed on feature branch in `4ad5133`; not on `main`. |
| `backend/src/main/java/ir/ArkByte/hamyar/doctor/service/AvailabilitySlotService.java` and related DTO/controller/repository files | Slot validation and availability changes; adds tests including `AvailabilitySlotControllerTest`. | Committed in `4ad5133`; not on `main`. |
| `backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomSettlementConcurrencyTest.java` | New 440-line concurrency test for room settlement. | Committed in `4ad5133`; absent from `main` working tree. |
| `backend/src/test/java/ir/ArkByte/hamyar/service/SessionCallStartConcurrencyTest.java` | New 376-line concurrency test for call start. | Committed in `dcc1c2e`; absent from `main` working tree. |
| `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql` | Adds `virtual_sessions.call_started_at`, `call_started_by_user_id`, FK, and checks. | Present on feature branch; untracked in working tree; absent from `main` Git tree. SHA-256 identical to feature file (`e25f0291c9f64b2a566cb15faca1ea12947e0fe319249ab6533f9509c151795c`). |
| `backend/src/main/resources/db/migration/V44__review_moderation_status.sql` | Deleted on feature branch. | Tracked on `main`; deleted in feature branch diff. |

Important **uncommitted** changes in the current working tree (`main` HEAD remains `11eba3e`):

| File/path | Change summary | Commit state / history |
|---|---|---|
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` | Disabled JaaS now throws `IntegrationUnavailableException` (`503 SRV-002`) instead of returning the stored raw URL; `startIfScheduled` moved after the enabled check; `updateLink` always throws `422 BIZ-010` for active virtual appointments. | Uncommitted; file history last changed in `87da8b5`/`78ed96d` before this working-tree diff. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java`, `SessionInfoResponse.java`, `SessionMeetingResponse.java`, `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java`, `application.properties`, `.env.example` | Javadoc/comments contract updates for "JaaS is the only provider" and `503 SRV-002`; DTO field rename/comment updates (`room` to `roomName` in response docs/tests). | Uncommitted. |
| `backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java`, `SessionServiceTest.java`, `JaasAttendanceEndToEndAcceptanceTest.java`, `JaasRoomServiceTest.java` | Updated controller/service expectations and added tests for disabled JaaS/update-link/room behavior; **one existing test was not updated and now fails** (Part 3). | Uncommitted. |
| `frontend/src/features/appointments/AppointmentDetailPage.tsx`, `AppointmentDetailPage.test.tsx`, `frontend/src/services/appointmentService.ts` | Frontend JaaS join flow, token validation, error handling, meeting rendering, tests, and `SessionMeetingInfo` type. | Uncommitted. |
| `frontend/src/features/appointments/JaasMeeting.tsx`, `JaasMeeting.test.tsx`, `frontend/src/services/jitsiExternalApi.ts` | New Jitsi IFrame component, test, and script loader. | Untracked; no commit hash. |
| `backend/docs/backend-architecture/01...16`, `README.md` and untracked `17-video-provider-architecture.md` | Architecture documentation updates and new multi-provider architecture document. | 18 modified/untracked docs; uncommitted. |
| `Architecture.md`, `Progress.md`, `Testing-Strategy.md`, `backend/docs/PRD.md`, `backend/docs/project_instructions.md`, `docs/features/jaas-deployment.md` | Root planning/status/testing docs, PRD, project instructions, and JaaS deployment doc. | Untracked; no commit hash. |
| `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql` | Adds call-start columns/FK/checks to `virtual_sessions`. | Untracked; identical to feature branch file; no matching entity/code in working tree. |

---

## Part 3 — SessionService Test Failure

### 3.1 Full test source

Path: `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java` (317 lines in current working tree). `VERIFIED`.

```java
package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.exception.SessionWindowException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.service.JaasRoomService;
import ir.ArkByte.hamyar.video.service.JaasTokenIssuer;
import ir.ArkByte.hamyar.video.service.SignedJaasToken;

/** Who may enter a visit, when, and with which role (API 3.5.9, NFR-04). */
@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    private static final long PATIENT_ID = 42L;
    private static final long DOCTOR_USER_ID = 12L;
    private static final long APPOINTMENT_ID = 501L;
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final Instant NOW = TestFixtures.NOW;

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private VirtualSessionRepository virtualSessionRepository;
    @Mock private JaasTokenIssuer tokenIssuer;
    @Mock private JaasRoomService roomService;

    private SessionService sessionService;
    private JaasProperties jaasProperties;
    private User patient;
    private Doctor doctor;
    private AvailabilitySlot slot;
    private Appointment appointment;

    @BeforeEach
    void setUp() {
        jaasProperties = new JaasProperties();
        jaasProperties.setAppId(APP_ID);
        sessionService = new SessionService(appointmentRepository, slotRepository,
                virtualSessionRepository, new AppointmentMapper(new DoctorMapper()),
                Clock.fixed(NOW, ZoneOffset.UTC), jaasProperties, tokenIssuer, roomService);

        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        doctor = TestFixtures.doctor(12L, TestFixtures.user(DOCTOR_USER_ID, RoleName.DOCTOR),
                TestFixtures.specialty(4, "قلب و عروق"));
        slot = TestFixtures.slot(345L, doctor);
        slot.setStartAt(NOW.plusSeconds(600));
        slot.setEndAt(NOW.plusSeconds(2400));
        appointment = TestFixtures.appointment(APPOINTMENT_ID, patient, doctor, slot, null);

        lenient().when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.empty());
        lenient().when(virtualSessionRepository.save(any(VirtualSession.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    private void enableJaas() {
        jaasProperties.setEnabled(true);
        lenient().when(roomService.roomFor(appointment)).thenReturn(ROOM);
        lenient().when(roomService.joinUrl(ROOM))
                .thenReturn("https://8x8.vc/" + APP_ID + "/" + ROOM);
    }

    private void stubToken(Long userId, boolean moderator) {
        when(tokenIssuer.issue(eq(ROOM), eq(userId), anyString(), eq(NOW),
                eq(appointment.getEndAt()), eq(moderator)))
                .thenReturn(new SignedJaasToken("signed-token", NOW.plusSeconds(1800)));
    }

    @Test
    @DisplayName("the doctor of the visit joins as the moderator")
    void doctorGetsAModeratorToken() {
        enableJaas();
        stubToken(DOCTOR_USER_ID, true);
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(DOCTOR_USER_ID, APPOINTMENT_ID);

        assertNotNull(response.meeting());
        assertEquals(APP_ID, response.meeting().appId());
        assertEquals("8x8.vc", response.meeting().domain());
        assertEquals(ROOM, response.meeting().roomName());
        assertEquals("signed-token", response.meeting().token());
        assertEquals(NOW.plusSeconds(1800), response.meeting().expiresAt());
        assertEquals("https://8x8.vc/" + APP_ID + "/" + ROOM, response.joinUrl());
        verify(tokenIssuer).issue(ROOM, DOCTOR_USER_ID, doctor.getUser().getFullName(), NOW,
                appointment.getEndAt(), true);
    }

    @Test
    @DisplayName("the patient of the visit joins without moderator rights")
    void patientGetsAParticipantToken() {
        enableJaas();
        stubToken(PATIENT_ID, false);
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(PATIENT_ID, APPOINTMENT_ID);

        assertNotNull(response.meeting());
        verify(tokenIssuer).issue(ROOM, PATIENT_ID, patient.getFullName(), NOW,
                appointment.getEndAt(), false);
    }

    @Test
    @DisplayName("a stranger is told the appointment does not exist")
    void strangerGetsNoMeeting() {
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, 77L))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> sessionService.session(77L, APPOINTMENT_ID));
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    @DisplayName("a cancelled appointment releases no token")
    void cancelledAppointmentIsRefused() {
        appointment.setStatus(AppointmentStatus.CANCELLED);
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(ConflictException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    @DisplayName("asking more than 15 minutes early releases no token")
    void tooEarlyIsRefused() {
        appointment.setStartAt(NOW.plusSeconds(3600));
        appointment.setEndAt(NOW.plusSeconds(5400));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(SessionWindowException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));
        verifyNoInteractions(tokenIssuer);
    }

    @Test
    @DisplayName("asking after the visit ended releases no token")
    void tooLateIsRefused() {
        appointment.setStartAt(NOW.minusSeconds(3600));
        appointment.setEndAt(NOW.minusSeconds(60));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(SessionWindowException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));
    }

    @Test
    @DisplayName("an in-person visit carries no JaaS data at all")
    void inPersonVisitHasNoMeeting() {
        appointment.setSessionType(ConsultationType.IN_PERSON);
        slot.setLocationAddress("تهران، ولیعصر");
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        SessionInfoResponse response = sessionService.session(PATIENT_ID, APPOINTMENT_ID);

        assertNull(response.meeting());
        assertNull(response.joinUrl());
        verifyNoInteractions(tokenIssuer, roomService);
    }

    @Test
    @DisplayName("with JaaS disabled the endpoint answers a clear error, never a raw URL")
    void disabledJaasRefusesTheVirtualSession() {
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        IntegrationUnavailableException failure = assertThrows(
                IntegrationUnavailableException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));

        assertTrue(failure.getMessage().contains("JaaS"));
        verifyNoInteractions(tokenIssuer, roomService);
    }

    @Test
    @DisplayName("the doctor cannot replace the managed JaaS room")
    void updateLinkIsAlwaysRefused() {
        when(appointmentRepository.findByIdAndDoctorUserId(APPOINTMENT_ID, DOCTOR_USER_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(BusinessRuleViolationException.class, () -> sessionService.updateLink(
                DOCTOR_USER_ID, APPOINTMENT_ID,
                new ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest(
                        "https://example.com/room")));
        verifyNoInteractions(tokenIssuer, roomService);
    }

    @Test
    @DisplayName("the first read inside the window promotes the session")
    void readingInsideTheWindowStartsTheSession() {
        VirtualSession session = new VirtualSession(appointment);
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        sessionService.session(PATIENT_ID, APPOINTMENT_ID);

        assertEquals(VirtualSessionStatus.IN_PROGRESS, session.getStatus());
        assertEquals(NOW, session.getStartedAt());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("booking settles the room before any join can rotate it")
    void bookingSettlesTheRoom() {
        enableJaas();

        sessionService.openIfVirtual(appointment);

        verify(roomService).roomFor(appointment);
    }

    @Test
    @DisplayName("booking with JaaS disabled leaves the stored link untouched")
    void bookingKeepsTheStoredLinkWhenJaasIsOff() {
        sessionService.openIfVirtual(appointment);

        verifyNoInteractions(roomService);
    }

    @Test
    @DisplayName("a failing token never leaves without the join gate")
    void noTokenBeforeTheWindowEvenWhenJaasIsOn() {
        enableJaas();
        appointment.setStartAt(NOW.plusSeconds(3600));
        appointment.setEndAt(NOW.plusSeconds(5400));
        when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                .thenReturn(Optional.of(appointment));

        assertThrows(SessionWindowException.class,
                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));
        verify(tokenIssuer, never()).issue(any(), any(), any(), any(), any(), eq(true));
    }

    @Test
    @DisplayName("cancelling an online appointment leaves no session timestamp")
    void cancelledSessionKeepsNoTimestamps() {
        VirtualSession session = new VirtualSession(appointment);
        session.setStatus(VirtualSessionStatus.IN_PROGRESS);
        session.setStartedAt(NOW.minusSeconds(300));
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));

        sessionService.end(appointment, VirtualSessionStatus.CANCELLED);

        // ck_vsessions_times: a CANCELLED row must have started_at and ended_at NULL.
        assertEquals(VirtualSessionStatus.CANCELLED, session.getStatus());
        assertNull(session.getStartedAt());
        assertNull(session.getEndedAt());
        verify(virtualSessionRepository).save(session);
    }

    @Test
    @DisplayName("a completed session keeps its start and receives a later end")
    void completedSessionKeepsItsTimestamps() {
        Instant started = NOW.minusSeconds(600);
        VirtualSession session = new VirtualSession(appointment);
        session.setStatus(VirtualSessionStatus.IN_PROGRESS);
        session.setStartedAt(started);
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));

        sessionService.end(appointment, VirtualSessionStatus.COMPLETED);

        assertEquals(VirtualSessionStatus.COMPLETED, session.getStatus());
        assertEquals(started, session.getStartedAt());
        assertEquals(NOW, session.getEndedAt());
        assertTrue(session.getEndedAt().isAfter(session.getStartedAt()));
    }

    @Test
    @DisplayName("a visit completed without a join starts at its scheduled start")
    void completedSessionWithoutJoinUsesTheScheduledStart() {
        appointment.setStartAt(NOW.minusSeconds(60));
        appointment.setEndAt(NOW.plusSeconds(600));
        VirtualSession session = new VirtualSession(appointment);   // SCHEDULED, never opened
        when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
                .thenReturn(Optional.of(session));

        sessionService.end(appointment, VirtualSessionStatus.COMPLETED);

        assertEquals(VirtualSessionStatus.COMPLETED, session.getStatus());
        assertEquals(appointment.getStartAt(), session.getStartedAt());
        assertTrue(session.getEndedAt().isAfter(session.getStartedAt()));
    }

    @Test
    @DisplayName("an in-person appointment closes no online session row")
    void inPersonAppointmentHasNoSessionRow() {
        appointment.setSessionType(ConsultationType.IN_PERSON);

        sessionService.end(appointment, VirtualSessionStatus.CANCELLED);

        verify(virtualSessionRepository, never()).findByAppointmentId(any());
    }
}
```

Note: the source above is copied from the current working tree. The line `when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))` in `noTokenBeforeTheWindowEvenWhenJaasIsOn` is present as read from the file; line 250 is the call in `readingInsideTheWindowStartsTheSession` where the saved failure occurred.

### 3.2 Relevant `SessionService` implementation

Path: `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java`. Relevant working-tree methods (`VERIFIED`):

```java
@Transactional
public SessionInfoResponse session(Long userId, Long appointmentId) {
    Appointment appointment = appointmentRepository.findByIdForParty(appointmentId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
    if (appointment.getStatus() != AppointmentStatus.PENDING
            && appointment.getStatus() != AppointmentStatus.CONFIRMED) {
        throw ConflictException.invalidState("این نوبت لغو یا تکمیل شده است");
    }
    if (appointment.getSessionType() == ConsultationType.IN_PERSON) {
        return appointmentMapper.toSessionInfo(appointment, false, null, null);
    }

    Instant now = clock.instant();
    Instant availableFrom = appointment.getStartAt().minus(JOIN_WINDOW);
    if (now.isBefore(availableFrom)) {
        throw new SessionWindowException("لینک جلسه از ۱۵ دقیقه پیش از شروع در دسترس است",
                availableFrom);
    }
    if (now.isAfter(appointment.getEndAt())) {
        throw new SessionWindowException("زمان این جلسه به پایان رسیده است",
                appointment.getStartAt());
    }
    if (!jaasProperties.isEnabled()) {
        throw new IntegrationUnavailableException(
                "سرویس جلسه ویدیویی (JaaS) پیکربندی نشده است");
    }
    startIfScheduled(appointment);
    return withMeeting(appointment, userId, now);
}

private void startIfScheduled(Appointment appointment) {
    virtualSessionRepository.findByAppointmentId(appointment.getId()).ifPresent(session -> {
        if (session.getStatus() == VirtualSessionStatus.SCHEDULED) {
            session.setStatus(VirtualSessionStatus.IN_PROGRESS);
            session.setStartedAt(clock.instant());
            virtualSessionRepository.save(session);
        }
    });
}
```

`openIfVirtual(Appointment)` in the same file creates a `VirtualSession` if absent and calls `roomService.roomFor(appointment)` only when `jaasProperties.isEnabled()`. `AppointmentService` calls `sessionService.openIfVirtual(...)` during booking finalization/reschedule and `sessionService.end(...)` on completion/cancellation. `VERIFIED` by source and code search.

### 3.3 Exact failing assertion or exception

There is **no failing assertion**; the test errors before reaching its assertions. The saved Surefire report says:

```text
Test set: ir.ArkByte.hamyar.service.SessionServiceTest
Tests run: 17, Failures: 0, Errors: 1, Skipped: 0
readingInsideTheWindowStartsTheSession -- Time elapsed: 0.015 s <<< ERROR!
ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException:
سرویس جلسه ویدیویی (JaaS) پیکربندی نشده است
    at ir.ArkByte.hamyar.appointment.service.SessionService.session(SessionService.java:103)
    at ir.ArkByte.hamyar.service.SessionServiceTest.readingInsideTheWindowStartsTheSession(SessionServiceTest.java:250)
```

Source locations in the current working tree:

- Test call: `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java:250` — `sessionService.session(PATIENT_ID, APPOINTMENT_ID);`
- Throw: `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java:103` — `throw new IntegrationUnavailableException(...)`

`VERIFIED` from `backend/target/surefire-reports/ir.ArkByte.hamyar.service.SessionServiceTest.txt` and the XML report.

### 3.4 Full stack trace

The complete stack trace recorded by Surefire for this error is:

```text
ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException: سرویس جلسه ویدیویی (JaaS) پیکربندی نشده است
	at ir.ArkByte.hamyar.appointment.service.SessionService.session(SessionService.java:103)
	at ir.ArkByte.hamyar.service.SessionServiceTest.readingInsideTheWindowStartsTheSession(SessionServiceTest.java:250)
```

No additional stack frames were recorded in the saved report. `VERIFIED`.

### 3.5 Relevant uncommitted diff

Relevant `SessionService.java` diff:

```diff
@@ -96,12 +99,11 @@ public class SessionService {
             throw new SessionWindowException("زمان این جلسه به پایان رسیده است",
                     appointment.getStartAt());
         }
-        startIfScheduled(appointment);
-
         if (!jaasProperties.isEnabled()) {
-            return appointmentMapper.toSessionInfo(appointment, true,
-                    appointment.getSlot().getMeetingUrl(), null);
+            throw new IntegrationUnavailableException(
+                    "سرویس جلسه ویدیویی (JaaS) پیکربندی نشده است");
         }
+        startIfScheduled(appointment);
         return withMeeting(appointment, userId, now);
     }
```

Relevant `SessionServiceTest.java` diff (the test `readingInsideTheWindowStartsTheSession` itself was not changed, but its surrounding imports/tests and line numbers changed):

```diff
@@ -123,7 +125,7 @@ class SessionServiceTest {
         assertNotNull(response.meeting());
         assertEquals(APP_ID, response.meeting().appId());
         assertEquals("8x8.vc", response.meeting().domain());
-        assertEquals(ROOM, response.meeting().room());
+        assertEquals(ROOM, response.meeting().roomName());
         assertEquals("signed-token", response.meeting().token());
@@ -210,15 +212,29 @@ class SessionServiceTest {
-    @DisplayName("with JaaS disabled the response keeps the previous shape")
-    void disabledJaasKeepsThePreviousResponse() {
+    @DisplayName("with JaaS disabled the endpoint answers a clear error, never a raw URL")
+    void disabledJaasRefusesTheVirtualSession() {
         when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
                 .thenReturn(Optional.of(appointment));

-        SessionInfoResponse response = sessionService.session(PATIENT_ID, APPOINTMENT_ID);
+        IntegrationUnavailableException failure = assertThrows(
+                IntegrationUnavailableException.class,
+                () -> sessionService.session(PATIENT_ID, APPOINTMENT_ID));

-        assertNull(response.meeting());
-        assertEquals(slot.getMeetingUrl(), response.joinUrl());
+        assertTrue(failure.getMessage().contains("JaaS"));
+        verifyNoInteractions(tokenIssuer, roomService);
     }
```

The unchanged test body in the current file (`SessionServiceTest.java:241-255`) is:

```java
@Test
@DisplayName("the first read inside the window promotes the session")
void readingInsideTheWindowStartsTheSession() {
    VirtualSession session = new VirtualSession(appointment);
    when(virtualSessionRepository.findByAppointmentId(APPOINTMENT_ID))
            .thenReturn(Optional.of(session));
    when(appointmentRepository.findByIdForParty(APPOINTMENT_ID, PATIENT_ID))
            .thenReturn(Optional.of(appointment));

    sessionService.session(PATIENT_ID, APPOINTMENT_ID);

    assertEquals(VirtualSessionStatus.IN_PROGRESS, session.getStatus());
    assertEquals(NOW, session.getStartedAt());
    verify(virtualSessionRepository).save(session);
}
```

`git blame` confirms the throwing lines in `SessionService.java` are `Not Committed Yet`; the test method is from commit `78ed96d`. `VERIFIED`.

### 3.6 Expected behavior

The test name and assertions expect:

1. A party calls `GET /appointments/501/session` inside the 15-minute window.
2. `SessionService.session` promotes the existing `SCHEDULED` `VirtualSession` to `IN_PROGRESS`.
3. `session.startedAt` is set to the fixed clock instant (`NOW`).
4. `virtualSessionRepository.save(session)` is called.

The test's `setUp()` creates `new JaasProperties()` with `appId` set but does **not** set `enabled=true`; `readingInsideTheWindowStartsTheSession` does not call `enableJaas()`. `VERIFIED`.

### 3.7 Actual behavior

`SessionService.session` checks `!jaasProperties.isEnabled()` after the time-window checks and before `startIfScheduled`. Because `enabled` is false in the test, it throws `IntegrationUnavailableException` at line 103. The session remains `SCHEDULED`, `startedAt` stays null, and no save occurs. `VERIFIED` from the recorded failure and current code.

### 3.8 Most likely root cause

The uncommitted production change made "JaaS disabled" a terminal `503` error and moved `startIfScheduled(appointment)` after that check. The existing `readingInsideTheWindowStartsTheSession` test still represents the old contract (a disabled-JaaS call succeeds and promotes the session) and was not updated to call `enableJaas()` or to mock the JaaS room/token path. This is a working-tree test/production contract mismatch. `VERIFIED`.

### 3.9 Whether the failure existed before the current uncommitted changes

**No, by Git/source inspection (`INFERRED`; HEAD test was not rerun).**

At `HEAD` (`11eba3e`), the file from commit `78ed96d` had this order in `session()`:

```java
startIfScheduled(appointment);

if (!jaasProperties.isEnabled()) {
    return appointmentMapper.toSessionInfo(appointment, true,
            appointment.getSlot().getMeetingUrl(), null);
}
return withMeeting(appointment, userId, now);
```

The HEAD version of `readingInsideTheWindowStartsTheSession` (lines 227-239) also did not enable JaaS, but the HEAD production code called `startIfScheduled` before the disabled check and returned without throwing. Therefore the test would pass at HEAD on source inspection. The throwing lines are uncommitted, so the current failure was introduced by the uncommitted production/test mismatch. `VERIFIED` from `git show HEAD:...` blobs; actual test execution at HEAD is `UNKNOWN` because the working tree was not checked out/reset.

---

## Part 4 — Migration and Database Evidence

### 4.1 Exact migration paths, tracking, and branches

Migration directory: `backend/src/main/resources/db/migration/`.

Working tree has 44 migrations, `V1` through `V44`, numerically contiguous. `main` tracks 43 migrations (`V1`–`V42`, `V44`; `V43` absent). `feat/jaas-01-doctor-call-start` tracks 43 migrations (`V1`–`V43`; `V44` absent). `VERIFIED` from `ls` and `git ls-tree`.

| Migration path | Video-related role | Working tree | Tracked on `main` | On `feat/jaas-01-doctor-call-start` | Note |
|---|---|---|---|---|---|
| `backend/src/main/resources/db/migration/V1__baseline_schema.sql` | Defines `availability_slots.meeting_url` and `virtual_sessions` (plus constraints/trigger). | Present, tracked (not modified) | Yes | Yes | Baseline schema. |
| `backend/src/main/resources/db/migration/V2__schema_v3.sql` | Alters meeting URL constraints on `availability_slots`. | Present, tracked | Yes | Yes | Not modified. |
| `backend/src/main/resources/db/migration/V19__jaas_webhooks.sql` | Creates webhook inbox `jaas_webhook_events`. | Present, tracked | Yes | Yes | `V19`. |
| `backend/src/main/resources/db/migration/V20__jaas_webhook_processing.sql` | Adds processing/claim columns, alters status/processed checks, changes indexes. | Present, tracked | Yes | Yes | `V20`. |
| `backend/src/main/resources/db/migration/V21__jaas_event_session_binding.sql` | Adds `virtual_session_id` FK/binding check/index. | Present, tracked | Yes | Yes | `V21`. |
| `backend/src/main/resources/db/migration/V22__jaas_participant_connections.sql` | Creates participant connection table and constraints/index. | Present, tracked | Yes | Yes | `V22`. |
| `backend/src/main/resources/db/migration/V23__jaas_participant_identity.sql` | Adds verified participant identity columns/FK/check. | Present, tracked | Yes | Yes | `V23`. |
| `backend/src/main/resources/db/migration/V24__attendance_report_indexes.sql` | Adds report indexes on `availability_slots.meeting_url` and unbound webhook room columns. | Present, tracked | Yes | Yes | `V24`. |
| `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql` | Adds `virtual_sessions.call_started_at` and `call_started_by_user_id`, FK, checks. | **Untracked** (`??`) | **No** | **Yes** | Identical SHA-256 to feature branch file. Current `VirtualSession.java` does not map the columns. |
| `backend/src/main/resources/db/migration/V44__review_moderation_status.sql` | Review moderation status migration (not JaaS/video schema). | Present, tracked (not modified) | **Yes** | **No (deleted on feature branch)** | Important for branch/migration conflict assessment. |

`VERIFIED` from `git ls-tree`, `git status`, and file inspection. No migration was modified.

### 4.2 SQL contents

#### V43 — exact SQL (`backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql`)

```sql
-- V43: explicit doctor call start for virtual visits (JaaS-01).
--
-- `started_at` is the existing session lifecycle timestamp: the first session read inside the
-- join window promotes a SCHEDULED row to IN_PROGRESS. It is not proof that the doctor started
-- the call. `call_started_at` records that explicit doctor action, and `call_started_by_user_id`
-- records the assigned doctor who performed it.
--
-- Both columns are NULL together until the doctor starts the call. A call can start only while
-- the session is IN_PROGRESS, COMPLETED or CANCELLED; a SCHEDULED row cannot carry a call start.
-- Existing rows stay valid with both columns NULL.

ALTER TABLE virtual_sessions
    ADD COLUMN call_started_at TIMESTAMPTZ,
    ADD COLUMN call_started_by_user_id BIGINT;

ALTER TABLE virtual_sessions
    ADD CONSTRAINT fk_vsessions_call_started_by
    FOREIGN KEY (call_started_by_user_id) REFERENCES users (id) ON DELETE RESTRICT;

ALTER TABLE virtual_sessions
    ADD CONSTRAINT ck_vsessions_call_start_pair CHECK (
        (call_started_at IS NULL AND call_started_by_user_id IS NULL)
        OR (call_started_at IS NOT NULL AND call_started_by_user_id IS NOT NULL)
    );

ALTER TABLE virtual_sessions
    ADD CONSTRAINT ck_vsessions_call_start_status CHECK (
        call_started_at IS NULL OR status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED')
    );
```

#### V44 — exact SQL (`backend/src/main/resources/db/migration/V44__review_moderation_status.sql`)

```sql
-- Review moderation needs an explicit PENDING / APPROVED / REJECTED status and a moderation
-- timestamp. The old boolean is_approved becomes the APPROVED branch of moderation_status.

ALTER TABLE doctor_reviews
    ADD COLUMN moderation_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN moderated_at TIMESTAMPTZ;

UPDATE doctor_reviews
   SET moderation_status = 'APPROVED',
       moderated_at = updated_at
 WHERE is_approved = TRUE;

ALTER TABLE doctor_reviews DROP CONSTRAINT ck_reviews_approval;
DROP INDEX ix_reviews_doctor_approved;
DROP INDEX ix_reviews_pending;
ALTER TABLE doctor_reviews DROP COLUMN is_approved;

ALTER TABLE doctor_reviews ADD CONSTRAINT ck_reviews_moderation_status
    CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED'));
ALTER TABLE doctor_reviews ADD CONSTRAINT ck_reviews_moderation CHECK (
    (moderation_status = 'PENDING') = (approved_by IS NULL)
    AND (moderation_status = 'PENDING') = (moderated_at IS NULL)
);

CREATE INDEX ix_reviews_doctor_approved
    ON doctor_reviews (doctor_id, created_at) WHERE moderation_status = 'APPROVED';
CREATE INDEX ix_reviews_pending
    ON doctor_reviews (created_at) WHERE moderation_status = 'PENDING';
CREATE INDEX ix_reviews_moderation_status
    ON doctor_reviews (moderation_status);
```

#### V19–V24 — SQL contents by object

These six migrations are committed on `main` and on the feature branch. Their exact SQL objects are:

| File | SQL contents |
|---|---|
| `V19__jaas_webhooks.sql` | Creates `jaas_webhook_events` with columns `id` (identity PK), `idempotency_key VARCHAR(100) NOT NULL`, `customer_id`, `event_type`, `session_id`, `event_ts BIGINT NOT NULL`, `fqn`, `app_id`, `room_name`, `raw_body JSONB NOT NULL`, `status VARCHAR(15) DEFAULT 'PENDING'`, `attempts INTEGER DEFAULT 0`, `received_at`, `processed_at`, `error_code`. Constraints: `uq_jaas_events_idempotency UNIQUE (idempotency_key)`, `ck_jaas_events_status`, `ck_jaas_events_attempts`, `ck_jaas_events_processed`, `ck_jaas_events_key`, `ck_jaas_events_type`. Indexes: `ix_jaas_events_pending` (later dropped by V20), `ix_jaas_events_session`, `ix_jaas_events_type_ts`. |
| `V20__jaas_webhook_processing.sql` | Replaces `ck_jaas_events_status` to include `PROCESSING`; replaces `ck_jaas_events_processed` so `PENDING`/`PROCESSING` require `processed_at IS NULL`; adds `claim_token VARCHAR(64)`, `claimed_at TIMESTAMPTZ`, `next_attempt_at TIMESTAMPTZ`; adds `ck_jaas_events_claim` (`PROCESSING` iff `claim_token IS NOT NULL`); drops `ix_jaas_events_pending`; creates `ix_jaas_events_due (event_ts, id) WHERE status = 'PENDING'` and `ix_jaas_events_claim (claimed_at) WHERE status = 'PROCESSING'`. |
| `V21__jaas_event_session_binding.sql` | Adds `jaas_webhook_events.virtual_session_id BIGINT`; adds FK `fk_jaas_events_virtual_session` to `virtual_sessions(id) ON DELETE SET NULL`; adds `ck_jaas_events_binding` requiring `virtual_session_id IS NULL OR status IN ('PROCESSED', 'IGNORED')`; creates `ix_jaas_events_virtual_session (virtual_session_id, event_ts) WHERE virtual_session_id IS NOT NULL`. |
| `V22__jaas_participant_connections.sql` | Creates `jaas_participant_connections` with columns `id`, `virtual_session_id BIGINT NOT NULL`, `jaas_session_id`, `participant_id`, `participant_jid`, `joined_at`, `left_at`, `disconnect_reason`, `created_at`, `updated_at`. Constraints: `uq_jaas_connections_identity UNIQUE (virtual_session_id, jaas_session_id, participant_id, participant_jid)`, FK `fk_jaas_connections_session` to `virtual_sessions(id) ON DELETE CASCADE`, `ck_jaas_connections_edge`, `ck_jaas_connections_keys`; index `ix_jaas_connections_session (virtual_session_id, joined_at)`. |
| `V23__jaas_participant_identity.sql` | Adds `participant_user_id BIGINT`, `participant_role VARCHAR(10)`; adds FK `fk_jaas_connections_user` to `users(id) ON DELETE RESTRICT`; adds `ck_jaas_connections_identity_pair` (both null or user plus `DOCTOR`/`PATIENT`). |
| `V24__attendance_report_indexes.sql` | Creates `ix_slots_meeting_url ON availability_slots (meeting_url) WHERE meeting_url IS NOT NULL` (explicitly non-unique) and `ix_jaas_events_unbound_room ON jaas_webhook_events (app_id, room_name, fqn) WHERE virtual_session_id IS NULL`. No columns/constraints changed. |

`VERIFIED` from direct file reads.

### 4.3 Relationship with `VirtualSession` and appointment tables

- `availability_slots.meeting_url VARCHAR(500)` stores the full room URL for virtual slots (`V1`). `V2` adds/keeps URL constraints. `V24` adds non-unique partial index `ix_slots_meeting_url`.
- `appointments` references the slot (`slot_id`, with the booking slot identity) and `virtual_sessions.appointment_id` is `NOT NULL`, unique (`uq_vsessions_appointment`), and FK to `appointments(id) ON DELETE RESTRICT`. Trigger `tr_vsessions_require_virtual` rejects a virtual session for a non-`VIRTUAL` appointment. `VERIFIED` from `V1`.
- `virtual_sessions` on `main` has: `id`, `appointment_id`, `started_at`, `ended_at`, `recording_url` (must stay NULL), `status` (`SCHEDULED`/`IN_PROGRESS`/`COMPLETED`/`CANCELLED`), `created_at`, `updated_at`; constraints `ck_vsessions_status` and `ck_vsessions_times`; index `ix_vsessions_open`. `VirtualSession.java` maps exactly these fields (no room/provider/call-start columns). `VERIFIED`.
- Room-to-session association is indirect: appointment → slot (`meeting_url`) → `VirtualSession` → webhook bound by exact `meeting_url` query (`VirtualSessionRepository.findBindableIdsByMeetingUrl`). `VERIFIED`.
- `V43` adds call-start columns to `virtual_sessions` and FK to `users`, but the current `VirtualSession.java` does not map `callStartedAt`/`callStartedByUserId`; no current `SessionService` or `SessionController` code uses them. `VERIFIED`.
- `V44` only modifies `doctor_reviews`; it has no JaaS/video relationship. Its importance here is branch/migration divergence. `VERIFIED`.

### 4.4 Numbering and ordering consistency

- Working tree: versions `1` through `44`, no missing or duplicate version number, sorted numerically contiguous. `VERIFIED`.
- `main`: versions `1` through `42` plus `44`; `43` is missing because `V43` is untracked. `VERIFIED`.
- Feature branch: versions `1` through `43`; `44` is deleted relative to `main`. `VERIFIED`.
- **Inconsistency:** the working tree contains an untracked `V43` that is older than the already-tracked `V44`. On a database that already applied `V44` from `main`, applying `V43` later is an out-of-order migration. Default Flyway behavior rejects/ignores out-of-order migrations unless configured; no Flyway out-of-order setting was observed in the inspected `application.properties`. Actual Flyway behavior and DB history are not verified. `INFERRED`.
- The feature branch is not a clean descendant of current `main`; merging it as-is would delete `V44` and add `V43`, alongside 5 missing `main` commits. `VERIFIED` from branch logs and diff.
- V43 is byte-identical to the feature branch file (`sha256 e25f0291c9f64b2a566cb15faca1ea12947e0fe319249ab6533f9509c151795c`), so it is clearly leftover feature-branch work, not a newly authored Phase 0 migration. `VERIFIED`.

### 4.5 Whether existing database schema matches migration history

`UNKNOWN` / not verified in this phase.

- No database connection or SQL query was made.
- `HAMYAR_PG_TEST_URL` is unset (`HAMYAR_PG_TEST_URL=<unset>`), so the PostgreSQL-gated tests were skipped in the previous run.
- `docker ps` shows PostgreSQL 16 containers (`hamyar-hibernate-db-1`, `hamyar-presentation-db-1`), but the hibernate DB shows only container port `5432/tcp` with no host port mapping in `docker ps`.
- Main config uses `spring.jpa.hibernate.ddl-auto=validate` (`backend/src/main/resources/application.properties`). Test config uses H2 `create-drop` and `spring.flyway.enabled=false` (`backend/src/test/resources/application.properties`). Therefore the default H2 tests do not replay Flyway migrations, and no `flyway_schema_history` or live PostgreSQL schema was inspected.
- Whether a live database has applied `V1`–`V44`, or has a schema compatible with the current entities and `V43`, remains `UNKNOWN`.

---

## Part 5 — Webhook and VirtualSession Evidence

### 5.1 Component and method map

| File / component | Exact methods | Actual behavior (`VERIFIED` unless noted) |
|---|---|---|
| `backend/src/main/java/ir/ArkByte/hamyar/video/api/JaasWebhookController.java` | `receive(HttpServletRequest)`, `readBounded(InputStream)`, `parse(byte[])`, `toEvent(Map<String,Object>, byte[])`, `roomName(String)`, `requiredText(...)`, `optionalText(...)` | Public `POST /webhooks/jaas`. First rejects with `503` if `properties.isWebhookConfigured()` or `signatureVerifier.isConfigured()` is false. Reads at most `100 * 1024` bytes (`413` if longer). Calls `signatureVerifier.verify(...)` **before** parsing JSON. Requires `idempotencyKey`, `eventType`, numeric `timestamp`; builds a `JaasWebhookEvent` with `raw_body` and envelope fields; `roomName` splits `fqn` at the first `/`. Calls `intakeService.store(event)` and returns `200` for new or duplicate; `400`/`401`/`415`/`503` for malformed/signature/content type/missing secret per exceptions. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasSignatureVerifier.java` | `isConfigured()`, `verify(String, byte[])`, `parse(String)`, `requireFreshTimestamp(String)`, `hmac(String, String)`, `decode(String)`, `reject(String)` | Reads `X-Jaas-Signature`. Expects `t=<unix seconds>` and one or more `v1=<base64>` values; ignores other schemes (no downgrade). Validates timestamp inside ±`webhookTimestampToleranceSeconds` (default 300) of `clock.instant()` in both directions. Computes `HMAC-SHA256(secret, t + "." + raw UTF-8 body)`; compares with `MessageDigest.isEqual`. Missing/blank secret → `503`; missing/malformed/expired/future/invalid base64/mismatch → `401`. A malformed base64 value throws during the loop and rejects the delivery; `INFERRED` from code. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasWebhookIntakeService.java` + `JaasWebhookEventWriter.java` | `store(JaasWebhookEvent)`, `insert(JaasWebhookEvent)` | `store` checks `repository.existsByIdempotencyKey(...)`; if absent calls `writer.insert(event)`; catches `DataIntegrityViolationException` with SQLState `23505` and returns `false` as duplicate. `JaasWebhookEventWriter.insert` is `@Transactional(REQUIRES_NEW)` and calls `saveAndFlush`. DB unique constraint `uq_jaas_events_idempotency` enforces uniqueness; duplicates return `200` at controller. Row starts `PENDING`, `attempts=0`. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasWebhookClaimService.java` | `claim(Long)`, `recoverAbandoned()`, `recordFailure(Long, String)`, `nextAttemptAt(int, Instant)` | `claim` (`REQUIRES_NEW`) generates UUID claim token and calls `repository.claim(...)`, a conditional `UPDATE` where `status=PENDING` and `nextAttemptAt` is null or due; sets `PROCESSING`, token, `claimedAt`, increments `attempts`; returns token only if row count is 1. `recoverAbandoned` marks stale (`claimedAt < now - lease`) rows `FAILED` if attempts ≥ max, otherwise releases them to `PENDING`. `recordFailure` uses claim token: if attempts ≥ max, `markFailed`; else `reschedule` with exponential backoff. Defaults: max attempts 5, lease 300s, retry base 30s; backoff capped at 3600s. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasWebhookProcessingScheduler.java` | `processPendingEvents()`, `recoverAbandoned()`, `recordFailure(Long, String)` | `@Scheduled(fixedDelayString = "${hamyar.jaas.webhook-processing-interval-ms:30000}", initialDelayString = "${hamyar.jaas.webhook-processing-initial-delay-ms:60000}")`. Each poll: recover abandoned claims; `findDueIds(PENDING, now, PageRequest.of(0, batchSize))`; claim and process each due id in order; catch `RuntimeException` per event and call `recordFailure`, then continue. Default batch size 50. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasWebhookEventProcessor.java` | `process(Long, String)`, `resolve(String)`, `finish(JaasWebhookEvent, JaasWebhookEventStatus, String)` | `@Transactional(REQUIRES_NEW)`. Locks event row with `repository.findByIdForUpdate(id)`; refuses if missing, not `PROCESSING`, or claim token mismatch. Resolves a handled type via `JaasWebhookHandler.supports`. No handler → `IGNORED` with `errorCode=UNSUPPORTED`. Handler must return `PROCESSED` or `IGNORED`; `finish` sets status, `processedAt=now`, clears claim token/claimedAt/nextAttemptAt, sets error code, all in the same transaction as handler writes. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasWebhookHandler.java` | `supports(String)`, `handle(JaasWebhookEvent)` | Interface for event handlers. Only two implementations exist (`code_search 'implements JaasWebhookHandler'`): `JaasRoomBindingHandler` and `JaasParticipantConnectionHandler`. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasRoomBindingHandler.java` | `supports(String)`, `handle(JaasWebhookEvent)` | Supports only `ROOM_CREATED` and `ROOM_DESTROYED`. Calls `bindingResolver.resolveSessionId(event)`; if found, sets `event.virtualSessionId` and returns `PROCESSED`; otherwise `IGNORED`. Writes no session state or connection. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasRoomBindingResolver.java` | `isExactRoomOf(String, Long)`, `resolveSessionId(JaasWebhookEvent)` | Requires configured nonblank App ID, event `appId` equal to configured App ID, `fqn` equal to `appId + "/" + roomName`, nonblank room. Builds full `meetingUrlGenerator.url(room)` and queries `VirtualSessionRepository.findBindableIdsByMeetingUrl(meetingUrl, VIRTUAL, {PENDING, CONFIRMED, COMPLETED}, CANCELLED)`. Binds only when exactly one candidate exists. No prefix/substring matching. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasParticipantConnectionHandler.java` | `supports(String)`, `handle(JaasWebhookEvent)`, `edgeOf(JaasWebhookEvent)`, `parse(String)`, `text(Object, int)` | Supports `PARTICIPANT_JOINED` and `PARTICIPANT_LEFT`. Resolves session through `bindingResolver`; if resolved, sets `event.virtualSessionId` **before** edge validation. Parses `sessionId`, `eventTs`, `rawBody.data.participantId`, `data.participantJid`, optional `data.id` (JaaS user id), `data.disconnectReason`. Missing session/event/participant identifiers → `IGNORED` (binding still set if room matched). Calls `connectionService.record(virtualSessionId, edge)`; returns `PROCESSED` if true, `IGNORED` if false. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasParticipantConnectionService.java` | `record(Long, JaasParticipantEdge)`, `applyIdentity(...)`, `applyJoin(...)`, `applyLeave(...)` | `@Transactional(MANDATORY)`. Locks `VirtualSession` via `sessionRepository.findByIdForUpdate(virtualSessionId)`. Reads/creates connection by `(virtualSessionId, jaasSessionId, participantId, participantJid)` via `connectionRepository.findByIdentityForUpdate(...)`. `applyJoin`: rejects JOIN later than recorded LEAVE; keeps earliest `joinedAt`. `applyLeave`: rejects LEAVE earlier than recorded JOIN; keeps earliest `leftAt` and that edge's `disconnectReason`. `applyIdentity`: fills `participantUserId`/`participantRole` once if `JaasParticipantIdentityResolver` matches appointment doctor/patient; never overwrites. Saves connection. **Does not read or write `session.status`, `session.startedAt`, or `session.endedAt`.** |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/domain/VirtualSession.java` | `VirtualSession(Appointment)`, `cancel()`, `complete(Instant, Instant)`, getters/setters | Maps `virtual_sessions`: `id`, `appointment`, `startedAt`, `endedAt`, `recordingUrl`, `status` (default `SCHEDULED`), `createdAt`, `updatedAt`. `cancel()` sets `CANCELLED` and nulls both timestamps. `complete(...)` sets `startedAt` (existing or scheduled start or endedAt), sets `endedAt` after start (minimum +1 ms if equal), sets `COMPLETED`. No V43 fields. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/repository/JaasWebhookEventRepository.java` | `findByIdForUpdate`, `findDueIds`, `claim`, `releaseAbandoned`, `failAbandoned`, `reschedule`, `markFailed`, `countBoundByStatus`, `countUnboundByStatusForRoom` | `findDueIds` orders `eventTs asc, id asc`. Claim/retry/failure updates are conditional on expected status/claim token. `findByIdForUpdate` uses `PESSIMISTIC_WRITE`. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasAttendanceService.java` | `summarise(Long)`, `attendanceOf(...)` | Reads connections for virtual session and session with participants. Groups only by verified `participantUserId` + `participantRole` matching appointment doctor/patient; unresolved or contradictory rows counted separately. Computes first join, last leave, union length via `JaasConnectionIntervals`, counts completed/open/unknownJoin/invalid. No current-time extension. Does not read or write session state. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/AttendanceReportService.java` | `report(Long, Long)`, `status(...)`, `participant(...)`, `percentage(...)`, `scheduledDuration(...)`, `meetingUrlOf(...)` | Authorizes via `appointmentRepository.findByIdForParty`; rejects non-VIRTUAL. Loads session and webhook state before connections. Computes attendance and percentage. Report `status` is `COMPLETE` only when scheduled duration valid, session status is `COMPLETED` or `CANCELLED`, parties distinct, webhook state settled, and no unresolved/incomplete connections; otherwise `INCOMPLETE` (or `NOT_CALCULABLE`). |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasWebhookProcessingStateService.java` | `stateOf(Long, String)`, `state(Long, String, String, String)` | Counts bound events by status plus unbound events matching exact current room (`appId`, `room`, `fqn`) only when `isExactRoomOf(meetingUrl, sessionId)`. Classifies pending with attempts=0 as pending; pending with attempts>0 as retryWaiting; processing, failed, processed, ignored counts. |

### 5.2 End-to-end webhook flow (`VERIFIED` from code)

1. **Intake:** JaaS sends `POST /webhooks/jaas`. `JaasWebhookController.receive` checks webhook configuration, reads bounded raw body, verifies `X-Jaas-Signature` with `JaasSignatureVerifier.verify`, parses JSON, builds `JaasWebhookEvent` with `PENDING` status, and calls `JaasWebhookIntakeService.store`. `JaasWebhookEventWriter.insert` stores it in `jaas_webhook_events` in a `REQUIRES_NEW` transaction. Unique `idempotency_key` prevents duplicate rows; duplicate deliveries return `200`.
2. **Scheduling/claim:** `JaasWebhookProcessingScheduler.processPendingEvents` runs on the configured schedule. It calls `recoverAbandoned`, then `findDueIds` for due `PENDING` rows ordered by `eventTs, id`, bounded by batch size. For each id, `JaasWebhookClaimService.claim` performs a conditional update in `REQUIRES_NEW` that moves `PENDING → PROCESSING`, increments attempts, sets `claim_token`/`claimed_at`.
3. **Processing:** `JaasWebhookEventProcessor.process` runs in `REQUIRES_NEW`, locks the event row `FOR UPDATE`, checks status and claim token, resolves a handler by event type, calls `handler.handle(event)`, and sets final status (`PROCESSED`/`IGNORED`) plus `processedAt` in the same transaction. Handler exceptions roll back the attempt; scheduler calls `recordFailure` for retry/backoff or final failure.
4. **Binding/connections:**
   - `ROOM_CREATED`/`ROOM_DESTROYED`: `JaasRoomBindingHandler` resolves exact room → virtual session and writes `event.virtualSessionId`; no other writes.
   - `PARTICIPANT_JOINED`/`PARTICIPANT_LEFT`: `JaasParticipantConnectionHandler` resolves the same way, writes `event.virtualSessionId`, parses identifiers, calls `JaasParticipantConnectionService.record`, which locks the `VirtualSession` row and upserts the connection with timestamp/identity rules. No session status/timestamp mutation.
   - Other event types: no handler → `IGNORED`, `errorCode=UNSUPPORTED`.
5. **Retry/recovery:** stale `PROCESSING` claims older than lease (default 300s) are failed if attempts ≥ max (default 5) or released to `PENDING`; failures below max use exponential backoff from 30s capped at 3600s. Every update is fenced by claim token where applicable.
6. **Attendance read:** `AttendanceReportService.report` reads webhook state, computes attendance from stored connections, and returns a report; no attendance table or row is persisted.

### 5.3 How join/leave events affect each target

| Target | Effect of `PARTICIPANT_JOINED` / `PARTICIPANT_LEFT` | Evidence |
|---|---|---|
| `VirtualSession.status` | **No effect.** No webhook handler or connection service calls `setStatus` on `VirtualSession`. Status changes only in `SessionService`: `startIfScheduled` sets `IN_PROGRESS` on first `GET /session` inside window; `end(...)` sets `CANCELLED`/`COMPLETED` on appointment cancellation/completion. | `code_search` showed only `SessionService.java` lines 187/189/200/201 mutate `VirtualSession` state; `JaasParticipantConnectionService.record` reads session lock only. `VERIFIED`. |
| `VirtualSession.startedAt` | **No effect.** Set only by `startIfScheduled` (`clock.instant()` when `SCHEDULED → IN_PROGRESS`) or by `VirtualSession.complete` fallback when completion has no prior start. | `VERIFIED`. |
| `VirtualSession.endedAt` | **No effect.** Set only by `VirtualSession.complete(...)` via `SessionService.end(...)` on appointment completion. Cancellation clears both timestamps. | `VERIFIED`. |
| Attendance records | **No persisted attendance row exists.** Attendance is computed on read from `jaas_participant_connections`, `virtual_sessions`, and webhook processing state. JOIN/LEFT write `joined_at`/`left_at`/`disconnect_reason` in connection rows; report sums union of valid intervals. | `AttendanceReportService` + `JaasAttendanceService`; `VERIFIED`. |
| Participant connection records | JOIN/LEFT write or update `jaas_participant_connections` keyed by `(virtual_session_id, jaas_session_id, participant_id, participant_jid)`. Earliest join/leave kept; contradictory ordering rejected; identity filled once from appointment parties; disconnect reason stored. | `JaasParticipantConnectionHandler`, `JaasParticipantConnectionService`; `VERIFIED`. |
| Webhook event binding | Bound event gets `virtual_session_id` set when exact room matches a single bindable session; event ends `PROCESSED` if edge applied/accepted, `IGNORED` if edge invalid/missing while binding remains set. Constraint `ck_jaas_events_binding` requires binding only for final `PROCESSED`/`IGNORED`. | `V21`, handlers, processor; `VERIFIED`. |

`ROOM_CREATED`/`ROOM_DESTROYED` events only write `jaas_webhook_events.virtual_session_id` when bound; they also do not alter `VirtualSession` state or attendance/connections. `VERIFIED`.

### 5.4 Missing or inconsistent behavior

1. **Webhook join/leave events do not update `virtual_sessions` state/timestamps**, although PRD section 4.3 (line 122) says "Update virtual session states." `VERIFIED` from all handler/service code and search for `VirtualSession` mutations. Impact: a session stays `SCHEDULED` (unless a party fetched `/session` and promoted it to `IN_PROGRESS`) and never becomes `COMPLETED` from a `PARTICIPANT_LEFT` event. `VERIFIED` for code path; impact on report is `INFERRED`/directly visible in `AttendanceReportService.status` logic.
2. **Attendance report completion depends on session status**: `status(...)` requires `session.status` `COMPLETED` or `CANCELLED` for `COMPLETE`. Because webhooks do not change that status, join/leave events alone cannot produce a `COMPLETE` report; appointment completion/cancellation (`SessionService.end`) is required. `VERIFIED` from code.
3. **No persisted attendance records/table**: attendance is derived on read. This may be intended, but the user request to determine effects on "Attendance records" has no separate row entity beyond computed output and connection rows. `VERIFIED` from schema and code.
4. **`V43` migration columns are unmapped** in `VirtualSession.java` and unused in current `main` code; applying the untracked migration to a `ddl-auto=validate` application would require matching entity mapping or would not be used. `VERIFIED` from source; Flyway/runtime behavior `UNKNOWN`.
5. `JaasRoomBindingResolver` ignores ambiguous duplicate room URLs by design; `ix_slots_meeting_url` is non-unique. This is a documented design rule, not necessarily a defect, but duplicate legacy links cause events to stay `IGNORED`. `VERIFIED`.
6. The signature verifier rejects the entire delivery if one `v1` candidate has invalid base64 even if another candidate is valid, because `decode(candidate)` throws during the loop. Low-impact edge case; `INFERRED` from code.
7. No current-tree test asserts a webhook join/leave causes a `VirtualSession` state change (because the behavior is absent). The PostgreSQL E2E acceptance test that could cover full flows was skipped. `VERIFIED` from test inventory/saved results.

---

## Part 6 — Test Evidence

**Phase 0 did not rerun any test.** The instruction says not to rerun tests if that could modify or destabilize the repository without explicit authorization. The results below are the previous run recorded in `PHASE-1-JAAS-AUDIT-REPORT.md` and in the saved Surefire reports in `backend/target/surefire-reports`. Those XML reports were parsed read-only in this phase and their counts matched the prior report. `VERIFIED` for saved report counts; frontend results are `REPORTED`.

### 6.1 Previous test commands and results

| Suite | Exact command | Exit code | Actual result | Label |
|---|---|---|---|---|
| Backend targeted tests | `cd backend && ./mvnw -q test -Dtest='ir.ArkByte.hamyar.video.*Test,SessionControllerTest,SessionServiceTest,AttendanceReportControllerTest,AttendanceReportServiceTest,AppointmentServiceTest,PaymentServiceTest'` | **1** | 21 report classes, **342 tests, 0 failures, 1 error, 40 skipped**. Error: `SessionServiceTest.readingInsideTheWindowStartsTheSession` (`SessionServiceTest.java:250`) → `IntegrationUnavailableException` at `SessionService.java:103`. | `VERIFIED` from saved XML/TXT |
| Frontend appointment/JaaS tests | `cd frontend && npm test -- --run src/features/appointments/JaasMeeting.test.tsx src/features/appointments/AppointmentDetailPage.test.tsx src/features/appointments/DoctorBookingPage.test.tsx` | **0** | 3 files passed, **53 tests passed**: `JaasMeeting.test.tsx` 4, `AppointmentDetailPage.test.tsx` 32, `DoctorBookingPage.test.tsx` 17; duration 37.19s. | `REPORTED` from prior run; not rerun here |
| Frontend type-check | `cd frontend && npm run type-check` | **0** | `tsc --noEmit` produced no errors. | `REPORTED` from prior run; not rerun here |
| PostgreSQL integration/E2E tests | Same backend command; all PostgreSQL-gated classes were skipped. | (run exit 1 due to the SessionService error) | 40 tests skipped because `HAMYAR_PG_TEST_URL` unset. | `VERIFIED` from saved XML + env check |

### 6.2 Saved backend report breakdown (fresh run, 2026-12-20 23:54)

All fresh XML reports from the previous run were parsed. The saved report files are in `backend/target/surefire-reports/`. Stale earlier reports (dated 2026-12-19 or earlier) were excluded.

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `ir.ArkByte.hamyar.controller.AttendanceReportControllerTest` | 9 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.controller.SessionControllerTest` | 7 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.service.AppointmentServiceTest` | 49 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.service.AttendanceReportServiceTest` | 29 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.service.PaymentServiceTest` | 41 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.service.SessionServiceTest` | 17 | 0 | **1** | 0 |
| `ir.ArkByte.hamyar.video.AttendanceReportPostgresIntegrationTest` | 20 | 0 | 0 | **20** |
| `ir.ArkByte.hamyar.video.JaasAttendanceEndToEndAcceptanceTest` | 13 | 0 | 0 | **13** |
| `ir.ArkByte.hamyar.video.JaasAttendanceServiceTest` | 26 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasConnectionDurationServiceTest` | 13 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasParticipantConnectionTest` | 13 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasParticipantIdentityTest` | 19 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasRoomBindingHandlerTest` | 13 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasRoomServiceTest` | 7 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasSignatureVerifierTest` | 15 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasTokenIssuerTest` | 16 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasWebhookIntakeServiceTest` | 3 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasWebhookPostgresTransactionTest` | 7 | 0 | 0 | **7** |
| `ir.ArkByte.hamyar.video.JaasWebhookProcessingSchedulerTest` | 5 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasWebhookProcessingStateServiceTest` | 11 | 0 | 0 | 0 |
| `ir.ArkByte.hamyar.video.JaasWebhookProcessingTest` | 9 | 0 | 0 | 0 |
| **Total** | **342** | **0** | **1** | **40** |

`VERIFIED` by read-only parsing of the saved XML reports. The error and full stack trace are in Part 3.

### 6.3 PostgreSQL and environment status

- `HAMYAR_PG_TEST_URL` is unset in this shell: `HAMYAR_PG_TEST_URL=<unset>`. `VERIFIED`.
- Skipped breakdown: `AttendanceReportPostgresIntegrationTest` 20, `JaasAttendanceEndToEndAcceptanceTest` 13, `JaasWebhookPostgresTransactionTest` 7; total 40. `VERIFIED`.
- These tests exercise real PostgreSQL migrations/constraints/transactions and the full Spring Boot security/acceptance flow; none ran. Therefore actual PostgreSQL schema, Flyway replay, transaction isolation, report queries, and E2E webhook behavior are `UNKNOWN`/not verified.
- Docker shows running containers including `hamyar-hibernate-db-1` (`postgres:16-alpine`, port `5432/tcp` exposed only inside the container per `docker ps`) and `hamyar-presentation-db-1`; no DB connection or alteration was made. `VERIFIED` for `docker ps` output; no credentials or schema were inspected.

### 6.4 Test reliability assessment

- Backend unit/H2/controller tests are mostly green in the saved run (20 of 21 classes with zero errors/failures; 16 of 17 `SessionServiceTest` methods passed). `VERIFIED`.
- The single deterministic error is caused by the uncommitted contract mismatch, not an external service. `VERIFIED`.
- PostgreSQL integration and E2E coverage is skipped, not passed. Frontend Jitsi behavior is mocked; there is no live browser/JaaS E2E. `VERIFIED`/`REPORTED`.
- Full backend and full frontend suites were not run in the earlier targeted run or in this phase. Their status is `UNKNOWN`.

---

## Part 7 — Phase 0 Final Assessment

### 7.1 Repository stability

**Assessment: not stable for starting new work.** `VERIFIED`.

- Branch `main` matches `origin/main` at `11eba3e`, but the working tree is heavily mixed: 31 modified tracked files, 12 untracked files (13 with this report), no staged changes, and 4 untouched stashes.
- Critical JaaS production/test/frontend files exist only as uncommitted or untracked content.
- The backend targeted suite is red with one deterministic error.
- No conflict markers were found, but untracked/mixed changes prevent treating the tree as a clean baseline.
- Repository hygiene issues exist: tracked root artifact `tatus -sbgit status -sbgit status -sb` from commit `22acc75`; old stale Surefire reports are present alongside fresh ones.

### 7.2 Git and branch consistency

**Assessment: inconsistent.** `VERIFIED` for branch state; `INFERRED` for merge risk.

- `main` is the base branch and matches `origin/main` at `11eba3e`.
- `feat/jaas-01-doctor-call-start` is 2 commits ahead and 5 behind `main`.
- Feature branch adds doctor call-start code and room-settlement hardening that are not in `main`; current working tree contains only the feature branch's `V43` file (untracked/identical) and not its Java implementation (`CallState`, `startCall`, `VirtualSession` mapping, `JaasRoomService` lock).
- Feature branch deletes `V44`; `main` tracks `V44` and lacks `V43`. Merging or rebasing as-is risks migration conflicts and losing/duplicating review-moderation migration state.
- Current working-tree changes are not a commit on either branch, so provenance is unclear (from `INFERRED`/Git diff evidence).

### 7.3 Documentation completeness

**Assessment: extensive but not synchronized with committed code.** `VERIFIED` for file presence and contradictions; some documentation counts match working-tree files.

Documentation present in the working tree:

- `backend/docs/PRD.md` (untracked) — Phase 1 requirements and acceptance criteria present.
- `Architecture.md`, `Progress.md`, `Testing-Strategy.md` (untracked).
- `backend/docs/project_instructions.md` (untracked).
- `docs/features/jaas-deployment.md` (untracked).
- 18 Markdown files in `backend/docs/backend-architecture/`: 17 modified tracked files plus untracked `17-video-provider-architecture.md`.

Verified inconsistencies:

- `Architecture.md`, `Progress.md`, and `Testing-Strategy.md` say the PRD text file does not exist in the workspace, while `backend/docs/PRD.md` is present (untracked). `VERIFIED`.
- `Architecture.md` lists `VirtualSession` as having `call_started_at` and `call_started_by_user_id` and links `V43`; current `main` `VirtualSession.java` does not map either column, and V43 is untracked. `VERIFIED`.
- `Progress.md` states V43 adds call-start columns and counts 44 migrations (`V1`–`V44`), matching the mixed working tree rather than committed `main` (43 tracked migrations, V43 absent). It also describes doctor call-start work that is on the feature branch, not on `main`. `REPORTED`/`VERIFIED` contradiction.
- File counts that do match the working tree were verified: 28 controllers, 44 `@Entity` classes, 44 migration files, 134 backend `*Test*.java` files, 39 frontend test files, 35 Java files in `backend/src/main/java/ir/ArkByte/hamyar/video/`, 18 architecture docs. `VERIFIED`.
- Documentation is not committed; `PHASE-1-JAAS-AUDIT-REPORT.md` and `PHASE-0-AUDIT-EVIDENCE.md` are also untracked audit artifacts.

### 7.4 Existing JaaS implementation status

**Assessment: substantial core implementation exists, but Phase 1 is not complete and not ready for acceptance.** `VERIFIED` for code and saved tests; `UNKNOWN` for live behavior.

- Backend code on `main` implements room naming/persistence on `availability_slots.meeting_url`, RS256 JaaS token issuance, appointment-party authorization, signed webhook intake, idempotent inbox, claim/retry/processing, exact room binding, participant connection tracking, and attendance reporting. `VERIFIED`.
- Frontend files implement a Jitsi IFrame join flow with token/expiry checks and mocked tests; some are untracked and uncommitted. `VERIFIED`.
- The current working tree changes the disabled-JaaS contract to `503 SRV-002` and makes `PUT /session/link` always refuse replacement; one test was left on the old contract and fails. `VERIFIED`.
- Known code gaps from inspection:
  - `JaasRoomService.roomFor` has no lock/atomic settlement in the current tree when the slot lacks a managed room (`INFERRED` race; feature branch `4ad5133` adds locking, not merged).
  - Webhook participant events do not update `VirtualSession.status`/timestamps (`VERIFIED`).
  - Frontend has no mid-call connection-failure/rejoin handler (`VERIFIED` by prior code inspection/report; no live test).
- No real JaaS tenant or browser E2E was run; live room creation, token acceptance/rejection/expiry, unauthorized room denial, audio/video, and mid-call reconnect are `UNKNOWN`.

### 7.5 Database and migration consistency

**Assessment: inconsistent branch/tracking state; runtime schema `UNKNOWN`.** `VERIFIED` for files/branches, `INFERRED` for Flyway risk, `UNKNOWN` for live DB.

- `main` tracks `V1`–`V42` and `V44`; working tree adds untracked `V43`; feature branch has `V1`–`V43` and deletes `V44`.
- `V43` is byte-identical to the feature branch version and its columns are not mapped in current `main` `VirtualSession.java`.
- Working-tree numeric order is contiguous `1..44`, but adding `V43` after `V44` is an out-of-order migration risk for a DB that already applied `V44`. Actual Flyway history/behavior is `UNKNOWN`; no out-of-order setting was observed in inspected `application.properties`.
- No PostgreSQL migration test ran (`HAMYAR_PG_TEST_URL` unset); tests use H2 `create-drop` with Flyway disabled. Production config uses `ddl-auto=validate`. Actual existing schema match is `UNKNOWN`.

### 7.6 Test reliability

**Assessment: partial; not sufficient for acceptance.** `VERIFIED` for saved test results, `REPORTED` for frontend.

- Backend targeted run: 342 tests, 0 failures, 1 error, 40 skipped, exit 1. The error is deterministic and explained in Part 3.
- All 40 PostgreSQL-gated tests skipped; no real PostgreSQL transaction/migration/E2E proof.
- Frontend prior run: 3 files / 53 tests passed, exit 0; type-check exit 0; Jitsi is mocked and prior run was not repeated here.
- No full backend/frontend suite run in evidence; no live JaaS/browser check.

### 7.7 Outstanding technical uncertainties

| Item | Status |
|---|---|
| Intended disabled-JaaS contract and error precedence (window check before/after 503 check) | `UNKNOWN` — current tree has `503` inside window, early request still hits window `403` first. |
| Whether `feat/jaas-01-doctor-call-start` (`dcc1c2e`, `4ad5133`) belongs to Phase 1 or is separate work | `UNKNOWN` — branch is unmerged and diverged; audit did not merge/rebase. |
| Disposition of untracked `V43` and conflict with tracked `V44` | `UNKNOWN` — must be decided before implementation. |
| Actual PostgreSQL schema / `flyway_schema_history` / migration ordering config | `UNKNOWN` — no DB connection/test run; `HAMYAR_PG_TEST_URL` unset. |
| Real JaaS tenant acceptance of tokens, room lifecycle, expiry rejection, unauthorized denial | `UNKNOWN` — no credentials/browser E2E. |
| Audio/video communication and mid-call network-drop/reconnect behavior | `UNKNOWN` — no live browser/JaaS test. |
| Full backend and frontend regression suite status | `UNKNOWN` — only targeted runs recorded. |
| Room-settlement concurrency fix and tests on `main` | `UNKNOWN`/not present — feature branch has them; current tree does not. |
| Webhook session-state transition design (implement vs document existing lifecycle ownership) | `UNKNOWN` — code does not update session state; PRD asks for it. |
| Repository hygiene decisions for tracked `tatus...` artifact and stale Surefire reports | `UNKNOWN` — not changed in this audit. |

### 7.8 Risks to resolve before Phase 1

1. **Red test baseline:** `SessionServiceTest.readingInsideTheWindowStartsTheSession` fails deterministically. Must be resolved or explicitly reconciled before new work.
2. **Branch/migration conflict:** mixing `V43` with `main`'s `V44` and diverged feature branch can cause Flyway failure, schema drift, or accidental loss of review-moderation migration.
3. **Untracked critical source:** backend JaaS changes, frontend `JaasMeeting` files, and docs are uncommitted/untracked; a clean checkout would lose or diverge from them.
4. **Incomplete database verification:** 40 PostgreSQL tests skipped; actual schema and constraints on production PostgreSQL are unknown.
5. **Unverified live JaaS:** no proof of real token acceptance/expiry rejection, unauthorized room denial, two-party communication, or reconnect.
6. **Room concurrency:** unmerged slot locking/hardening means current tree can rotate a room non-atomically under concurrent first joins (`INFERRED`).
7. **Webhook/session-state gap:** join/leave events do not update `VirtualSession.status`/timestamps; report can remain `INCOMPLETE` without separate completion/cancellation.
8. **Frontend mid-call failure gap:** no mid-call disconnect/reconnect listener; only initial failure/retry and manual leave/dispose are covered.
9. **Misleading documentation:** docs claim PRD absence and describe V43/doctor call-start state that is not in `main`, risking incorrect implementation decisions.
10. **Repository hygiene:** tracked terminal-output artifact and stale build reports reduce trust in repository inspection.

No conclusion in this report declares Phase 1 complete or recommends starting Phase 2.

---

## Required Phase 0 Summary

- **Current branch and HEAD:** `main` at `11eba3e1a14950e810b93d3604988e3271030eeb` (`feat(financial): implement commission policy management`); `main` equals `origin/main` and local merge base.
- **Working tree summary:** before this report, **31 modified tracked files**, **12 untracked files**, **0 staged changes**; unstaged diff `31 files changed, 1321 insertions(+), 139 deletions(-)`. After creating this report: 13 untracked files including `PHASE-0-AUDIT-EVIDENCE.md`. 4 existing stashes untouched; no conflict markers; tracked artifact `tatus -sbgit status -sbgit status -sb` present from `22acc75`.
- **Number of modified and untracked files:** 31 modified, 12 untracked before this report (13 untracked including this report).
- **SessionService failure root-cause assessment:** `SessionService.session` (uncommitted) now throws `IntegrationUnavailableException` (`503 SRV-002`) when `jaasProperties.isEnabled()` is false, before `startIfScheduled`. `SessionServiceTest.setUp` leaves JaaS disabled, and `readingInsideTheWindowStartsTheSession` does not enable it. Therefore the call at `SessionServiceTest.java:250` throws at `SessionService.java:103`; status promotion/timestamp assertions are never reached. At `HEAD` (`11eba3e`), source inspection shows `startIfScheduled` ran before the disabled check and returned a raw link, so the failure was introduced by the current uncommitted contract change; actual HEAD test was not rerun.
- **Migration consistency assessment:** working tree has contiguous `V1`–`V44`; `main` tracks `V1`–`V42` + `V44` and lacks `V43`; `feat/jaas-01-doctor-call-start` tracks `V1`–`V43` and deletes `V44`. `V43__jaas_doctor_call_start.sql` is untracked and byte-identical to the feature branch file; its columns are not mapped in current `VirtualSession.java`. Adding `V43` after `V44` is an out-of-order migration risk on an existing database (`INFERRED`). Actual DB schema/Flyway history is `UNKNOWN` because `HAMYAR_PG_TEST_URL` is unset and no DB query was run.
- **Webhook and VirtualSession findings:** intake verifies HMAC signature before JSON parse, stores `PENDING` rows with unique idempotency key, scheduler claims due rows with conditional updates/claim tokens, retries with exponential backoff (max 5 attempts, 300s lease by default), and processor handles each event in `REQUIRES_NEW` with row lock. Only `JaasRoomBindingHandler` (`ROOM_CREATED`/`ROOM_DESTROYED`) and `JaasParticipantConnectionHandler` (`PARTICIPANT_JOINED`/`PARTICIPANT_LEFT`) exist. Participant events update `jaas_participant_connections` and bind `jaas_webhook_events.virtual_session_id`; they do **not** update `VirtualSession.status`, `startedAt`, or `endedAt`. Those fields change only in `SessionService.startIfScheduled` (first `/session` read inside window) and `SessionService.end` (appointment completion/cancellation). Attendance is computed from connection rows (no persisted attendance table); report status requires session `COMPLETED`/`CANCELLED` for `COMPLETE`.
- **Test execution summary:** no test rerun in Phase 0. Previous backend targeted command exited **1** with **342 tests, 0 failures, 1 error, 40 skipped**; the error is the `SessionServiceTest` failure above. Saved XML reports confirm the counts. Skipped: `AttendanceReportPostgresIntegrationTest` 20, `JaasAttendanceEndToEndAcceptanceTest` 13, `JaasWebhookPostgresTransactionTest` 7 (all PostgreSQL-gated; `HAMYAR_PG_TEST_URL` unset). Previous frontend targeted run (`REPORTED`): exit 0, 3 files/53 tests passed; `npm run type-check` exit 0. No live JaaS/browser E2E.
- **Outstanding Phase 0 blockers:**
  1. Red backend test baseline (`SessionServiceTest` contract mismatch).
  2. Unresolved branch/provenance decision for `feat/jaas-01-doctor-call-start` (`dcc1c2e`, `4ad5133`) and the untracked `V43` versus tracked `V44` migration state.
  3. No PostgreSQL verification: 40 tests skipped; actual DB schema/Flyway history unknown.
  4. No live JaaS tenant/browser E2E: token acceptance/expiry, unauthorized denial, audio/video, reconnect unknown.
  5. Documentation/PRD claims do not match committed `main`; PRD and critical files are untracked.
  6. Open code gaps in current tree: room-settlement concurrency, webhook-to-`VirtualSession` state update, frontend mid-call disconnect/rejoin.
- **Recommended next Phase 0 action:** confirm the intended audit baseline (committed `main` state versus including `feat/jaas-01-doctor-call-start`) and the `V43`/`V44` migration disposition; then, with explicit authorization, run the PostgreSQL-gated suites against a disposable PostgreSQL 16 database and a controlled JaaS/browser check to close the remaining `UNKNOWN` items and recapture exact evidence. Do not start implementation or Phase 2 before those Phase 0 decisions and evidence gaps are closed.

Wait for further instructions. No implementation, no commit, no push, no merge.
