# Phase 1 — JaaS Audit Report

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
**Audit scope:** Phase 1 only: complete and stabilize the existing JaaS integration
**Audit date:** 2026-12-20
**Mode:** Read-only technical audit. No source, migration, configuration, or frontend file was changed. No commit, push, or merge was performed.

**Evidence labels used in this report**

| Label | Meaning |
|---|---|
| `VERIFIED` | Confirmed from the current working tree, file inspection, or an executed command/test. |
| `REPORTED BUT NOT VERIFIED` | Stated in existing documentation or a branch/PR, but not confirmed by current code or an executed test. |
| `INFERRED` | A conclusion derived from code structure or a failed test; the failure mode itself was not reproduced end-to-end. |
| `NOT VERIFIED` | Not established because required infrastructure, credentials, or a real provider/browser was unavailable. |

**Primary source of truth:** `backend/docs/PRD.md` (present in the working tree; untracked).
**Project documents reviewed:** `Architecture.md`, `Progress.md`, `Testing-Strategy.md`, `backend/docs/project_instructions.md`, and the backend architecture documents where relevant.

---

## 1. Executive summary

Phase 1 is **partially complete and not ready for review or acceptance**. The main JaaS building blocks exist in the backend and frontend: room naming and persistence, RS256 token signing, appointment-party authorization, signed webhook intake, idempotent inbox, retry/claim processing, participant connection tracking, attendance reporting, and a JaaS page in the frontend.

The current working tree is not in a releasable state:

- **The relevant backend test command fails.** `SessionServiceTest.readingInsideTheWindowStartsTheSession` errors because uncommitted production code now throws `503 SRV-002` when JaaS is disabled, while that test still expects the old behavior. Result: 342 tests, 1 error, 40 skipped, exit code 1. `VERIFIED`.
- **The working tree is mixed and uncommitted.** There are 31 modified tracked files and 11 untracked files, including critical JaaS files, frontend meeting files, documentation, and `V43__jaas_doctor_call_start.sql`. `VERIFIED`.
- **A separate local branch `feat/jaas-01-doctor-call-start` has two commits not merged into `main`**, including doctor-call-start and room-settlement hardening work. The working tree contains its `V43` migration file but not its Java implementation. `VERIFIED`.
- **No real JaaS or PostgreSQL end-to-end verification was executed.** All 40 PostgreSQL-gated tests were skipped because `HAMYAR_PG_TEST_URL` is unset, and frontend tests mock the Jitsi IFrame API. `VERIFIED`.
- **A room-rotation race exists when a slot does not already hold a managed room.** `JaasRoomService.roomFor` reads, generates, and saves without locking the slot row. `INFERRED` from code; no reproduction test exists in the current tree.
- **Webhook participant events do not update `virtual_sessions` state.** They update `jaas_participant_connections` and bind the event, but PRD section 4.3 requires webhook processing to update virtual session states. `VERIFIED` from `JaasParticipantConnectionHandler` and `JaasParticipantConnectionService`.

**Estimated Phase 1 completion:** approximately **65%**. Core functionality exists and many unit/controller/H2 tests pass, but the failing session test, concurrency gap, webhook state gap, branch/migration inconsistency, and missing live E2E verification prevent Phase 1 acceptance.

---

## 2. Repository and Git status

### 2.1 Commands executed and relevant outputs

| Check | Exact command | Relevant result |
|---|---|---|
| Repository root | `git rev-parse --show-toplevel` | `/run/media/hossein_hb/F1/programing/software_analysis_and_design/hamyar-health` |
| Current branch | `git branch --show-current` | `main` |
| Upstream/base | `git rev-parse main origin/main` | Both `11eba3e1a14950e810b93d3604988e3271030eeb`; `main` tracks `origin/main`, 0 ahead / 0 behind local tracking ref. |
| Merge base | `git merge-base main origin/main` | `11eba3e1a14950e810b93d3604988e3271030eeb` |
| Working tree branch status | `git status --porcelain=v1 -b` | `## main...origin/main`; 31 modified files, 11 untracked files; no staged entries. |
| Staged diff | `git diff --cached --stat` | Empty output; nothing staged. |
| Unstaged diff summary | `git diff --stat` | `31 files changed, 1321 insertions(+), 139 deletions(-)` |
| Stashes | `git stash list` | 4 existing stashes: 2 WIP entries on `chore/no-task-integrate-working-changes` and 2 on `main`; none were popped or modified. |
| Conflict markers | `grep -rnE '^(<<<<<<<|=======|>>>>>>>)' backend/src frontend/src --include='*.java' --include='*.ts' --include='*.tsx' --include='*.sql' --include='*.properties'` | No matches. |
| Remote configuration | `git remote -v` | `origin git@github.com:hossein-hb/hamyar-health.git`; `university ssh://git@git.kntu.ac.ir:44022/system-design-analysis/4051/team9/hamyar-health.git` |
| Feature branch divergence | `git log --oneline main..feat/jaas-01-doctor-call-start` | `4ad5133 fix(jaas): harden room settlement and availability slots`; `dcc1c2e feat(jaas): allow doctors to start virtual appointment calls` |
| Main commits absent from feature branch | `git log --oneline feat/jaas-01-doctor-call-start..main` | `11eba3e`, `78b6528`, `3e5454d`, `436687b`, `b59e23d` (5 commits). |
| Tracked migration count | `git ls-tree -r main --name-only \| grep -c 'db/migration/V'` | `43`; `V43__jaas_doctor_call_start.sql` is **not tracked on `main`**. |
| Working-tree migration count | `ls backend/src/main/resources/db/migration/V*.sql \| wc -l` | `44` (V1–V44 in the working tree; V43 is untracked). |
| Tracked migration file count | `git ls-tree -r main --name-only \| grep 'db/migration/V'` | 43 tracked migrations on `main`; V44 is tracked. |

### 2.2 Branch inventory

Current branch: `main`.

Local branches (`git branch`):

- `backup/pre-stage13-footer-cleanup`
- `chore/no-task-integrate-working-changes`
- `feat/HM-02-review-moderation`
- `feat/HM-03-admin-doctor-management`
- `feat/HM-04-doctor-account-control`
- `feat/HM-05-doctor-public-profile`
- `feat/HM-06-review-submission-ui`
- `feat/HM-07-appointment-details`
- `feat/HM-08-patient-medical-file-upload`
- `feat/HM-09-doctor-prescription-upload`
- `feat/HM-10-patient-name-display`
- `feat/appointment-expiry`
- `feat/appointment-expiry-scheduler`
- `feat/appointment-payment-confirm`
- `feat/appointment-payment-final-qa`
- `feat/appointment-payment-hold-db`
- `feat/appointment-pending-payment`
- `feat/appointment-pricing`
- `feat/auth-email-notification`
- `feat/doctor-pricing-ui`
- `feat/jaas-01-doctor-call-start`
- `feat/patient-booking-payment-ui`
- `fix/auth-lifecycle-test-infrastructure`
- `integrate/appointment-payment-chain`
- `main`
- `restructure-history`

Remote tracking refs exist for `origin/*` and `university/*`; no `git fetch` was run because this is a read-only audit, so remote refs reflect the local Git database. Key remotes: `origin/main`, `university/main`. Other remote refs include feature/docs/test branches for B1/B2 and HM-related work.

**Base branch conclusion:** `main` is the current base branch and matches `origin/main` at `11eba3e`. `feat/jaas-01-doctor-call-start` is a separate local branch that is 2 commits ahead and 5 commits behind `main` (`VERIFIED`).

### 2.3 Working tree changes

Unstaged modified files (31 total):

- `.env.example`
- `backend/docs/backend-architecture/01-system-overview.md` through `16-developer-learning-roadmap.md` and `README.md`
- `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java`
- `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java`
- `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java`
- `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java`
- `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java`
- `backend/src/main/resources/application.properties`
- `backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java`
- `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java`
- `backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java`
- `backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java`
- `frontend/src/features/appointments/AppointmentDetailPage.test.tsx`
- `frontend/src/features/appointments/AppointmentDetailPage.tsx`
- `frontend/src/services/appointmentService.ts`

Untracked files (11 total):

- `Architecture.md`
- `Progress.md`
- `Testing-Strategy.md`
- `backend/docs/PRD.md`
- `backend/docs/project_instructions.md`
- `backend/docs/backend-architecture/17-video-provider-architecture.md`
- `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql`
- `docs/features/jaas-deployment.md`
- `frontend/src/features/appointments/JaasMeeting.test.tsx`
- `frontend/src/features/appointments/JaasMeeting.tsx`
- `frontend/src/services/jitsiExternalApi.ts`

Important unstaged behavior changes (`VERIFIED` from `git diff`):

- `SessionService.session` now throws `IntegrationUnavailableException` when `jaasProperties.isEnabled()` is false, instead of returning the stored raw join URL. It also calls `startIfScheduled` only after the JaaS-enabled check.
- `SessionService.updateLink` now always throws `BusinessRuleViolationException` with `422 BIZ-010` for active virtual appointments, instead of only when JaaS is enabled.
- `JaasProperties`, `SessionController` Javadoc, and `application.properties` comments were updated to say JaaS is the only provider and disabled JaaS returns `503 SRV-002`.
- `SessionServiceTest` was updated for the new 503 and update-link behavior, but its existing `readingInsideTheWindowStartsTheSession` test was **not** updated to enable JaaS; this is the failing test in section 6.

### 2.4 Commits relevant to video calling

Relevant commits observed with `git log --oneline --all --grep='jaas\|JaaS\|video\|Video\|meeting\|Meeting' -i` and path-filtered history:

| Commit | Subject | Note |
|---|---|---|
| `4ad5133` | `fix(jaas): harden room settlement and availability slots` | On `feat/jaas-01-doctor-call-start`; not in `main`. |
| `dcc1c2e` | `feat(jaas): allow doctors to start virtual appointment calls` | On `feat/jaas-01-doctor-call-start`; not in `main`. |
| `8e86592` | Merge chore/no-task-integrate-working-changes into main (JaaS video, attendance); renumber JaaS migrations to V19-V24 | In history of `main`. |
| `0c3f847` | `feat(video): include webhook state in attendance reports` | Attendance/report history. |
| `9873772` | `feat(video): calculate per-participant attendance` | Attendance history. |
| `0781390` | `feat(video): resolve JaaS participant identities` | Identity resolution. |
| `0b89b68` | `feat(video): calculate participant connection durations` | Duration tracking. |
| `dc8feda` | `feat(video): track JaaS participant connections` | Connection tracking. |
| `48c1ad3` | `feat(video): bind JaaS events to virtual sessions` | Event binding. |
| `f590b7e` | `feat(video): add reliable webhook event processing` | Processing/retry work. |
| `7a4c97d` | `feat(video): add secure JaaS webhook intake` | Intake work. |
| `78ed96d` | `feat(appointment): return signed JaaS meeting access with session info` | Session token response. |
| `778046b` | `feat(doctor): manage JaaS room names for virtual slots` | Room naming. |
| `5a204a9` | `feat(video): sign one-room JaaS tokens with documented claims` | Token issuer. |
| `1ee1826` | `feat(video): add JaaS configuration properties and environment wiring` | Configuration. |
| `a862a71` | `feat(infra): add pinned self-hosted Jitsi stack for video consultations (no-task)` | Prepared `infra/jitsi` stack; not Phase 1 provider integration. |

Recent `main` HEAD: `11eba3e feat(financial): implement commission policy management` (2026-12-19 16:43:08 +0330). `VERIFIED`.

### 2.5 Existing unfinished work and suspicious changes

1. **Mixed branch state / uncommitted JaaS work** — `VERIFIED`. `main` is at `11eba3e`; the working tree has uncommitted changes to `SessionService`, `SessionController`, DTOs, `JaasProperties`, `application.properties`, frontend meeting components, tests, and docs. The untracked `V43__jaas_doctor_call_start.sql` is byte-for-byte identical to the `V43` file on `feat/jaas-01-doctor-call-start` (SHA-256 `e25f0291...c151795c`), but `main` has no `CallState`, no `VirtualSession.callStartedAt`/`callStartedByUserId` fields, and no doctor call-start endpoints. `V43` also adds columns not mapped by the current `VirtualSession` entity (`backend/src/main/java/ir/ArkByte/hamyar/appointment/domain/VirtualSession.java`).
2. **Feature branch divergence** — `VERIFIED`. `feat/jaas-01-doctor-call-start` has two commits not on `main` and is missing five `main` commits. `git diff --stat main..feat/jaas-01-doctor-call-start -- backend/src/main/resources/db/migration/` shows it adds `V43__jaas_doctor_call_start.sql` and **deletes** `V44__review_moderation_status.sql`. Merging it into `main` as-is would conflict with the migration history that `main` already has.
3. **Tracked root artifact** — `VERIFIED` but unrelated to JaaS runtime: `tatus -sbgit status -sbgit status -sb` is a tracked text file at repository root (tracked in commit `22acc75`). It is not shown by `git status` because it is already committed. Its content looks like captured terminal output (`git log` lines). This is suspicious repository hygiene; it does not appear in the Phase 1 code paths.
4. **Existing stashes** — `VERIFIED`: 4 stashes exist and were not touched.

---

## 3. Backend architecture and implementation

### 3.1 Component audit

| Component / path | Responsibility and important methods | Dependencies | Current behavior | Relevant tests | Identified problems / evidence |
|---|---|---|---|---|---|
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java` — `SessionController` | HTTP layer for `GET /appointments/{id}/session`, `PUT /appointments/{id}/session/link`, `GET /appointments/{id}/attendance-report`. Methods: `session(...)`, `updateLink(...)`, `attendanceReport(...)`, `forbidCaching(...)`. | `SessionService`, `AttendanceReportService`, `HamyarPrincipal`. | `GET /session` requires authenticated principal and sets `Cache-Control: no-store` / `Pragma: no-cache`. `PUT /session/link` requires `ROLE_DOCTOR` and always reaches `SessionService.updateLink`; current working tree always answers 422 for active virtual visits. Attendance report is for the two parties. | `SessionControllerTest` (7 tests, all passed), `AttendanceReportControllerTest` (9 passed), `EndpointRouteCoverageTest` ran in broader reports but is outside selected scope. | `VERIFIED`: no doctor call-start endpoint exists on `main`; the feature branch adds one, not present here. `updateLink` refusal is an intentional Phase 1/2 boundary, not a Phase 2 implementation. Controller only sets no-store on session/link, not attendance report (attendance report has no token). |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` — `SessionService` | Join gate and meeting data. Methods: `session(Long userId, Long appointmentId)`, `withMeeting(...)`, `updateLink(...)`, `openIfVirtual(Appointment)`, `end(Appointment, VirtualSessionStatus)`, `startIfScheduled(...)`. | `AppointmentRepository`, `AvailabilitySlotRepository`, `VirtualSessionRepository`, `AppointmentMapper`, `Clock`, `JaasProperties`, `JaasTokenIssuer`, `JaasRoomService`. | Finds the appointment only for its two parties via `findByIdForParty`. Rejects `PENDING_PAYMENT`/non-PENDING/CONFIRMED states with 409; IN_PERSON returns attendance data without meeting. VIRTUAL enforces a 15-minute pre-start window through `SessionWindowException`; checks `jaasProperties.isEnabled()` (uncommitted change makes disabled JaaS throw 503 `SRV-002`); promotes `SCHEDULED` to `IN_PROGRESS` on first read; gets room from `JaasRoomService.roomFor`; issues a token for the caller; doctor is moderator only if `doctor.getUser().getId().equals(userId)`. `openIfVirtual` creates a `VirtualSession` if missing and, when JaaS is enabled, calls `roomService.roomFor`. | `SessionServiceTest` (17 tests: 16 passed, 1 error), `SessionControllerTest` (7 passed). | **Working-tree regression: `readingInsideTheWindowStartsTheSession` fails** at `SessionService.java` line 103 because JaaS is not enabled in that test. `VERIFIED`. `session` checks the time window before checking JaaS enabled, so disabled JaaS before the window returns 403 `AUTH-012`, while inside the window returns 503 `SRV-002`. `VERIFIED` from control flow. `session` does not update virtual session state from webhook events. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/domain/VirtualSession.java` — `VirtualSession` | JPA entity for table `virtual_sessions`. Fields: `id`, `appointment` (one-to-one, unique), `startedAt`, `endedAt`, `recordingUrl`, `status` (`VirtualSessionStatus` default `SCHEDULED`), `createdAt`, `updatedAt`. Methods `cancel()`, `complete(Instant, Instant)`. | `Appointment`, JPA, Lombok. | Enforces the existing lifecycle timestamps through methods; `cancel()` clears times; `complete()` ensures a later `endedAt`. No `provider`, `roomName`, `meetingUrl`, `providerStatus`, `fallbackReason`, `failoverCount`, or `callStartedAt` fields in the entity on `main`. | `EntityModelTest` and domain tests were in earlier reports; current targeted run did not execute `EntityModelTest`. `SessionServiceTest` exercises `cancel`/`complete` behavior (passed except the unrelated failing test). | `VERIFIED`: room is not stored on `VirtualSession`; it lives on `availability_slots.meeting_url`. The untracked `V43` migration adds `call_started_at` and `call_started_by_user_id` plus constraints, but the entity does not map them. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java` — `JaasProperties` | Configuration prefix `hamyar.jaas`. Fields include `enabled`, `appId`, `apiKeyId`, `privateKey`, `jwtTtlSeconds` (default 3600), `domain` (default `8x8.vc`), `webhookSecret`, `webhookTimestampToleranceSeconds` (300), `webhookProcessingMaxAttempts` (5), `webhookProcessingClaimLeaseSeconds` (300), `webhookProcessingRetryBaseSeconds` (30), `webhookProcessingBatchSize` (50). Methods `isEnabled()`, `publicDomain()`, `roomBaseUrl()`, `isWebhookConfigured()`. | Spring Boot configuration binding via `JaasConfig`. | Only JaaS settings exist; no provider enum/interface or self-hosted Jitsi properties. `publicDomain()` strips `https://`; `roomBaseUrl()` builds `https://<domain>/<appId>` when App ID is set. | `JaasTokenIssuerTest` covers missing/blank identifiers and TTL bounds indirectly; `JaasProperties` itself has no dedicated test in the current tree. | `VERIFIED`: private key is not returned in `SessionMeetingResponse`; getter exists but only token issuer reads it. Comments in the working tree were changed by uncommitted edits. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasTokenIssuer.java` — `JaasTokenIssuer` | Signs one token per request. Methods `issue(room, userId, displayName, now, appointmentEnd, moderator)`, `expiresAt(...)`, `context(...)`, `parsePrivateKey(...)`, `load(...)`, `enabled()`. | `JaasProperties`, Jackson 3 `ObjectMapper`, JJWT 0.13.0, RSA private key. | Builds RS256 token with header `kid=apiKeyId`, `typ=JWT`; claims `iss=chat`, `aud=jitsi`, `sub=appId`, `room`, `context.user` (`id`, `name`, `moderator: "true"` only for doctor), `context.features` booleans all false, `context.room.regex=false`, `iat`, `nbf` 30s skew, `exp`. `exp` is `min(now + jwtTtlSeconds, appointmentEnd + 600s)`. Requires non-blank room; refuses when disabled. | `JaasTokenIssuerTest` (16 tests, all passed). | `VERIFIED`: signing and claims conform to intended JaaS contract at unit level. Live acceptance/validation by JaaS is `NOT VERIFIED`. Private key is PKCS#8 only and fails fast on malformed/missing key. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasRoomService.java` — `JaasRoomService` | Owns the room of an appointment. Methods `roomFor(Appointment)`, `joinUrl(String)`. | `MeetingUrlGenerator`, `AvailabilitySlotRepository`, `AvailabilitySlot`. | Reads `appointment.getSlot().getMeetingUrl()`. If `MeetingUrlGenerator.roomOf` recognizes an exact managed room of the current App ID, reuses it. Otherwise generates `MeetingUrlGenerator.newRoom()` and saves the slot with `meetingUrlGenerator.url(room)`. `joinUrl` builds the URL. | `JaasRoomServiceTest` (7 tests, all passed; Mockito unit test, not DB integration). | **Concurrency gap** (`INFERRED` from code): `roomFor` has no lock or compare-and-set. Two concurrent calls with a non-managed/blank slot link can both read `null`, generate different rooms, and save; the last save wins and one issued token can name a room no longer stored. `roomFor` is called in `SessionService.session` and `SessionService.openIfVirtual`. Feature branch `4ad5133` contains room-settlement hardening and `JaasRoomSettlementConcurrencyTest`; neither is in `main` working tree. Room is persisted on `availability_slots.meeting_url`, not on `VirtualSession`. |
| `backend/src/main/java/ir/ArkByte/hamyar/doctor/service/MeetingUrlGenerator.java` — `MeetingUrlGenerator` | Generates and validates room names/URLs. Methods `generate()`, `newRoom()`, `url(String)`, `roomOf(String)`, `isGenerated(String)`. | `JaasProperties`. | `newRoom()` returns `hamyar-` + 32 lower-case hex chars (UUID without dashes). `url(room)` is `jaasProperties.roomBaseUrl() + "/" + room`. `roomOf` accepts only exact `https://<domain>/<appId>/hamyar-<32 hex>`; `isGenerated` accepts `^hamyar-[0-9a-f]+$` for legacy 16-hex rooms and current 32-hex rooms. | `JaasRoomServiceTest` covers URL shape, rotation, stability, uniqueness, non-personal name (tests passed). | `VERIFIED`: room has 128 random bits and a stable `hamyar-` prefix. `roomOf` intentionally does not accept legacy or doctor-typed URLs; those are rotated. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/api/JaasWebhookController.java` — `JaasWebhookController` | Public webhook endpoint `POST /webhooks/jaas`. Methods `receive(HttpServletRequest)`, `readBounded(...)`, `parse(...)`, `toEvent(...)`, `roomName(...)`. | `JaasSignatureVerifier`, `JaasWebhookIntakeService`, `JaasProperties`, Jackson `ObjectMapper`. | Rejects with 503 if webhook secret is not configured; reads at most 100 KiB raw body (413 if over); verifies signature **before** JSON parse; requires `idempotencyKey`, `eventType`, numeric `timestamp`; stores raw body and envelope; returns 200 for stored or duplicate event; returns 400/401/415/503 for malformed content/signature/content type/missing secret. | `JaasWebhookControllerTest` (11 tests, all passed). | `VERIFIED`: raw body is verified before parsing and no event is mapped to an appointment in the controller. `toEvent` uses `fqn` split at first `/` for `roomName`; `virtualSessionId` is decided later during processing. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasSignatureVerifier.java` — `JaasSignatureVerifier` | Verifies `X-Jaas-Signature`. Methods `verify(headerValue, rawBody)`, `parse(...)`, `requireFreshTimestamp(...)`, `hmac(...)`, `decode(...)`. | `JaasProperties`, `Clock`. | Expects header format `t=<unix seconds>,v1=<base64>`; calculates `HMAC-SHA256(secret, t + "." + raw body UTF-8)`; accepts only `v1`; compares bytes with `MessageDigest.isEqual`; accepts timestamp inside ±`webhookTimestampToleranceSeconds` (default 300). Missing/invalid/expired/future → 401; no secret → 503. | `JaasSignatureVerifierTest` (15 tests, all passed). | `VERIFIED`: no downgrade to older schemes; constant-time compare. A malformed base64 in one `v1` candidate causes rejection even if another candidate is valid (`INFERRED` from `decode(candidate)` loop); low impact. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasWebhookIntakeService.java` — `JaasWebhookIntakeService`; `JaasWebhookEventWriter.java` — `JaasWebhookEventWriter` | Idempotent insertion into `jaas_webhook_events`. `JaasWebhookIntakeService.store(event)`; `JaasWebhookEventWriter.insert(event)` uses `@Transactional(REQUIRES_NEW)`. | `JaasWebhookEventRepository`, `JaasWebhookEventWriter`. | Does existence pre-check for normal duplicates; catches unique violation SQLState `23505` for concurrent inserts and reports duplicate; insert is in its own transaction so a duplicate rollback does not poison the caller. Stores row with `PENDING` status. | `JaasWebhookIntakeServiceTest` (3 tests, all passed), `JaasWebhookControllerTest` duplicate test (passed), `JaasWebhookPostgresTransactionTest` (7 tests skipped because no PG URL). | `VERIFIED`: dedupe is backed by database unique constraint `uq_jaas_events_idempotency` (`V19__jaas_webhooks.sql`). PostgreSQL transaction behavior not verified in this run because those 7 tests were skipped. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasWebhookClaimService.java` — `JaasWebhookClaimService`; `JaasWebhookProcessingScheduler.java` — `JaasWebhookProcessingScheduler`; `JaasWebhookEventProcessor.java` — `JaasWebhookEventProcessor`; `JaasWebhookProcessingStateService.java` — `JaasWebhookProcessingStateService` | Claim, retry, processing, and inbox state. `claim(id)` conditional update; `recoverAbandoned()`; `recordFailure(id, token)`; scheduler `processPendingEvents()` runs `@Scheduled(fixedDelayString = "${hamyar.jaas.webhook-processing-interval-ms:30000}", initialDelayString = "${hamyar.jaas.webhook-processing-initial-delay-ms:60000}")`; processor `process(id, token)` locks row `FOR UPDATE`, resolves handler, finishes status in same transaction; state service counts bound/unbound event states. | `JaasWebhookEventRepository`, `JaasProperties`, `Clock`, `List<JaasWebhookHandler>`, `VirtualSessionRepository`. | Claim is single conditional `UPDATE ... WHERE status='PENDING' AND (nextAttemptAt IS NULL OR nextAttemptAt <= now)` and increments attempts; claim commits in `REQUIRES_NEW`. Scheduler processes due events ordered by `eventTs, id`, isolates each event, catches runtime failures and calls `recordFailure`. Processor skips if status/token changed; handler outcome must be `PROCESSED` or `IGNORED`; unknown event types become `IGNORED` with `UNSUPPORTED`; stale claims recover after lease or fail when attempts exhausted; exponential backoff capped at 3600s. | `JaasWebhookProcessingTest` (9 tests, all passed), `JaasWebhookProcessingSchedulerTest` (5 passed), `JaasWebhookProcessingStateServiceTest` (11 passed), `JaasWebhookPostgresTransactionTest` (7 skipped). | `VERIFIED`: transactional boundary and claim fencing are implemented as described. `@EnableScheduling` exists in `common/config/SchedulingConfig.java`. No real PostgreSQL concurrency verification in this run. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasRoomBindingResolver.java` — `JaasRoomBindingResolver`; `JaasRoomBindingHandler.java` — `JaasRoomBindingHandler` | Decide which virtual session a verified room event belongs to; handle `ROOM_CREATED`/`ROOM_DESTROYED`. Methods `resolveSessionId(JaasWebhookEvent)`, `isExactRoomOf(meetingUrl, sessionId)`, `supports(...)`, `handle(...)`. | `JaasProperties`, `MeetingUrlGenerator`, `VirtualSessionRepository`. | Checks event `appId` equals configured App ID, `fqn` equals `appId + "/" + roomName`; builds whole `meetingUrlGenerator.url(roomName)`; queries `VirtualSessionRepository.findBindableIdsByMeetingUrl(meetingUrl, VIRTUAL, {PENDING,CONFIRMED,COMPLETED}, CANCELLED)`; binds only when exactly one candidate exists. `ROOM_CREATED`/`ROOM_DESTROYED` writes `virtualSessionId` on the event; other event types are unsupported. | `JaasRoomBindingHandlerTest` (13 tests, all passed), `JaasRoomServiceTest` (room URL, etc.), E2E binding tests skipped (13 skipped). | `VERIFIED`: no prefix/substring matching; another tenant or ambiguous duplicate room stays unbound. Room is resolved through the slot's current `meeting_url`; no second room table. |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasParticipantConnectionHandler.java` — `JaasParticipantConnectionHandler`; `JaasParticipantConnectionService.java` — `JaasParticipantConnectionService`; `JaasParticipantIdentityResolver.java` — `JaasParticipantIdentityResolver` | Process `PARTICIPANT_JOINED`/`PARTICIPANT_LEFT`; store connection edges; resolve participant identity/role. Methods `supports`, `handle`, `edgeOf`, `record(virtualSessionId, edge)`, `applyJoin`, `applyLeave`, `applyIdentity`, `resolve(virtualSessionId, jaasUserId)`. | `JaasRoomBindingResolver`, `JaasParticipantConnectionService`, `JaasParticipantConnectionRepository`, `VirtualSessionRepository`, `ObjectMapper`. | Handler resolves binding, writes `event.virtualSessionId`, requires `sessionId`, `eventTs`, `data.participantId`, `data.participantJid`; missing pieces → `IGNORED`. Service runs `@Transactional(propagation = MANDATORY)`, locks virtual session with `findByIdForUpdate`, locks/creates connection by `(virtualSessionId, jaasSessionId, participantId, participantJid)`, keeps earliest join and earliest leave, rejects contradictory edges, fills identity once from the appointment's doctor/patient ids only (never from payload role/email/name). `participantJid`/`participantId` define connection row; `data.id` is only used for identity resolution. | `JaasParticipantConnectionTest` (13 tests, all passed), `JaasParticipantIdentityTest` (19 passed), `JaasAttendanceServiceTest` (26 passed), `JaasConnectionDurationServiceTest` (13 passed). E2E scenarios skipped. | `VERIFIED`: out-of-order timestamps and duplicate edges are handled by timestamp rules; identity is strict. **Gap:** handler returns `PROCESSED`/`IGNORED` and writes only connection/binding; it does **not** update `virtual_sessions.status`, `started_at`, or `ended_at` (PRD 4.3). |
| `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasAttendanceService.java` — `JaasAttendanceService`; `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/AttendanceReportService.java` — `AttendanceReportService` | Build attendance summaries and the API report. `summarise(Long virtualSessionId)`, `attendanceOf(...)`, `report(Long userId, Long appointmentId)`, `status(...)`, `participant(...)`, `percentage(...)`. | `JaasParticipantConnectionRepository`, `VirtualSessionRepository`, `AppointmentRepository`, `JaasWebhookProcessingStateService`, `JaasConnectionIntervals`. | Report authorized through `findByIdForParty`; rejects IN_PERSON with 422 `BIZ-010`; reads webhook state before connections; computes union of valid intervals per verified participant identity; reports first join, last leave, attended seconds, percentage rounded to 2 decimals, uncapped, null/`NOT_CALCULABLE` when schedule invalid; status `INCOMPLETE` for open/unsettled/unresolved/invalid cases, `COMPLETE` only when closed and settled. | `JaasAttendanceServiceTest` (26 passed), `AttendanceReportServiceTest` (29 passed), `AttendanceReportControllerTest` (9 passed). `AttendanceReportPostgresIntegrationTest` (20 skipped), `JaasAttendanceEndToEndAcceptanceTest` (13 skipped). | `VERIFIED` at unit/H2 level. PostgreSQL integration and E2E are `NOT VERIFIED` because skipped. Report reads status from `VirtualSession`, which is not updated by webhooks (gap above). |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/repository/AppointmentRepository.java` — `AppointmentRepository.findByIdForParty` | Scoped appointment read for authorization. | Spring Data JPA. | Query: `select a from Appointment a where a.id = :id and (a.patient.id = :userId or a.doctor.user.id = :userId)`, with entity graph for patient/doctor/doctor.user/specialty/slot. | Used by `SessionService` and `AttendanceReportService`; `SessionServiceTest.strangerGetsNoMeeting` (passed), controller auth tests (passed). | `VERIFIED`: a client-supplied appointment id alone does not authorize access; stranger gets `ResourceNotFoundException` (404). |

### 3.2 Direct verification of the 14 required backend questions

1. **How JaaS rooms are created** — `VERIFIED`. The backend does not call a JaaS REST API to create a room. `SessionService.session` calls `JaasRoomService.roomFor(appointment)`, which reuses an exact managed room from `availability_slots.meeting_url` or generates a new `hamyar-<32 hex>` name through `MeetingUrlGenerator`. JaaS creates the actual room when a participant joins with the signed token. Booking (`AppointmentService.finalizeConfirmation` and reschedule path) calls `sessionService.openIfVirtual`, which settles the room when JaaS is enabled (`AppointmentService.java` around lines 219/307).
2. **How room names are generated and persisted** — `VERIFIED`. `MeetingUrlGenerator.newRoom()` uses `UUID.randomUUID().toString().replace("-", "")` prefixed with `hamyar-` (128 random bits). `JaasRoomService.roomFor` saves `meetingUrlGenerator.url(room)` to `availability_slots.meeting_url` via `slotRepository.save(slot)`. The field is `VARCHAR(500)` and indexed by `ix_slots_meeting_url` (`V24__attendance_report_indexes.sql`). It is not a column of `virtual_sessions`.
3. **Whether doctor and patient receive the same room** — `VERIFIED` in code. Both call the same endpoint and `withMeeting` uses `appointment.getSlot()` and `roomService.roomFor(appointment)`; the room is derived from the appointment's slot, not from caller input. Unit tests assert each role's response with a mocked room (`SessionServiceTest.doctorGetsAModeratorToken`, `patientGetsAParticipantToken`); frontend tests use the same mocked room for both roles. No single real-database test with both parties was executed in this run (PG E2E skipped).
4. **How JWT tokens are generated** — `VERIFIED`. `JaasTokenIssuer.issue` builds a compact JWS with JJWT using the PKCS#8 RSA private key and `RS256`, with JSON header (`kid`, `typ=JWT`) and claims listed in question 5. Only the doctor gets `context.user.moderator` set to the string `"true"`; the patient has no moderator claim. Recording/transcription/livestreaming/outbound-call/sip-outbound-call features are JSON booleans `false`. Room is required non-blank. Tokens are returned in `SessionMeetingResponse` only to appointment parties.
5. **JWT signing algorithm and claims** — `VERIFIED`. `alg=RS256`; header `kid=<JAAS_API_KEY_ID>`, `typ=JWT`; body `iss=chat`, `aud=jitsi`, `sub=<App ID>`, `room=<managed room>`, `context.user.id=<Hamyar user id>`, `context.user.name=<display name>`, optional `context.user.moderator="true"`, `context.features.*=false`, `context.room.regex=false`, `iat`, `nbf`, `exp`. `JaasTokenIssuerTest` (16 tests) verifies header, claims, feature switches, moderator string, signature verification, and TTL behavior; all passed.
6. **Token expiration and participant roles** — `VERIFIED`. `expiresAt = min(now + jwtTtlSeconds, appointmentEnd + 600s)`; `nbf = now - 30s`; `jwtTtlSeconds` must be between 60 and 86400. `JaasTokenIssuerTest` names `defaultTtlIsCappedByTheVisitEnd`, `lifetimeFollowsTheConfiguration`, `lifetimeIsCappedByTheAppointmentEnd`, `exp follows ...`; all passed. Roles come from `appointment.getDoctor().getUser().getId().equals(userId)` in `SessionService.withMeeting`, not from request data. Frontend also rejects a token whose `expiresAt` is already past before initializing the SDK (`AppointmentDetailPage.handleJoinMeeting`).
7. **How unauthorized users are rejected** — `VERIFIED`. `SessionController.session` requires an authenticated principal; unauthenticated caller gets 401 `AUTH-002` (`SessionControllerTest.anonymousIsUnauthorized`, passed). `SessionService.session` uses `AppointmentRepository.findByIdForParty` so a valid appointment id without party ownership yields 404; `SessionServiceTest.strangerGetsNoMeeting` passed. Outside the 15-minute pre-start to `endAt` window returns 403 `AUTH-012`. Cancelled/completed/non-active appointments get 409 `BIZ-004`. Active virtual appointments with JaaS disabled get 503 `SRV-002` (in the uncommitted working tree). Frontend route `App.jsx` only renders `AppointmentDetailPage` for roles `PATIENT` and `DOCTOR`; the meeting button only appears for `PENDING`/`CONFIRMED` appointments in `AppointmentDetailPage.tsx`.
8. **Whether provider secrets remain backend-only** — `VERIFIED`. `JaasProperties.privateKey` and `webhookSecret` are only used by `JaasTokenIssuer` and `JaasSignatureVerifier`. `SessionMeetingResponse` exposes only `domain`, `appId`, `roomName`, `token`, `expiresAt`; `SessionInfoResponse` exposes `joinUrl` plus meeting. No API response contains the private key, API key id, or webhook secret. `.env` is ignored by `.gitignore`; `.env.example` has blank credential placeholders. One caveat: `.env` exists locally in the repository root (ignored, content not inspected/exposed here).
9. **How webhook signatures are verified** — `VERIFIED`. `JaasWebhookController.receive` first refuses with 503 if no secret, reads bounded body, calls `JaasSignatureVerifier.verify(header, rawBody)` before parsing JSON. Verifier expects `X-Jaas-Signature: t=<unix>,v1=<base64>`, validates timestamp freshness ±300s by default, computes `HMAC-SHA256(webhookSecret, t + "." + rawBody)`, compares using `MessageDigest.isEqual`, ignores non-`v1` schemes, rejects missing/malformed/expired/future/invalid base64. `JaasSignatureVerifierTest` (15 passed) and `JaasWebhookControllerTest` (11 passed) confirm.
10. **How duplicate events are handled** — `VERIFIED`. Unique constraint `uq_jaas_events_idempotency` on `jaas_webhook_events.idempotency_key`; `JaasWebhookIntakeService.store` checks existence and handles SQLState `23505`; duplicate delivery returns 200 without new work. `JaasWebhookControllerTest.duplicateDeliveryIsOk` passed; `JaasWebhookIntakeServiceTest` 3 passed. Processing claims are fenced by `claim_token`; `JaasWebhookProcessingTest.concurrentClaimsTakeOneRow` and `staleWorkerCannotFinishTheEvent` passed in H2. PostgreSQL transaction test (`JaasWebhookPostgresTransactionTest`) was skipped.
11. **How out-of-order events are handled** — `VERIFIED` in moving parts. The scheduler orders due ids by `eventTs asc, id asc` (`JaasWebhookEventRepository.findDueIds`); `JaasWebhookProcessingTest.dueEventsFollowTheEventTimestamp` passed. Connection edges use JaaS event timestamps: earliest join/leave is retained, a JOIN after a recorded LEAVE is rejected if its timestamp is later, a LEAVE before a recorded JOIN is rejected if its timestamp is earlier, and a first LEAVE only fills `left_at`. Binding is computed from current DB room state, so a delayed earlier event does not rely on delivery order. The full E2E scenario `deliveryOrderDoesNotChangeTheConnection` is in `JaasAttendanceEndToEndAcceptanceTest` and was skipped (no PG URL). No test verifies interaction of out-of-order events with virtual session state because webhooks do not change that state.
12. **How participant join/leave events are processed** — `VERIFIED`. `JaasParticipantConnectionHandler.supports` accepts `PARTICIPANT_JOINED` and `PARTICIPANT_LEFT`; it resolves the session with `JaasRoomBindingResolver`, sets `event.virtualSessionId`, parses `rawBody.data` for `participantId`, `participantJid`, `id`, `disconnectReason`, and calls `JaasParticipantConnectionService.record`. The service locks the virtual session row (`findByIdForUpdate`), locks/creates the connection row by identity, applies earliest join/leave, and fills `participantUserId`/`participantRole` once via `JaasParticipantIdentityResolver` (must equal appointment doctor or patient). `JaasParticipantConnectionTest` (13 passed) and `JaasParticipantIdentityTest` (19 passed) cover ordering, duplicates, unresolved identity, and role safety. It does **not** update `virtual_sessions`.
13. **Whether webhook processing is transactionally safe** — `VERIFIED` at code and H2 level. Intake insert is `REQUIRES_NEW`; claim is a conditional update in `REQUIRES_NEW`; processor runs `@Transactional(REQUIRES_NEW)`, locks event row `FOR UPDATE`, resolves handler, runs handler DB writes and status update in one transaction; handler exception rolls back the attempt; failure record is a separate `REQUIRES_NEW` transaction and only works with the claim token. `JaasWebhookProcessingTest` assertions passed in H2. PostgreSQL-specific transaction behavior (`JaasWebhookPostgresTransactionTest`, 7 tests) was skipped.
14. **Whether webhook retries can cause inconsistent state** — `VERIFIED` as safe in the normal retry path. Handlers are idempotent by design: intake duplicate returns existing row; room binding recomputes exact room; connection apply uses earliest timestamps and identity is filled once; status updates use claim token fence; attempt budget is 5 (configurable) with capped exponential backoff; stale claims are recovered/failed. No rollback leaves processed status without handler work because both are in the same processor transaction. Residual risk: a retry cannot fix a legacy room ambiguity or a canceled/rotated room by design; such events become `IGNORED` and stay unbound. No real PG retry/concurrency run in this audit.

---

## 4. Frontend architecture and implementation

### 4.1 Important files and behavior

| Path / component | Current behavior | Evidence / tests | Problems |
|---|---|---|---|
| `frontend/src/App.jsx` (route `appointment-detail`, lines ~567–575) | Renders `AppointmentDetailPage` only when `currentUser?.role` is `PATIENT` or `DOCTOR`; passes `appointmentId`, `role`, `onNavigate`. | `App.test.tsx` covers role routing generally; targeted run did not execute `App.test.tsx`. | No direct test in targeted run for doctor opening `/appointments/:id`; route logic inspected. |
| `frontend/src/features/doctor/DoctorDashboardPage.tsx` (line 188) and `frontend/src/features/patient/MySchedulePage.tsx` (line 73) / `PatientDashboardPage.tsx` (line 71) | Both doctor and patient can navigate to `appointment-detail` with the appointment id. | `VERIFIED` by grep. | None for routing itself. |
| `frontend/src/features/appointments/AppointmentDetailPage.tsx` (lines ~60–470 and session card ~630–700) | Loads appointment detail. For VIRTUAL appointments, it intentionally **does not** fetch `/session` on page load; it only fetches on clicking “ورود به جلسه” (`handleJoinMeeting`), to avoid fetching short-lived JWT early. Validates `info.sessionType === 'VIRTUAL'`, requires `meeting.domain/appId/roomName/token`, rejects expired `expiresAt`, stores `activeMeeting`; renders `JaasMeeting`; leave closes meeting by setting `activeMeeting` null. Handles `403 AUTH-012` as session-window notice, `409 BIZ-004` as state change, `503` as service not configured, missing meeting as clear error. `loadSession` skips VIRTUAL. | `AppointmentDetailPage.test.tsx`: 32 tests all passed, including “fetches session data on Join Meeting and shows a clear error instead of a raw link when meeting data is missing”, “joins a JaaS meeting with the fresh session token through the IFrame API”, “uses authenticated Jitsi entry for both doctor and patient with their own token”, “handles missing JaaS authentication data without opening the raw room URL”, “rejects an expired meeting token before initializing the IFrame API”, “shows a clear error when the meeting service is not configured”, “disposes the Jitsi instance and removes its listener when leaving the meeting”, “does not create duplicate session requests or Jitsi instances on repeated Join clicks”. | No mid-call connection failure/disconnect listener. On `readyToClose` from Jitsi, `onClose` clears `activeMeeting` (same as leave), so the user can click join again to obtain a fresh session; there is no explicit “reconnecting” state. The page does not auto-retry join after network loss. |
| `frontend/src/features/appointments/JaasMeeting.tsx` | Loads Jitsi SDK via `loadJitsiExternalApi(meeting.domain, meeting.appId)`; creates one `JitsiMeetExternalAPI(domain, { roomName: `${appId}/${roomName}`, parentNode, jwt: token, width, height, onload })`; registers `readyToClose` listener; shows loading overlay until `onload`; shows error overlay and retry button if loading/construction fails; removes listener and calls `dispose()` on unmount; leave button invokes `onClose`. | `JaasMeeting.test.tsx` 4 tests passed: one instance/no rerender duplicate, dispose/remove listener on unmount, `readyToClose` callback, init failure + retry. | No listeners for `connectionFailed`/`participantLeft`/network errors; no config for Jitsi reconnection/UI; only `readyToClose`. Depends on `appId`/`roomName` from server; correct `roomName` format for JaaS IFrame API is `appId/room` as used here. |
| `frontend/src/services/jitsiExternalApi.ts` | Builds script URL `https://<host>/<encoded appId>/external_api.js`; caches in-flight promise per URL; reuses `window.JitsiMeetExternalAPI` if already a function; removes script and clears cached promise on error. | No direct test file found; `JaasMeeting.test.tsx` mocks this module. | If a `JitsiMeetExternalAPI` global already exists from another tenant/domain, it is returned without checking which script/tenant it belongs to (`INFERRED` risk, low). Script loading/error behavior not directly unit tested. |
| `frontend/src/services/appointmentService.ts` | `getSessionInfo(id)` calls `GET /appointments/${id}/session`; `updateSessionLink` calls `PUT /appointments/${id}/session/link`; types `SessionMeetingInfo`/`SessionInfo` include `domain`, `appId`, `roomName`, `token`, `expiresAt`. | `appointmentService.test.ts` exists in repository; not executed in targeted run. `AppointmentDetailPage.test.tsx` asserts API call path. | No client update-link UI; correct for Phase 1/2 boundary. |

### 4.2 Can doctor and patient reliably enter the same appointment meeting?

`VERIFIED` at code and mocked-test level:

- Both roles use the same page and the same endpoint `GET /appointments/{id}/session`.
- The backend derives the room from `appointment.getSlot()` and returns the same `roomName`, `appId`, and `domain` to both parties; the token is caller-specific and doctor gets moderator.
- Frontend creates the IFrame with `roomName: `${appId}/${roomName}`` and the caller's token; it succeeds for both roles in mocked tests.
- `DoctorDashboardPage` and patient pages navigate both roles to the same `appointment-detail` route.

`NOT VERIFIED` for real JaaS: no browser E2E or live JaaS tenant was run. Actual audio/video communication, real JaaS acceptance/rejection of tokens, and behavior on a real network disconnect remain unverified. Reliability in the presence of a mid-meeting network drop is also currently not handled beyond the user manually leaving and rejoining.

---

## 5. Database structure

### 5.1 Where meeting information is stored

- `availability_slots.meeting_url VARCHAR(500)` stores the full room URL `https://<domain>/<appId>/hamyar-<32hex>` for virtual slots (`V1__baseline_schema.sql`; `MeetingUrlGenerator`; `JaasRoomService.roomFor`). `ix_slots_meeting_url` is a non-unique partial index (`V24__attendance_report_indexes.sql`).
- `appointments` references `availability_slots` by `(slot_id, doctor_id, start_at, end_at)` composite FK; it has `uq_appt_active_slot` unique index on `slot_id` for active `PENDING`/`CONFIRMED` appointments. `VirtualSession` is linked one-to-one to `Appointment` through `virtual_sessions.appointment_id` unique FK (`V1__baseline_schema.sql` line 459 onward). The trigger `tr_vsessions_require_virtual` (V1) prevents a virtual session for a non-VIRTUAL appointment.
- `virtual_sessions` columns on `main`: `id`, `appointment_id`, `started_at`, `ended_at`, `recording_url` (must remain NULL), `status` (`SCHEDULED`/`IN_PROGRESS`/`COMPLETED`/`CANCELLED`), `created_at`, `updated_at`. Constraints `ck_vsessions_status` and `ck_vsessions_times` enforce lifecycle timestamp rules; `uq_vsessions_appointment` enforces one session per appointment. `VirtualSession.java` maps these fields.
- Webhook/attendance tables: `jaas_webhook_events` (`V19`), claim/processing columns (`V20`), `virtual_session_id` binding with `ck_jaas_events_binding` (`V21`), `jaas_participant_connections` with unique connection identity (`V22`), identity columns with `ck_jaas_connections_identity_pair` (`V23`), and report indexes (`V24`).
- `V43__jaas_doctor_call_start.sql` (untracked in working tree; identical to feat branch) adds `virtual_sessions.call_started_at` and `virtual_sessions.call_started_by_user_id`, FK `fk_vsessions_call_started_by`, and checks `ck_vsessions_call_start_pair` and `ck_vsessions_call_start_status`. Current `VirtualSession.java` and `SessionService.java` on `main` do not use these columns. `VERIFIED`.
- **No migration is proposed by this audit.** The only schema action discussed is resolving the untracked V43/branch inconsistency; that is a repository/consistency decision, not a new Phase 1 schema design.

### 5.2 Answers to Part 4 questions

1. **Where meeting information is stored** — On `availability_slots.meeting_url`; not on `virtual_sessions`. Association to appointment/session is indirect via `appointments.slot_id` and `virtual_sessions.appointment_id`.
2. **Whether duplicate room assignments are possible** — Room generation is random 128-bit, so accidental duplicate generated names are practically negligible. `availability_slots.meeting_url` is deliberately **not unique** (`V24` comment: older installations can hold duplicate hand-typed links). `JaasRoomBindingResolver` treats more than one session with the same URL as ambiguous and binds nothing (`findBindableIdsByMeetingUrl` returns a list; `candidates.size() == 1` is required). Concurrent first-time rotation in `JaasRoomService.roomFor` can create a race between two callers (not two persisted rooms at once, but a token can mismatch the last saved room) — see High defect H-1. `VERIFIED`/`INFERRED`.
3. **Whether session records are correctly associated with appointments** — `VERIFIED` by schema: `virtual_sessions.appointment_id` is `NOT NULL`, unique, FK `ON DELETE RESTRICT`, and a trigger enforces VIRTUAL appointment; `SessionService.openIfVirtual` creates one `VirtualSession` per virtual appointment and is called from booking confirmation (`AppointmentService.finalizeConfirmation`, line ~219) and reschedule (`AppointmentService` line ~307). No duplicate session row possible for one appointment because of the unique constraint.
4. **Whether existing fields support Phase 1 requirements** — `VERIFIED` with caveats. Existing fields support lifecycle status/timestamps, room link via slot, and attendance tables. There is no room/provider/meeting URL column on `VirtualSession`; the room is associated through the appointment's slot. Whether that indirect association satisfies PRD wording “associate every room with the correct appointment and virtual session” is a design interpretation; functionally, `JaasRoomBindingResolver` resolves room → session by exact slot URL. Provider metadata fields (`provider`, `provider_status`, etc.) are later-phase/future data-model items and are not counted as Phase 1 defects here.
5. **Whether any database issue currently affects JaaS** — `VERIFIED` risks: (a) untracked `V43` is present in the working tree while `main` tracks 43 migrations and `V44`; feature branch `feat/jaas-01-doctor-call-start` deletes `V44` and adds `V43`; merging it as-is is inconsistent with already-applied `V44` history. (b) `V43` columns are unmapped by current entity/code (schema/code drift). (c) `ix_slots_meeting_url` is non-unique by design, so duplicate URLs can arise from legacy/doctor data and cause events to be ignored rather than misbound. No runtime JaaS failure caused by these was observed in the executed H2 tests; production PostgreSQL behavior was not executed.

---

## 6. Test inventory and execution results

### 6.1 Commands executed and actual results

| Command | Exit code | Actual result |
|---|---|---|
| `cd backend && ./mvnw -q test -Dtest='ir.ArkByte.hamyar.video.*Test,SessionControllerTest,SessionServiceTest,AttendanceReportControllerTest,AttendanceReportServiceTest,AppointmentServiceTest,PaymentServiceTest'` | **1** | Fresh surefire reports: 21 report classes, **342 tests, 0 failures, 1 error, 40 skipped**. The error is `ir.ArkByte.hamyar.service.SessionServiceTest.readingInsideTheWindowStartsTheSession` (`SessionServiceTest.java:250`) with `IntegrationUnavailableException: سرویس جلسه ویدیویی (JaaS) پیکربندی نشده است` thrown at `SessionService.java:103`. All other 20 selected report classes had 0 failures/errors; the 40 skipped are the PostgreSQL-gated tests. |
| `cd frontend && npm test -- --run src/features/appointments/JaasMeeting.test.tsx src/features/appointments/AppointmentDetailPage.test.tsx src/features/appointments/DoctorBookingPage.test.tsx` | **0** | 3 test files passed, **53 tests passed** (`JaasMeeting.test.tsx` 4, `AppointmentDetailPage.test.tsx` 32, `DoctorBookingPage.test.tsx` 17); duration 37.19s. |
| `cd frontend && npm run type-check` | **0** | `tsc --noEmit` produced no errors. |

Notes on the backend run: `backend/target/surefire-reports` contained older XML reports from previous feature-branch builds (for example `JaasRoomSettlementConcurrencyTest`, which is not in the current working tree). Those stale reports were excluded; the counts above were parsed only from fresh reports produced by this run (21 XML files, modification time after 23:53). The 40 skipped tests are:

- `AttendanceReportPostgresIntegrationTest`: 20 skipped
- `JaasAttendanceEndToEndAcceptanceTest`: 13 skipped
- `JaasWebhookPostgresTransactionTest`: 7 skipped

Reason: `HAMYAR_PG_TEST_URL` is unset (`HAMYAR_PG_TEST_URL=<unset>`), and these classes use `@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")` (or equivalent). A PostgreSQL container `hamyar-hibernate-db-1` exists in Docker, but it exposes only container port 5432 with no host port mapping shown in `docker ps`, and the tests need an explicit `HAMYAR_PG_TEST_URL`; the audit did not modify the DB or environment to run them. `AuthLifecycleIntegrationTest`/other stale reports were not part of the selected run and are not counted.

### 6.2 Video/JaaS test files in the current working tree

All 15 files under `backend/src/test/java/ir/ArkByte/hamyar/video/` (fresh run outcome):

| Test file | @Test count | Type / infrastructure | Fresh result | What it verifies / gaps |
|---|---:|---|---|---|
| `JaasTokenIssuerTest.java` | 16 | Unit (JJWT/TestJaasKeys in-memory RSA; no DB) | 16 passed | RS256 header/kid/typ, claims, moderator string, features off, TTL/exp/nbf caps, signature verification, key parsing, disabled/missing/malformed key, blank room. No live JaaS acceptance. |
| `JaasSignatureVerifierTest.java` | 15 | Unit (HMAC, fixed clock) | 15 passed | Correct/incorrect secret, tampered body, missing/malformed header, no v1 downgrade, timestamp window past/future/edge, invalid base64, multiple v1, constant-time behavior. |
| `JaasRoomServiceTest.java` | 7 | Unit (`@ExtendWith(MockitoExtension.class)`; mocked repository) | 7 passed | URL format `https://8x8.vc/{APP_ID}/{ROOM}`, legacy/foreign/manual link rotation, stable room for same appointment, distinct rooms for two appointments, room shape/no personal data, managed room reuse. **No DB persistence or concurrency test.** |
| `JaasWebhookIntakeServiceTest.java` | 3 | `@DataJpaTest` (H2) | 3 passed | Stores event, duplicate key behavior; not PostgreSQL transaction behavior. |
| `JaasWebhookProcessingTest.java` | 9 | `@DataJpaTest` (H2) | 9 passed | Claim/process once, concurrent claims one winner, failed attempt reschedule, attempt bound/FAILED, abandoned claim recovery, unknown event ignored, due ordering by event timestamp, stale worker cannot finish. |
| `JaasWebhookProcessingSchedulerTest.java` | 5 | Unit (Mockito) | 5 passed | Scheduler delegation/failure handling (no DB). |
| `JaasWebhookProcessingStateServiceTest.java` | 11 | `@DataJpaTest` (H2) | 11 passed | Webhook state counts/scoping for report. |
| `JaasRoomBindingHandlerTest.java` | 13 | `@DataJpaTest` (H2) | 13 passed | Room binding exact match, tenant/fqn validation, ambiguity/cancelled handling, room lifecycle event processing. |
| `JaasParticipantIdentityTest.java` | 19 | `@DataJpaTest` (H2) | 19 passed | `data.id` comparison with appointment doctor/patient, invalid/fake ids, same account ambiguity, role safety. |
| `JaasParticipantConnectionTest.java` | 13 | `@DataJpaTest` (H2) | 13 passed | Join/leave edges, earliest timestamps, contradictory edges, duplicate, identity fill-once, session locking behavior in H2. Note: actual @Test count from fresh report is 13 (source grep showed 14 lines including a non-@Test annotation context). |
| `JaasConnectionDurationServiceTest.java` | 13 | `@DataJpaTest` (H2) | 13 passed | Interval union/duration calculations. |
| `JaasAttendanceServiceTest.java` | 26 | `@DataJpaTest` (H2) | 26 passed | Attendance summaries, role/identity filtering, unresolved/invalid/open counts. |
| `AttendanceReportPostgresIntegrationTest.java` | 20 | `@DataJpaTest` + PostgreSQL, gated by `HAMYAR_PG_TEST_URL` | 20 **skipped** | Real PostgreSQL report queries/index/concurrency. `NOT VERIFIED`. |
| `JaasWebhookPostgresTransactionTest.java` | 7 | `@DataJpaTest` + PostgreSQL, gated by `HAMYAR_PG_TEST_URL` | 7 **skipped** | Real PostgreSQL transaction/claim behavior. `NOT VERIFIED`. |
| `JaasAttendanceEndToEndAcceptanceTest.java` | 13 | `@SpringBootTest` + `MockMvc` + PostgreSQL/Flyway `V1`–`V24` + real security chain, gated by `HAMYAR_PG_TEST_URL` | 13 **skipped** | Full signed webhook → attendance report, duplicate no-op, out-of-order leave/join, open connection, unknown participant, ambiguous identity, queue states incomplete, webhook status contract, tenant/room/fqn rejection, ambiguous room, report authorization, cancellation/reschedule room behavior, Flyway/Hibernate V24 index checks. This is the closest existing backend E2E test; it was not executed. |

### 6.3 Other relevant backend tests

| Test file | @Test / fresh result | Type | What it covers |
|---|---|---|---|
| `controller/SessionControllerTest.java` | 7 passed | `@WebMvcTest(SessionController)` | Doctor/patient meeting block, anonymous 401, 503 unconfigured JaaS, 403 window, `PUT` 422 BIZ-010, doctor-only update-link. |
| `controller/AttendanceReportControllerTest.java` | 9 passed | `@WebMvcTest(SessionController)` | Attendance report HTTP/authorization contract. |
| `controller/JaasWebhookControllerTest.java` | 11 passed | `@WebMvcTest(JaasWebhookController)` | Signed delivery accepted without CSRF/session; invalid/missing signature; unconfigured secret; malformed/missing key/body; 415; >100KB 413; duplicate 200; CSRF still enforced elsewhere; auth still enforced elsewhere. |
| `service/SessionServiceTest.java` | 17 run: **1 error**, 16 passed | Unit (Mockito) | Doctor moderator, patient non-moderator, stranger, cancelled, window early/late, IN_PERSON, disabled JaaS 503, updateLink refused, first-read promotion, booking room settlement, token not before window, cancel/complete timestamps, IN_PERSON no session. **Failing test: `readingInsideTheWindowStartsTheSession`**. |
| `service/AttendanceReportServiceTest.java` | 29 passed | `@DataJpaTest` (H2) | Report calculation/status/access and webhook state interaction. |
| `service/AppointmentServiceTest.java` | 49 passed | Unit/Mockito | Booking/payment hold, cancellation, reschedule, room rotation and appointment regression. |
| `service/PaymentServiceTest.java` | 41 passed | Unit/Mockito | Payment/refund regression. |

Frontend test files relevant to this phase:

| File | Result | Type | Coverage / gaps |
|---|---|---|---|
| `frontend/src/features/appointments/JaasMeeting.test.tsx` | 4 passed | Vitest + Testing Library, mocked `loadJitsiExternalApi` | IFrame creation, no duplicate on rerender, dispose/remove listener, `readyToClose`, init failure + retry. No mid-call disconnect/reconnect test. |
| `frontend/src/features/appointments/AppointmentDetailPage.test.tsx` | 32 passed | Vitest + Testing Library, mocked API and Jitsi | Payment/booking/session loading, join on click only, doctor/patient tokens, missing auth data, expired token, 503 message, leave/dispose, duplicate join clicks, existing appointment details/regression. Uses mocked API and mocked Jitsi. |
| `frontend/src/features/appointments/DoctorBookingPage.test.tsx` | 17 passed | Vitest + Testing Library, mocked API | Booking/payment preview/conflict/regression flow. |
| `frontend/src/services/jitsiExternalApi.ts` | No direct test found | — | Script URL/loading/error/shared promise not directly tested. |
| `frontend/src/App.test.tsx` | Not executed in targeted run | Vitest | General role routing; includes patient route tests; doctor `/appointments/:id` direct route not specifically re-run. |

Other tests exist in the repository (134 `*Test*.java` backend files and 39 frontend test files total); they were not all run in this audit. The audit ran only the targeted set listed in section 6.1.

### 6.4 PRD 4.5 required scenarios — test status

| PRD scenario | Status | Evidence / missing |
|---|---|---|
| Doctor successfully joins a meeting | `IMPLEMENTED BUT NOT ADEQUATELY TESTED` | Backend unit (`SessionServiceTest.doctorGetsAModeratorToken`, passed) and frontend mocked tests (`AppointmentDetailPage.test.tsx`, `JaasMeeting.test.tsx`, passed). No live JaaS/browser join; PG E2E skipped. |
| Patient successfully joins the same meeting | `IMPLEMENTED BUT NOT ADEQUATELY TESTED` | Both roles tested with same mocked room/token flow; no real two-party/browser join; PG E2E skipped. |
| Both participants can communicate | `NOT VERIFIED` | No audio/video or live JaaS test exists or was run. |
| Unauthorized users cannot join | `IMPLEMENTED BUT NOT ADEQUATELY TESTED` | Stranger 404 (`SessionServiceTest.strangerGetsNoMeeting`, passed), anonymous 401 (`SessionControllerTest`, passed), window/active-state checks passed; JaaS-side rejection of a stolen/forged/expired token not live-tested. |
| Expired JWT tokens are rejected | `IMPLEMENTED BUT NOT ADEQUATELY TESTED` | Token `exp` cap tests passed (`JaasTokenIssuerTest`); frontend rejects expired `expiresAt` before SDK init (`AppointmentDetailPage.test.tsx`, passed). Actual JaaS rejection of an expired token was not tested live. |
| Duplicate requests do not create inconsistent rooms | `PARTIALLY IMPLEMENTED` | Duplicate webhook delivery/claims are tested; duplicate **join/room** requests have no concurrency test in the current tree, and `JaasRoomService.roomFor` has a rotation race. Feature branch has `JaasRoomSettlementConcurrencyTest` (not merged, not in current tree). |
| Webhook events update the session correctly | `PARTIALLY IMPLEMENTED` | Connections and event binding are updated and H2 tests pass; `virtual_sessions` state is not updated by webhook join/leave. Full E2E test skipped. |
| Participant disconnection is handled correctly | `PARTIALLY IMPLEMENTED` | Backend stores LEAVE edges, disconnect reason, and attendance durations (H2 tests passed); frontend has leave button/dispose but no mid-call connection-drop handling/reconnection; no live test. |

---

## 7. Phase 1 PRD compliance matrix

Statuses use exactly one of the PRD audit statuses requested. “Verified” below means verified by executed tests and/or direct inspection of current files; it does not mean live JaaS was exercised.

| # | Phase 1 requirement | Status | Evidence and what is missing |
|---:|---|---|---|
| 1 | JaaS room management | **PARTIALLY IMPLEMENTED** | `SessionService.session` → `JaasRoomService.roomFor`; `MeetingUrlGenerator.newRoom`; room persisted on `availability_slots.meeting_url`. Missing: explicit JaaS room creation/check (backend relies on JaaS lazy room creation), concurrency-safe first room settlement (`roomFor` has no lock; H-1), and live JaaS verification. `JaasRoomServiceTest` 7 unit tests pass; no DB concurrency test in current tree. |
| 2 | Room persistence | **IMPLEMENTED BUT NOT ADEQUATELY TESTED** | Persisted by `JaasRoomService.roomFor` via `AvailabilitySlotRepository.save`; indexed by `ix_slots_meeting_url` (V24). `JaasRoomServiceTest` is Mockito (mocked repository), not database persistence; PostgreSQL tests skipped. Also room is on the slot, not `VirtualSession`. |
| 3 | Shared room for doctor and patient | **IMPLEMENTED BUT NOT ADEQUATELY TESTED** | Both parties call the same `SessionService.session` and derive room from `appointment.getSlot()`; `SessionServiceTest` tests each role with a mocked room; frontend tests use one mocked room for both roles. No real two-caller persisted-room test or live JaaS session was executed. |
| 4 | JWT signing and claims | **IMPLEMENTED AND VERIFIED** | `JaasTokenIssuer` RS256/kid/typ/iss/aud/sub/room/context/features; `JaasTokenIssuerTest` 16 passed. Live JaaS acceptance is outside the executed tests (`NOT VERIFIED` live). |
| 5 | Token expiration | **IMPLEMENTED AND VERIFIED** | `expiresAt` caps at appointment end + 600s; nbf 30s skew; TTL bounds; `JaasTokenIssuerTest` TTL/exp/nbf tests passed; frontend expiry guard test passed. JaaS-side rejection of expired token not live-tested. |
| 6 | Participant authorization | **IMPLEMENTED AND VERIFIED** | `AppointmentRepository.findByIdForParty` query scopes to patient id or doctor.user id; `SessionServiceTest` stranger/cancelled/window tests passed; `SessionControllerTest` anonymous 401 passed; `SessionWindowException` gives 403; frontend route role-gated (`App.jsx`). Live JaaS room access enforcement not tested. |
| 7 | Webhook authenticity | **IMPLEMENTED AND VERIFIED** | `JaasWebhookController` verifies raw body before parse; `JaasSignatureVerifier` HMAC-SHA256 t+v1, constant-time compare, 300s window, only v1; `JaasSignatureVerifierTest` 15 passed, `JaasWebhookControllerTest` 11 passed. |
| 8 | Webhook idempotency | **IMPLEMENTED AND VERIFIED** | `uq_jaas_events_idempotency`; `JaasWebhookIntakeService.store` check + SQLState 23505 catch; duplicate returns 200; `JaasWebhookIntakeServiceTest` 3 passed, controller duplicate test passed, H2 claim concurrency test passed. PostgreSQL transaction test skipped (`NOT VERIFIED` at PG level). |
| 9 | Out-of-order event handling | **IMPLEMENTED BUT NOT ADEQUATELY TESTED** | `findDueIds` orders by `eventTs`; connection join/leave uses earliest timestamp rules; H2 `JaasParticipantConnectionTest` 13 and `JaasWebhookProcessingTest` 9 passed; full E2E out-of-order test is in `JaasAttendanceEndToEndAcceptanceTest` and was skipped (13 skipped). |
| 10 | Participant join/leave processing | **PARTIALLY IMPLEMENTED** | `JaasParticipantConnectionHandler` + `JaasParticipantConnectionService` store connections, disconnect reason, bind event, resolve identity; tests pass in H2. Missing: PRD 4.3 “Update virtual session states” — no `virtual_sessions` status/timestamp update from join/leave; E2E skipped. |
| 11 | Attendance reporting | **IMPLEMENTED BUT NOT ADEQUATELY TESTED** | `AttendanceReportService` + `JaasAttendanceService` + controller; authorization via party query; `JaasAttendanceServiceTest` 26, `AttendanceReportServiceTest` 29, `AttendanceReportControllerTest` 9 passed. `AttendanceReportPostgresIntegrationTest` 20 skipped and E2E 13 skipped; report relies on session status not updated by webhooks. |
| 12 | Frontend doctor flow | **IMPLEMENTED BUT NOT ADEQUATELY TESTED** | `App.jsx` allows DOCTOR; `DoctorDashboardPage.tsx:188` navigates to `appointment-detail`; `AppointmentDetailPage`/`JaasMeeting` join flow; 53 targeted frontend tests + type-check passed. No browser E2E/live JaaS; no mid-call disconnect handling. |
| 13 | Frontend patient flow | **IMPLEMENTED BUT NOT ADEQUATELY TESTED** | `MySchedulePage.tsx:73` and `PatientDashboardPage.tsx:71` navigate to `appointment-detail`; patient role covered in AppointmentDetailPage tests; same missing live/E2E and disconnect behavior. |
| 14 | Error and loading handling | **PARTIALLY IMPLEMENTED** | Loading overlay, init failure/retry, blank/expired token guard, 503/403/409 notices, missing-auth-data guard, leave/dispose, tests passed. Missing mid-call `connectionFailed`/network-loss handling/reconnection; no test for mid-call failure. |
| 15 | Appointment regression safety | **IMPLEMENTED AND VERIFIED** | `AppointmentServiceTest` 49 passed; `AppointmentDetailPage.test.tsx` 32 and `DoctorBookingPage.test.tsx` 17 passed; `AppointmentControllerTest` not in this run (stale report only), PostgreSQL appointment tests not run. Scope: targeted regression suites, not full suite. |
| 16 | Payment regression safety | **IMPLEMENTED AND VERIFIED** | `PaymentServiceTest` 41 passed; wallet/payment tests within `AppointmentDetailPage.test.tsx` passed; PostgreSQL payment integration tests not run. Scope: targeted suites, not full suite. |
| 17 | Backend regression tests | **DEFECTIVE** | Executed command exited **1** with `Tests run: 342, Failures: 0, Errors: 1, Skipped: 40`; `SessionServiceTest.readingInsideTheWindowStartsTheSession` fails at `SessionServiceTest.java:250` because `SessionService.java:103` throws `IntegrationUnavailableException` when JaaS is disabled. The working tree's own JaaS/session tests are red. |
| 18 | Frontend regression tests | **IMPLEMENTED AND VERIFIED** | Executed frontend command exited **0** with 3 files / 53 tests passed; `npm run type-check` exited 0. Scope: 3 appointment test files, not all 39 frontend test files. |

---

## 8. Actual defects and risks

### A. Actual Phase 1 JaaS defects / repository defects

| ID | Priority | Path / location | Technical explanation | Reproduction / impact | Existing coverage | Recommended minimal correction |
|---|---|---|---|---|---|---|
| A-1 | **Critical** | `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java:103` (uncommitted change); `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java:250` | Uncommitted `session()` now throws `IntegrationUnavailableException` (`503 SRV-002`) when JaaS is disabled, before `startIfScheduled`; existing test `readingInsideTheWindowStartsTheSession` constructs disabled `JaasProperties` and expects a successful response/session promotion. | Executed command in section 6.1: exit 1; test error `IntegrationUnavailableException` at `SessionService.java:103`. Impact: current working tree’s relevant backend suite fails; Phase 1 cannot be accepted. | Test exists and fails; other 16 tests in that class pass. | Decide the intended disabled-JaaS contract and keep it consistent: either update the test to enable JaaS for the session-promotion scenario (and add an explicit disabled-JaaS test for the window order), or revert the production behavior change; then commit the production/test change together. |
| A-2 | **High** | `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasRoomService.java` `roomFor`; called from `SessionService.session` and `SessionService.openIfVirtual` | `roomFor` reads `slot.getMeetingUrl()`, if not a managed room generates a new room and saves the slot. No row lock, version check, or compare-and-set exists in the method; `SessionService.session` is transactional but does not lock the slot. | Two concurrent `GET /appointments/{id}/session` requests for an appointment whose slot has a blank/legacy/doctor-typed link can both generate different rooms; the last save wins; one response’s token names a room that is not persisted/current. Impact: doctor/patient can receive different room names or a stale token (`INFERRED` from code; no current-tree reproduction test). | `JaasRoomServiceTest` 7 unit tests cover stability sequentially only; no concurrency test in current tree. Feature branch commit `4ad5133` adds `JaasRoomSettlementConcurrencyTest` and hardening, but not merged. | Add concurrency-safe room settlement (for example, lock the slot row or make settlement an atomic/shared operation inside the booking/join transaction) and add a two-caller/DB concurrency test; merge only after branch reconciliation. |
| A-3 | **High** | `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasParticipantConnectionHandler.java` (`handle`); `JaasParticipantConnectionService.java` (`record`) | Handler and service store `jaas_participant_connections` and `jaas_webhook_events.virtual_session_id`, but never modify `VirtualSession.status`, `startedAt`, or `endedAt`. PRD 4.3 explicitly requires “Update virtual session states.” | A virtual session remains `SCHEDULED` unless a party calls `GET /session` or the appointment is completed/cancelled; join/leave webhooks alone do not transition state. Attendance report’s `status()` treats an unclosed session as `INCOMPLETE`, so a completed meeting may remain incomplete if no appointment completion/read flow occurs (`INFERRED`). | H2 tests verify connections; no test asserts session state change from webhook; E2E skipped. | Implement safe, idempotent session state transition on join/leave based on event timestamps (respecting `ck_vsessions_times`) or explicitly reconcile the PRD requirement with the existing lifecycle design; add a webhook→session-state test. |
| A-4 | **High** | `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql` (untracked); `feat/jaas-01-doctor-call-start`; `backend/src/main/resources/db/migration/V44__review_moderation_status.sql` | Working tree has untracked V43 identical to feature branch, but main has no call-start entity fields/endpoints; main tracks 43 migrations and V44, while feature branch deletes V44 and adds V43. | Any build/merge from this mixed state risks applying an unused migration, failing Flyway/history expectations, or conflicting with V44 on merge. `Progress.md` currently describes V43/doctor call start as if part of current state. | No test covers branch/migration reconciliation. Existing production config uses `spring.jpa.hibernate.ddl-auto=validate` (`application.properties` line ~19); tests use H2 `create-drop`. | Decide whether `feat/jaas-01-doctor-call-start` is part of Phase 1; reconcile branches (merge/rebase or remove leftover V43) before further work; do not commit the mixed V43 alone. No new migration is proposed by this audit. |
| A-5 | **Medium** | `frontend/src/features/appointments/JaasMeeting.tsx` (`useEffect`, only `readyToClose` listener); `AppointmentDetailPage.tsx` (`handleJoinMeeting`, `handleCloseMeeting`) | Frontend handles initial script/API initialization failure and retry, and explicit leave/dispose, but registers no `connectionFailed`/disconnect event or reconnection/rejoin state. If the network drops mid-call, the user only sees the Jitsi iframe state (or can press leave and rejoin manually); no clear error/retry/reconnect path from Hamyar. | PRD 4.4 requires handling connection and failure states and leaving/rejoining. Current coverage only proves init failure/retry and leave; mid-call disconnect is untested and unhandled (`VERIFIED` by code inspection). | `JaasMeeting.test.tsx` (4 passed) and `AppointmentDetailPage.test.tsx` (32 passed) cover init failure and leave, not mid-call connection loss. | Add a minimal listener for Jitsi connection failure/disconnect with a clear Persian message and a rejoin action that re-fetches `/session` (no rewrite needed); add a unit test. |
| A-6 | **Low** | `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` `session` | The time-window check runs before `jaasProperties.isEnabled()` check. With JaaS disabled, an early request returns `403 AUTH-012` (window) rather than `503 SRV-002` (service not configured); a request inside the window returns 503. | API error precedence is inconsistent for disabled JaaS; reproduction requires disabled JaaS + request before the 15-minute window (`VERIFIED` from control flow). | Existing tests check inside-window disabled JaaS (503 in modified test) and early window separately; no combined disabled+early test. | Check JaaS-enabled readiness before or consistently with window checks, or document/assert the precedence; add a combined test. |
| A-7 | **Low** | `frontend/src/services/jitsiExternalApi.ts` `loadJitsiExternalApi` | Reuses any existing `window.JitsiMeetExternalAPI` function without checking that it matches the requested domain/appId script URL. | If another Jitsi tenant script is already loaded on the page, Hamyar may use the wrong SDK instance; low likelihood in this SPA (`VERIFIED` from code; impact `INFERRED`). | No direct test for this module. | Track loaded script tenant or always validate/load the requested URL; add unit tests for script loader. |
| A-8 | **Low** | Repository root `tatus -sbgit status -sbgit status -sb` | Tracked file committed in `22acc75` containing captured terminal output; repository hygiene problem, not a JaaS runtime defect. | Appears in clean checkouts; confuses repository inspection. | Not covered by tests. | Remove from version control in a separate repository cleanup after approval; not done in this audit. |

### B. Missing test coverage

| ID | Priority | Missing coverage | Why it matters | Recommended test |
|---|---|---|---|---|
| B-1 | **High** | PostgreSQL-gated tests not executed: `AttendanceReportPostgresIntegrationTest` (20), `JaasAttendanceEndToEndAcceptanceTest` (13), `JaasWebhookPostgresTransactionTest` (7) | PostgreSQL is the production database; real Flyway V1–V44 execution, unique/claim constraints, transactional rollback, and report indexes were not verified in this audit. | Set `HAMYAR_PG_TEST_URL` to a disposable PostgreSQL 16 database and run the three classes; do not use production data. |
| B-2 | **High** | No live JaaS/browser E2E for doctor+patient join, communication, real token expiry rejection, unauthorized access to existing rooms | Mocked Jitsi tests cannot prove real JaaS accepts the token/claims or that both parties communicate. | Run a controlled staging/manual or browser E2E with a test JaaS tenant and two sessions (doctor/patient), plus negative token/role checks. |
| B-3 | **High** | No current-tree test for concurrent room settlement / duplicate join creating inconsistent rooms | A-2 concurrency gap is untested in `main`; feature branch test is unmerged. | Add a DB/transaction concurrency test with two simultaneous `/session` calls and assert one persisted room/two matching tokens. |
| B-4 | **Medium** | No test that webhook join/leave updates `virtual_sessions` state | A-3 requirement gap would be caught by such a test. | Add H2/PostgreSQL webhook→session state test once behavior is defined. |
| B-5 | **Medium** | No direct test for `jitsiExternalApi.ts`; no frontend mid-call failure/reconnect test | Script loading/error caching and connection-loss UI are unverified; A-5/A-7 severity depends on it. | Add Vitest tests for script URL/loading/error/shared promise, and for a Jitsi `connectionFailed`/disconnect listener with rejoin. |
| B-6 | **Medium** | No full-suite regression run in this audit (only targeted backend 342 tests and 3 frontend files) | Full backend and frontend regressions could hide other failures; repository states not all suites are green. | Run `cd backend && ./mvnw test` and `cd frontend && npm test` in a clean environment after resolving A-1/A-4; report exit codes. |
| B-7 | **Low** | Frontend tests mock `loadJitsiExternalApi` and `JitsiMeetExternalAPI`; no direct App route test for doctor `/appointments/:id` in targeted run | Role routing mostly verified by code inspection; not all route guards rerun. | Extend `App.test.tsx` with doctor/patient `appointment-detail` route tests. |

### C. Future architectural requirements (not Phase 1 defects)

The following are required by later PRD phases and are **not** missing Phase 1 implementation items:

- Phase 2: Shared Fallback Link (`FALLBACK_LINK`), fallback URL generation/expiry/access rules, frontend fallback display/open action.
- Phase 3: Self-hosted Jitsi integration (`SELF_HOSTED_JITSI`), Jitsi JWT authentication for local deployment, health checks, local Docker Compose verification; `infra/jitsi/` exists but is outside this Phase 1 audit.
- Phase 4: `VideoProvider` abstraction, provider enum/status (`AVAILABLE`/`DEGRADED`/`UNAVAILABLE`/`UNKNOWN`), centralized `ProviderSelectionService`, health monitoring, priority `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK`, automatic failover, `reconnect` endpoints, active-session failure handling, provider metadata fields (`provider`, `provider_status`, `fallback_reason`, `failover_count`) and concurrency/failover bound rules.

Do not classify these as Phase 1 defects.

---

## 9. Missing test coverage summary

- **Backend executed:** targeted 342 tests; 1 error, 40 skipped. The error is a real JaaS/session test regression in the current working tree. 20 `@DataJpaTest` + `@SpringBootTest` PostgreSQL-gated tests are skipped for the entire video module; real Postgres behavior is unverified.
- **Frontend executed:** 3 appointment test files, 53 tests passed; type-check passed. All Jitsi interactions are mocked; no live browser/JaaS test exists.
- **Coverage gaps relative to PRD 4.5:** live doctor join, live patient join/same room, audio/video communication, real expired-token rejection, real unauthorized room denial, duplicate join/room concurrency, webhook-driven session state update, mid-call disconnect/reconnect.
- **Regression scope:** appointment (`AppointmentServiceTest`, `AppointmentDetailPage.test.tsx`, `DoctorBookingPage.test.tsx`) and payment unit/frontend tests passed in the selected run. Full backend/frontend suites and PostgreSQL appointment/payment integration tests were not run.
- **Infrastructure reason for skips:** `HAMYAR_PG_TEST_URL` is unset; frontend test environment and backend test config use H2/mocks and no real JaaS credentials/browser automation.

---

## 10. Recommended Phase 1 implementation stages

Minimal, ordered stages; no Phase 2+ work:

1. **Stage 1A — Restore a clean, green working tree (highest priority).** Resolve the uncommitted JaaS behavior change in `SessionService` and make `SessionServiceTest` consistent; decide whether `dcc1c2e`/`4ad5133` belong to Phase 1 and reconcile `feat/jaas-01-doctor-call-start` vs `main`; remove or commit the untracked V43 with its matching code only when the branch decision is settled. Do not push/merge without explicit authorization. Re-run the exact backend command in section 11.1.
2. **Stage 1B — Fix room-settlement concurrency.** Make `JaasRoomService.roomFor`/join path concurrency-safe and add a two-caller concurrency test that runs on PostgreSQL (or a transactionally accurate test). Keep room URL/persistence on the slot unless a separate explicit requirement changes it.
3. **Stage 1C — Close webhook session-state requirement.** Either implement idempotent `virtual_sessions` state transitions for participant join/leave (respecting `ck_vsessions_times` and appointment lifecycle) or document a reviewed decision that session state is driven only by existing appointment/session flows; add tests.
4. **Stage 1D — Frontend connection failure/rejoin behavior.** Add minimal handling for Jitsi connection failure/disconnect with a clear message and rejoin that re-fetches `/appointments/{id}/session`; test script loader and connection failure in Vitest.
5. **Stage 1E — Execute database and E2E verification.** Run PostgreSQL-gated video suites against a disposable PostgreSQL 16 database, then run a controlled live-JaaS two-session manual/E2E check (doctor and patient join the same appointment, token expiry rejection, unauthorized attempt). Record commands, exit codes, and results.
6. **Stage 1F — Full regression and documentation sync.** Run full backend/frontend suites; update `Progress.md`, `Architecture.md`, and architecture docs so they match committed code (including the PRD presence and the actual migration/branch state).

No new provider abstraction, provider selection, fallback link, self-hosted Jitsi backend integration, or failover work is part of these stages.

---

## 11. Exact regression test commands

### 11.1 Executed in this audit

```bash
# Backend relevant tests (exit 1: 342 tests, 1 error, 40 skipped)
cd backend && ./mvnw -q test -Dtest='ir.ArkByte.hamyar.video.*Test,SessionControllerTest,SessionServiceTest,AttendanceReportControllerTest,AttendanceReportServiceTest,AppointmentServiceTest,PaymentServiceTest'

# Frontend relevant tests (exit 0: 3 files, 53 tests passed)
cd frontend && npm test -- --run src/features/appointments/JaasMeeting.test.tsx src/features/appointments/AppointmentDetailPage.test.tsx src/features/appointments/DoctorBookingPage.test.tsx

# Frontend type-check (exit 0)
cd frontend && npm run type-check
```

### 11.2 Commands to run in a properly configured environment (not executed here)

```bash
# 1. Backend video tests without PostgreSQL-gated classes (fast unit/H2 subset)
cd backend && ./mvnw test -Dtest='ir.ArkByte.hamyar.video.*Test'

# 2. Video PostgreSQL integration and E2E tests (requires disposable PostgreSQL 16)
cd backend && HAMYAR_PG_TEST_URL='jdbc:postgresql://127.0.0.1:5432/hamyar_test' \
  ./mvnw test -Dtest='AttendanceReportPostgresIntegrationTest,JaasAttendanceEndToEndAcceptanceTest,JaasWebhookPostgresTransactionTest'

# 3. Session/JaaS controller-service regression
cd backend && ./mvnw test -Dtest='SessionControllerTest,SessionServiceTest,AttendanceReportControllerTest,AttendanceReportServiceTest'

# 4. Appointment and payment backend regression
cd backend && ./mvnw test -Dtest='AppointmentServiceTest,PaymentServiceTest,AppointmentControllerTest'

# 5. Full backend suite
cd backend && ./mvnw test

# 6. Frontend video/appointment regression
cd frontend && npm test -- --run \
  src/features/appointments/JaasMeeting.test.tsx \
  src/features/appointments/AppointmentDetailPage.test.tsx \
  src/features/appointments/DoctorBookingPage.test.tsx \
  src/services/appointmentService.test.ts

# 7. Full frontend suite and type-check
cd frontend && npm test
cd frontend && npm run type-check
```

Notes: `HAMYAR_PG_TEST_USERNAME` defaults to `postgres` and `HAMYAR_PG_TEST_PASSWORD` defaults to empty in `JaasAttendanceEndToEndAcceptanceTest`; set them if the disposable database requires credentials. The test classes use Flyway V1–V24 and `ddl-auto=validate` (`JaasAttendanceEndToEndAcceptanceTest` properties), so using a dedicated empty test database is required.

---

## 12. Unresolved questions and blockers

1. **Intended disabled-JaaS contract:** Should `GET /appointments/{id}/session` always answer `503 SRV-002` when JaaS is disabled (as in uncommitted `SessionService`), and should the window check remain before that check? This decision determines the fix for A-1/A-6.
2. **Branch disposition:** Are commits `dcc1c2e` and `4ad5133` on `feat/jaas-01-doctor-call-start` part of Phase 1? The branch contains doctor call-start functionality and room-settlement hardening, but it is not merged and conflicts with `main`’s `V44` migration history. The audit did not merge, rebase, or push.
3. **V43 migration:** `V43__jaas_doctor_call_start.sql` is untracked and identical to the feature branch file; `main` code does not use its columns, and `main` already tracks `V44`. It must be reconciled before any deployment or further migration work.
4. **PRD source state:** `backend/docs/PRD.md` exists in the working tree but is untracked; `Architecture.md` says the PRD text file is absent. Existing `Progress.md` also describes V43/doctor call-start and counts based on the mixed working tree rather than `main` (`REPORTED BUT NOT VERIFIED` against current code). `Progress.md`/`Architecture.md` need synchronization after branch cleanup.
5. **Live JaaS credentials/tenant:** No real JaaS tenant or browser E2E was used; live room creation, token acceptance/expiration rejection, unauthorized access, and audio/video communication remain `NOT VERIFIED`.
6. **PostgreSQL test environment:** `HAMYAR_PG_TEST_URL` was unset, so all 40 PostgreSQL-gated tests were skipped. The audit did not alter Docker containers or databases.

---

## Final audit labels summary

- **VERIFIED:** current branch `main`; 31 modified + 11 untracked files; no staged changes; no conflict markers; `main` matches `origin/main`; `feat/jaas-01-doctor-call-start` is 2 commits ahead/5 behind; V43 untracked; JaaS code components and frontend flow as described; backend targeted run result (342/0 failures/1 error/40 skipped, exit 1); frontend targeted run (53 passed, exit 0); type-check exit 0; tracked artifact file exists.
- **REPORTED BUT NOT VERIFIED:** `Progress.md` claims about V43/doctor call start and counts; `Architecture.md` claim that the PRD text is absent; feature-branch hardening `4ad5133` behavior (not in current tree).
- **INFERRED:** room-rotation race under concurrent join when a slot lacks a managed room; impact of unmapped V43 columns; impact of webhook state not updating session status on report completeness.
- **NOT VERIFIED:** live JaaS room creation, token acceptance/expiry rejection, real unauthorized room denial, audio/video communication; PostgreSQL migrations/transactions/indexes; full backend/frontend regression suites; stale server/browser behavior.

**End of report.** This audit made no implementation changes and created only this report.
