# Phase 0 — Stage D1: JaaS Contract Reconciliation Audit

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
**Stage:** Phase 0 — Stage D1 (JaaS Contract Reconciliation)
**Mode:** Strictly read-only
**Status:** Audit report delivered. No implementation or test execution is authorized by this report.

**Evidence labels**

| Label | Meaning |
|---|---|
| `VERIFIED` | Observed directly in the current working tree, committed `main`, feature branch, saved report file, or read-only command output. |
| `PARTIALLY VERIFIED` | Some evidence exists, but execution or one required condition is unverified. |
| `NOT VERIFIED` | Not established, absent, or not inspected. |
| `BLOCKED` | Required evidence, credentials, database access, or authorization is missing or prohibited. |
| `INFERRED` | Conclusion drawn from source/history, not reproduced by execution. |

Evidence origin is stated for every important claim: **working tree**, **committed `main`**, or **feature branch** (`feat/jaas-01-doctor-call-start`). Facts, interpretations, and recommendations are separated.

---

## A. Executive Summary

1. **Repository baseline matches Stage A/B/C.** Branch `main`, HEAD/main/origin/main all at `11eba3e1a14950e810b93d3604988e3271030eeb`; working tree before this report has 31 modified tracked files, 0 staged files, 17 untracked files, 4 stashes. `VERIFIED`.
2. **Critical unresolved contract conflict 1 — disabled JaaS.** The working tree throws `503 SRV-002` for virtual session reads when JaaS is disabled, moves `startIfScheduled` after that guard, and makes `updateLink` always throw `422 BIZ-010`. Committed `main` and the feature branch both preserve the legacy stored slot `joinUrl` when JaaS is disabled and keep `startIfScheduled` before the disabled check. The feature branch also adds explicit doctor call-start gating (`CallState`, `POST /session/start`). The PRD does not define disabled-JaaS behavior. `OWNER DECISION REQUIRED`. `VERIFIED` (source/history); execution not run.
3. **Critical unresolved contract conflict 2 — `room` vs `roomName`.** Working-tree backend serializes `meeting.roomName`; committed `main` and the feature branch serialize `meeting.room`. No dual-field or alias compatibility exists. Working-tree tests check the serialized JSON `roomName`; committed `main` tests check `meeting.room`. The PRD requires avoiding breaking changes and does not authorize this rename. API classification: **`CONFIRMED — BREAKING CHANGE`** relative to committed `main`/feature-branch API. Deployment impact on external consumers is `NOT VERIFIED`.
4. **Critical unresolved contract conflict 3 — V43/V44 migration relationship.** Untracked working-tree `V43__jaas_doctor_call_start.sql` is byte-identical (SHA-256 `e25f0291…`) to the file added in feature-branch commit `dcc1c2e`, absent on `main`. `V44` is tracked on `main` (commit `78b6528`) and is absent on the feature branch. `V44` changes `doctor_reviews` and does not depend on `V43`. The working-tree `VirtualSession` entity does not map V43 columns; the feature branch does. Actual database Flyway history is `NOT VERIFIED` (no database connection permitted). `OWNER DECISION REQUIRED`.
5. **Known `SessionServiceTest` error is source-confirmed.** Saved Surefire report `backend/target/surefire-reports/ir.ArkByte.hamyar.service.SessionServiceTest.txt` (dated 2026-12-20 23:54) records 17 tests, 0 failures, 1 error in `readingInsideTheWindowStartsTheSession` at `SessionService.java:103` (`IntegrationUnavailableException`). The test does not enable JaaS and expects session promotion; the working-tree service now throws `503 SRV-002` before promotion. Root cause of the observed error is `VERIFIED` from source; the correct expected behavior is `OWNER DECISION REQUIRED` because it depends on the disabled-JaaS decision. No test was rerun.
6. **Feature branch divergence matters.** `feat/jaas-01-doctor-call-start` is at `4ad5133bd9baac59b78ba3574aa6461703cc3b0f`, 5 behind and 2 ahead of `main`, merge base `47793f03d1b2fc6e5ad0fe907d40607c0c3dc279`. It contains doctor call-start, room-settlement locking, availability-slot changes, and V43, but not `main`'s V44 or the working-tree frontend/lazy-join changes. `VERIFIED`.
7. **Decisions determinable from existing requirements.** The PRD explicitly says “Avoid breaking changes” (`backend/docs/PRD.md:440`) and requires compatibility (`:529`). This supports keeping the committed `room` field or adding `roomName` only additively. The PRD does not define disabled JaaS, call-start gating, or migration sequencing; those require owner decisions. No behavior was invented or changed in this stage.

---

## B. Verified Repository Baseline

| Item | Verified value | Label |
|---|---|---|
| Repository root | `/run/media/hossein_hb/F1/programing/software_analysis_and_design/hamyar-health` | `VERIFIED` |
| Current branch | `main` | `VERIFIED` |
| HEAD | `11eba3e1a14950e810b93d3604988e3271030eeb` | `VERIFIED` |
| HEAD subject | `feat(financial): implement commission policy management` (`2026-12-19T16:43:08+03:30`) | `VERIFIED` |
| `main` | `11eba3e1a14950e810b93d3604988e3271030eeb` | `VERIFIED` |
| `origin/main` | `11eba3e1a14950e810b93d3604988e3271030eeb` | `VERIFIED` |
| Working tree before this report | 31 modified tracked files, 0 staged files, 17 untracked files | `VERIFIED` |
| Unstaged diff | `31 files changed, 1321 insertions(+), 139 deletions(-)` | `VERIFIED` |
| Stashes | 4 (`stash@{0}`–`stash@{3}`) | `VERIFIED` |
| Feature branch | `feat/jaas-01-doctor-call-start` at `4ad5133bd9baac59b78ba3574aa6461703cc3b0f` | `VERIFIED` |
| Feature divergence from `main` | 5 commits only on `main`; 2 commits only on feature | `VERIFIED` |
| Merge base | `47793f03d1b2fc6e5ad0fe907d40607c0c3dc279` | `VERIFIED` |
| Feature commits | `dcc1c2e` (`feat(jaas): allow doctors to start virtual appointment calls`), `4ad5133` (`fix(jaas): harden room settlement and availability slots`) | `VERIFIED` |
| Saved test reports | `backend/target/surefire-reports/` exists (ignored build output, dated 2026-12-20 23:54); not rerun in this stage | `VERIFIED` (presence/content) |
| Git state changed by Stage D1 | None (read-only commands only) | `VERIFIED` |

**Comparison with Stage A:** The code/Git baseline is unchanged (same branch, HEAD, refs, modified count 31, diff `1321+/139-`, 4 stashes, feature branch position). The only count difference is untracked files: Stage A pre-report 14, Stage B pre-report 15, Stage C pre-report 16, Stage D1 pre-report 17. The increments are exactly the prior Stage A/B/C reports. This report becomes the 18th untracked file. `VERIFIED`.

No cleanup, branch switch, checkout, reset, restore, stash, merge, or migration action was attempted. `VERIFIED`.

---

## C. Disabled-JaaS Contract

### C.1 Current working-tree behavior (`VERIFIED` from source)

- `SessionService.session(...)` (`backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java`): after appointment eligibility, in-person handling, and the 15-minute join-window/end checks, it checks `!jaasProperties.isEnabled()` and throws `IntegrationUnavailableException` (`503 SRV-002`) at lines 102–105. `startIfScheduled(appointment)` is called at line 106, after the disabled guard. `withMeeting(...)` at lines 116–127 issues the room/token and returns `joinUrl = roomService.joinUrl(room)` plus `meeting` with `roomName`.
- `updateLink(...)` (`SessionService.java:132–148`): after ownership/type/status checks it always throws `BusinessRuleViolationException` (`422 BIZ-010`) at lines 146–147, even when JaaS is disabled. The old disabled-path slot write was removed (see `git diff` hunk replacing lines 138–150 of committed `main`).
- `openIfVirtual(...)` (`SessionService.java:160–168`): still creates the `virtual_sessions` row for a virtual appointment regardless of JaaS enabled state; `roomService.roomFor(appointment)` is called only when JaaS is enabled (lines 166–168). Thus the stored slot link stays untouched when disabled.
- `JaasProperties.enabled` defaults to `false` (`backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java:21`). Configuration maps `hamyar.jaas.enabled=${JAAS_ENABLED:false}` (`backend/src/main/resources/application.properties:79`). Comments in working-tree `application.properties:74–78`, `JaasProperties.java:8–11`, `.env.example`, and `SessionController.java` say disabled returns `503 SRV-002` instead of a raw URL. These are working-tree documentation comments, not proof of approved product requirements.
- `SessionController.session(...)` (`SessionController.java:80–86`) returns `SessionInfoResponse`; `SessionController.java` OpenAPI text at lines 56–77 documents `503 SRV-002` and `PUT /session/link` always `422 BIZ-010`. The exception-to-HTTP mapping is the existing `IntegrationUnavailableException` handler (controller slice test `SessionControllerTest` saved report shows 7 tests, 0 errors).

### C.2 Committed `main` behavior (`VERIFIED` from `git show main`)

- `SessionService.session(...)` (`main` lines 99–105): calls `startIfScheduled(appointment)` **before** the disabled check; when disabled, returns `appointmentMapper.toSessionInfo(appointment, true, appointment.getSlot().getMeetingUrl(), null)` — the legacy stored slot `joinUrl`, with no `meeting` block. The session is promoted to `IN_PROGRESS` even when disabled.
- `SessionService.updateLink(...)` (`main` lines 141–150): when JaaS is enabled throws `422 BIZ-010`; when disabled, writes `request.joinUrl()` to the slot (`slotRepository.save(slot)`) and returns attendance info with the stored link and no meeting.
- `SessionMeetingResponse` (`main` line 26) uses record component `String room`.
- `SessionServiceTest` (`main` lines 212–223) `disabledJaasKeepsThePreviousResponse` expects `meeting == null`, `joinUrl == slot.getMeetingUrl()`, no token/room interactions. `readingInsideTheWindowStartsTheSession` (`main` lines 225–239) expects promotion to `IN_PROGRESS`, `startedAt == NOW`, and `save(session)` without enabling JaaS.
- `SessionControllerTest` (`main` lines 68, 81) asserts JSON `$.meeting.room`.

### C.3 Feature-branch behavior (`VERIFIED` from `feat/jaas-01-doctor-call-start`)

- `SessionService.session(...)` (feature lines 106–125): locks the appointment row (`findByIdForPartyForUpdate`), calls `startIfScheduled` (line 116), checks active session, then if JaaS is disabled returns `toSessionInfo(..., true, appointment.getSlot().getMeetingUrl(), null, callState(...), callStartedAt(session))` (lines 119–123). **Legacy stored `joinUrl` is preserved when disabled**, now accompanied by `callState`/`callStartedAt`.
- When JaaS is enabled, `withMeeting(...)` (feature lines 169–186) gates the response on explicit call start: if `callStartedAt == null`, returns no `joinUrl` and no `meeting`, with `CallState.NOT_STARTED` for the doctor and `CallState.WAITING_FOR_DOCTOR` for the patient (lines 171–175). Only after `startCall(...)` (feature lines 135–159, `POST /session/start`) does it return the meeting block and join URL (lines 176–185).
- `updateLink(...)` (feature lines 190–214): `422 BIZ-010` only when JaaS is enabled (lines 201–206); when disabled, still writes the slot link and returns `callState`/`callStartedAt` (lines 207–213).
- `VirtualSession.startCall(...)` (feature lines 104–113) maps and writes V43 columns `call_started_at`/`call_started_by_user_id`. `CallState` enum exists on the feature branch (`backend/src/main/java/ir/ArkByte/hamyar/appointment/domain/CallState.java`).
- Feature-branch tests encode this contract: `SessionServiceTest.disabledJaasKeepsThePreviousResponse` (feature lines 574–587) expects slot `joinUrl` + `WAITING_FOR_DOCTOR`; `readingInsideTheWindowStartsTheSession` (feature lines 589–605) expects promotion and null call-start fields; `updateLinkKeepsStartedCallState` (feature lines 491–505) expects disabled updateLink success; `SessionControllerTest` (feature lines ~95–111) asserts JSON `$.meeting.room` and no `joinUrl`/`meeting` before call start for enabled JaaS.

### C.4 Direct answers to Section 4 questions

| # | Question | Answer | Label |
|---|---|---|---|
| 1 | Current implementation when JaaS is enabled? | Working tree: active virtual appointment inside window → `startIfScheduled` (line 106) → `withMeeting` rotates/reads managed room, signs caller-scoped token (doctor moderator, patient not), returns `meeting` (`domain`, `appId`, `roomName`, `token`, `expiresAt`) and `joinUrl = roomService.joinUrl(room)` (lines 116–127). No call-start gate in the working tree. Feature branch adds the call-start gate (doctor must call `POST /session/start`; before that no token/join URL). | `VERIFIED` |
| 2 | Current implementation when JaaS is disabled? | Working tree: virtual `GET /appointments/{id}/session` inside window throws `IntegrationUnavailableException` → `503 SRV-002` (`SessionService.java:102–105`); `startIfScheduled` skipped; `updateLink` always `422 BIZ-010` (`:146–147`). Committed `main`: returns stored slot `joinUrl`, no `meeting`, and promotes session. Feature branch: returns stored slot `joinUrl` plus `callState`/`callStartedAt`, no `meeting`. | `VERIFIED` |
| 3 | Does disabling JaaS prevent session creation or only prevent joining? | Working tree: it prevents releasing virtual session/join data (503) and skips promotion, but the `virtual_sessions` row is still created at booking by `openIfVirtual` regardless of JaaS state (`SessionService.java:160–168`); appointment booking/lifecycle is not blocked. So disabling JaaS does not prevent session-row creation; it prevents virtual join/read and doctor link replacement. | `VERIFIED` (source) / `INFERRED` (runtime) |
| 4 | Is legacy `joinUrl` behavior preserved anywhere? | Committed `main` (`SessionService.java:101–104`) and feature branch (`SessionService.java:119–123`, `updateLink` 207–213) preserve the stored slot link when disabled. Working tree does not release it: virtual disabled path throws before response; enabled path returns a managed room URL; in-person returns null; `openIfVirtual` leaves the slot link untouched when disabled (`SessionService.java:166–168`). | `VERIFIED` |
| 5 | What does the feature branch do differently? | Adds `CallState` (`NOT_STARTED`/`WAITING_FOR_DOCTOR`/`STARTED`), `POST /appointments/{id}/session/start`, `VirtualSession.startCall`, V43 columns/FK/checks, appointment-row locking in `session()`/`startCall()`, call-state fields in `SessionInfoResponse`, room-settlement locking, and availability-slot changes. Keeps legacy disabled-JaaS `joinUrl`; keeps `meeting.room` (not `roomName`); has no frontend changes. | `VERIFIED` |
| 6 | Which tests encode each behavior? | Working tree: `SessionServiceTest.disabledJaasRefusesTheVirtualSession` (:214–226), `updateLinkIsAlwaysRefused` (:228–239), `readingInsideTheWindowStartsTheSession` (:241–255, mismatched), `bookingKeepsTheStoredLinkWhenJaasIsOff` (:267–273); `SessionControllerTest.unconfiguredJaasIsUnavailable` (:93–103), `replacingTheManagedRoomIsRefused` (:116–127). Main: `disabledJaasKeepsThePreviousResponse` (main :212–223), `readingInsideTheWindowStartsTheSession` (main :225–239), controller `$.meeting.room` (:68,81). Feature branch: `disabledJaasKeepsThePreviousResponse` (:574–587), `readingInsideTheWindowStartsTheSession` (:589–605), `updateLinkKeepsStartedCallState` (:491–505), controller `$.meeting.room` and call-state assertions. | `VERIFIED` |
| 7 | Does the PRD explicitly define disabled-JaaS behavior? | No. `backend/docs/PRD.md` contains no disabled-JaaS or `joinUrl` rule. It requires inspecting existing API contracts and “Avoid breaking changes” (`:438–440`) and compatibility of existing behavior (`:529`). | `VERIFIED` |
| 8 | Can correct behavior be determined from authoritative requirements? | No. Not defined in the PRD; choosing 503 vs legacy joinUrl vs call-start-gated legacy is a product/security contract decision. | `OWNER DECISION REQUIRED` |

**Proposed interpretation (not implementation):** Working-tree changes are deliberate edits (comments, tests, DTOs, controller docs updated together), but they are uncommitted and lack a PRD rule. They must not be treated as the approved contract. The committed `main` and feature branch agree on preserving legacy `joinUrl` when disabled; the feature branch adds call-start gating. Owner must select the canonical contract.

---

## D. API Response Contract

### D.1 `room` vs `roomName` evidence

| Evidence | Working tree | Committed `main` | Feature branch | Label |
|---|---|---|---|---|
| Backend record component | `SessionMeetingResponse.java:26` has `String roomName` | `main:.../SessionMeetingResponse.java:26` has `String room` | Feature branch has `String room` (file unchanged from `main`) | `VERIFIED` |
| JSON serialization | Record component name is the JSON property; no `@JsonProperty`, `@JsonAlias`, custom serializer, or `room` alias found in the DTO | Same default record serialization → `meeting.room` | Same → `meeting.room` | `VERIFIED` |
| Controller JSON test | `SessionControllerTest.java:69,82` asserts `$.meeting.roomName` | `main:...SessionControllerTest.java:68,81` asserts `$.meeting.room` | Feature `SessionControllerTest` asserts `$.meeting.room` | `VERIFIED` |
| E2E JSON assertions | `JaasAttendanceEndToEndAcceptanceTest.java:308,310` use `json(..., "$.meeting.roomName")` | — | — | `VERIFIED` |
| Java-property test | `SessionServiceTest.java:128` calls `response.meeting().roomName()` (Java accessor, not JSON) | `main:...SessionServiceTest` uses `response.meeting().room()` | Feature uses `response.meeting().room()` | `VERIFIED` |
| Frontend type | `frontend/src/services/appointmentService.ts:165–171` `SessionMeetingInfo.roomName` at line 168 | `main:...appointmentService.ts:169–175` inline `room?: string` at line 172 | No frontend changes; `main` state applies | `VERIFIED` |
| Frontend consumer | `AppointmentDetailPage.tsx:404–409` reads `meeting.roomName` (line 407) and passes it to `JaasMeeting` at `:420–426`; `JaasMeeting.tsx:22,66,117` uses `meeting.roomName` to build `roomName: appId/roomName` | — | — | `VERIFIED` |
| Frontend tests | `JaasMeeting.test.tsx` and `AppointmentDetailPage.test.tsx` use `roomName` (lines 15,56,81 and 31,200,842,866,891,916) | — | — | `VERIFIED` |
| API documentation | `docs/api/openapi.yaml:23392–23440` `SessionInfoResponse` schema does **not** document a `meeting` property at all (only `sessionType`, `locationAddress`, `joinUrl`, `startAt`, `endAt`, `status`); last change `fe6e6b0` (2026-12-17) | Same file/schema on `main` | Branch does not change it | `VERIFIED` (documentation gap); change authorization `NOT VERIFIED` |

Working-tree architecture docs (`backend/docs/backend-architecture/04-architectural-layers.md:10`, `06-authentication-and-authorization.md:11`, `17-video-provider-architecture.md:44`) describe `roomName`, but they are untracked/modified working-tree documentation, not authoritative API contract or runtime proof. `VERIFIED`.

### D.2 Other consumers of `GET /appointments/{id}/session`

- Repository search found only `appointmentService.getSessionInfo` (`frontend/src/services/appointmentService.ts:350–351`), called from `AppointmentDetailPage.tsx:135` (in-person auto-load) and `:388` (join button). No other backend or frontend production consumer was found. `VERIFIED` (repository scope).
- External/third-party or deployed-consumer usage is `NOT VERIFIED`; no external service was contacted.
- `docs/api/openapi.yaml` does not define the `meeting` object or either `room`/`roomName` field, so the checked-in API documentation cannot resolve the field-name conflict. `VERIFIED`.

### D.3 Tests checking serialized JSON vs Java properties

- **Serialized JSON checked:** `SessionControllerTest.doctorReceivesTheMeetingBlock` (`:69`, `$.meeting.roomName`), `patientUsesTheSameEndpoint` (`:82`), and `JaasAttendanceEndToEndAcceptanceTest` (`:308–310`, `json(..., "$.meeting.roomName")`). These would fail against a server that emits only `meeting.room`. `VERIFIED` (source).
- **Java property only:** `SessionServiceTest.doctorGetsAModeratorToken` (`:128`) calls the record accessor `roomName()`; it would also need recompilation if the record component is renamed. `VERIFIED` (source).
- No test was executed in this stage; these are source-level facts.

### D.4 Compatibility assessment

- **Classification:** `CONFIRMED — BREAKING CHANGE` relative to the previously committed API (`main` and feature branch both serialize `meeting.room`; working tree removes that JSON key and emits `meeting.roomName`). There is no dual emission, `@JsonAlias`, versioned endpoint, or backwards-compatible fallback. A client built against committed `main`/feature branch that reads `meeting.room` will receive `undefined`/missing data from the working-tree backend. `VERIFIED` (source diff).
- **Internal working-tree consistency:** Working-tree backend, `SessionControllerTest`, `JaasAttendanceEndToEndAcceptanceTest`, `appointmentService.ts`, `AppointmentDetailPage.tsx`, `JaasMeeting.tsx`, and their tests all use `roomName`. The working-tree change set is internally aligned, but it is uncommitted and not the committed contract. `VERIFIED`.
- **PRD:** `backend/docs/PRD.md:438–440` requires inspecting existing API contracts and “Avoid breaking changes”; `:529` requires compatibility. The PRD does not mention `room` or `roomName` and does not authorize the rename. `VERIFIED` (absence) / `OWNER DECISION REQUIRED` (accept or reject change).
- **Safe backward-compatible approach (recommendation only, not implemented):** Keep serializing `room` for existing clients; if the new name is needed, add `roomName` as an additive field (or dual property) while retaining `room`, then update frontend/tests/OpenAPI and deprecate `room` only under an owner-approved versioning/deprecation plan. This follows PRD `:440`/`:529`. No DTO, serializer, frontend type, or test was changed.
- **Evidence limitation:** Impact on external deployed clients is `NOT VERIFIED`; the only verified in-repo consumer is the working-tree frontend, which was updated in the same uncommitted set.

---

## E. Migration Reconciliation

### E.1 V43 content and history

- File: `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql` (29 lines, 1,364 bytes; working tree untracked). `VERIFIED`.
- Changes (`:12–28`):
  1. `ALTER TABLE virtual_sessions ADD COLUMN call_started_at TIMESTAMPTZ, ADD COLUMN call_started_by_user_id BIGINT;`
  2. `ADD CONSTRAINT fk_vsessions_call_started_by FOREIGN KEY (call_started_by_user_id) REFERENCES users (id) ON DELETE RESTRICT;`
  3. `ADD CONSTRAINT ck_vsessions_call_start_pair CHECK ((call_started_at IS NULL AND call_started_by_user_id IS NULL) OR (call_started_at IS NOT NULL AND call_started_by_user_id IS NOT NULL));`
  4. `ADD CONSTRAINT ck_vsessions_call_start_status CHECK (call_started_at IS NULL OR status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED'));`
  No data backfill; existing rows remain valid with both columns NULL. `VERIFIED`.
- History: added only in commit `dcc1c2eec973f4f3f8a11d1b95df269071baf417` (`feat(jaas): allow doctors to start virtual appointment calls`, 2026-12-19), reachable from feature branch `feat/jaas-01-doctor-call-start` (also present at its tip `4ad5133`). `git cat-file -e main:...V43...` reports absent on `main`. `git log --all -- '*V43*'` shows only `dcc1c2e`. `VERIFIED`.
- Working-tree V43 SHA-256 is `e25f0291c9f64b2a566cb15faca1ea12947e0fe319249ab6533f9509c151795c`; `dcc1c2e` and feature-tip blobs have the same SHA-256; `git diff --no-index` (feature V43 vs working-tree V43) exited 0 (byte-identical). `VERIFIED`.

### E.2 V44 content and history

- File: `backend/src/main/resources/db/migration/V44__review_moderation_status.sql` (tracked, unmodified on `main`; working tree content same as `main`). `VERIFIED`.
- Changes (`:4–27`): adds `doctor_reviews.moderation_status VARCHAR(20) NOT NULL DEFAULT 'PENDING'` and `moderated_at TIMESTAMPTZ`; backfills `moderation_status='APPROVED'`, `moderated_at=updated_at` where `is_approved=TRUE`; drops `ck_reviews_approval`, indexes `ix_reviews_doctor_approved`/`ix_reviews_pending`, and column `is_approved`; adds checks `ck_reviews_moderation_status` and `ck_reviews_moderation`; recreates partial indexes and adds `ix_reviews_moderation_status`. `VERIFIED`.
- History: added in commit `78b6528` (`feat(reviews): improve admin review moderation`) on `main`; absent on feature branch (`git cat-file -e feat/...V44...` reports absent). Feature branch has 43 migration files (`V1`–`V43`); working tree/main directory has 44 files (`V1`–`V44`). `VERIFIED`.

### E.3 Relationship and dependencies

| Question | Answer | Label |
|---|---|---|
| Does V44 depend on V43? | **No.** V44 alters `doctor_reviews` only; it contains no `virtual_sessions` or `call_started` references. V43 alters `virtual_sessions`. They touch independent tables. | `VERIFIED` (source) |
| Does current entity mapping require V43 columns? | **No in working tree.** `VirtualSession.java:33–63` maps `id`, `appointment`, `startedAt`, `endedAt`, `recordingUrl`, `status`, `createdAt`, `updatedAt`; grep for `call_started`, `callStarted`, `CallState`, `startCall` in working-tree `backend/src/main` and `backend/src/test` found no references outside the V43 file itself. | `VERIFIED` |
| Does feature-branch entity require V43 columns? | **Yes.** Feature-branch `VirtualSession.java:49–55` maps `@Column(name="call_started_at") Instant callStartedAt` and `@Column(name="call_started_by_user_id") Long callStartedByUserId`; `startCall(...)` at `:104–113` writes them; `CallState` and `POST /session/start` depend on the call-start state. | `VERIFIED` |
| Is V43 already represented in committed history on `main`? | **No.** Only `dcc1c2e` on the feature branch. | `VERIFIED` |
| Fresh-database ordering | In the current working-tree directory, Flyway version order is V1…V44, so V43 precedes V44; no direct V43/V44 dependency exists. | `VERIFIED` (files) / `INFERRED` (Flyway fresh run) |
| Existing database already at V44 | Untracked V43 is lower than V44 and absent from `flyway_schema_history` if the database was migrated from `main` without V43. Default Flyway configuration has no out-of-order setting (see E.4). With default `outOfOrder=false`, a pending older migration is treated as out-of-order; Flyway migrate/validate does not silently apply it and can fail validation; if it were ignored/forced, the columns would still be missing and feature-branch entity validation/queries would fail. | `INFERRED`; actual DB state `NOT VERIFIED`/`BLOCKED` |
| Existing database at V43 from feature branch | Later applying V44 would run after V43; V43 content matches the feature branch file, so checksum matches that history if it came from the same file. | `INFERRED`; actual DB state `NOT VERIFIED`/`BLOCKED` |

### E.4 Flyway configuration

- `backend/pom.xml:64` includes `spring-boot-starter-flyway`; `:68–69` includes `flyway-database-postgresql`. `VERIFIED`.
- `backend/src/main/resources/application.properties` has no `spring.flyway.*` entries. Defaults therefore apply in the main profile (`flyway.enabled=true`, out-of-order not enabled, no target override found). `VERIFIED` (absence) / `INFERRED` (defaults).
- `backend/src/test/resources/application.properties:8` sets `spring.flyway.enabled=false`; comment at lines 3–8 says migrations are PostgreSQL-specific and H2 tests use entity-generated schema. `VERIFIED`.
- No `spring.flyway.out-of-order`, `spring.flyway.target`, or `flyway.target` configuration was found in main/test resources or tests. `VERIFIED` (absent).
- `backend/docs/backend-architecture/07-database-architecture.md:259` notes no `flyway:validate` Maven step and test profile disables Flyway; documentation is not runtime proof. `VERIFIED` (statement).

### E.5 Migration tests and expected schema versions

| Test | Expectation in source | Conflict with current inventory | Label |
|---|---|---|---|
| `backend/src/test/java/ir/ArkByte/hamyar/service/RefundMigrationUpgradePostgresIntegrationTest.java:77,139` | `assertEquals("41", flyway.info().current().getVersion().getVersion())` (before and after `flyway.migrate()`) | Migration directory has `V1`–`V44` (44 files, including V43/V44). With no `flyway.target`, latest is `44`, so source expectation `"41"` conflicts with the inventory. Not executed. | `VERIFIED` (source mismatch) / `NOT VERIFIED` (execution) |
| `backend/src/test/java/ir/ArkByte/hamyar/service/AppointmentPaymentExpirySchedulerPostgresIntegrationTest.java:89` | expects Flyway current version `"41"` | Same conflict with V1–V44 inventory. | `VERIFIED` (source mismatch) / `NOT VERIFIED` (execution) |
| `backend/src/test/java/ir/ArkByte/hamyar/service/AppointmentPaymentHoldPostgresIntegrationTest.java:58` | expects Flyway current version `"44"` | Consistent with V1–V44 files in working tree, but requires V43 and V44 present and applied. | `VERIFIED` (source) / `NOT VERIFIED` (execution) |
| `backend/src/test/java/ir/ArkByte/hamyar/service/CommissionPolicyMigrationUpgradePostgresIntegrationTest.java:51,65` | explicitly targets V33 then V34 | Does not assert latest version after V34; V43/V44 not needed for a fresh V1–V34 migration. | `VERIFIED` (source) / `NOT VERIFIED` (execution) |
| H2 tests (`backend/src/test/resources/application.properties`) | Flyway disabled; schema from JPA `create-drop` | Do not validate Flyway ordering or migration SQL. | `VERIFIED` |

### E.6 Database facts that remain unverified

Actual database migration history cannot be verified without a database connection, which is prohibited in Stage D1. The following are `NOT VERIFIED` / `BLOCKED`:

1. `flyway_schema_history` contents and current version on any existing database (development, presentation, staging, or production).
2. Whether any existing database is already at V44 without V43, at V43 (from feature branch), or at an earlier version.
3. Whether V43 has ever been applied to any deployed database and with which checksum/history.
4. Whether application startup/migration policy applies Flyway automatically in target environments.
5. Actual schema constraints/data compatibility after V43/V44, and whether existing rows satisfy V43 constraints.

No database connection, SQL execution, or Flyway command was performed. Do not infer actual database state from migration files alone.

---

## F. Known Test Failure Analysis

### F.1 Existing failure evidence (previously observed; not rerun)

- Saved Surefire report file exists: `backend/target/surefire-reports/ir.ArkByte.hamyar.service.SessionServiceTest.txt` and matching XML `TEST-ir.ArkByte.hamyar.service.SessionServiceTest.xml`; timestamp 2026-12-20 23:54. `VERIFIED` (file presence and content).
- Report text (`ir.ArkByte.hamyar.service.SessionServiceTest.txt:4–9`): `Tests run: 17, Failures: 0, Errors: 1, Skipped: 0`; method `readingInsideTheWindowStartsTheSession` **ERROR**; exception `ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException: سرویس جلسه ویدیویی (JaaS) پیکربندی نشده است`; stack `SessionService.session(SessionService.java:103)` → `SessionServiceTest.readingInsideTheWindowStartsTheSession(SessionServiceTest.java:250)`. `VERIFIED` (saved report) / `REPORTED` (previous execution, not rerun in Stage D1).
- Saved `SessionControllerTest` report in the same directory: `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0` (timestamp 2026-12-20 23:54). `VERIFIED` (saved report content).
- Prior Stage C summary also reports a targeted run with 342 tests, 0 failures, 1 error, 40 skipped; that remains `REPORTED` prior evidence, not a Stage D1 result. `REPORTED` / `PARTIALLY VERIFIED`.
- No test, build, or Maven command was run in Stage D1. No new test result is claimed.

### F.2 Source-level explanation

- Test setup: `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java:80–86` creates `new JaasProperties()`, sets only `appId`, and never enables JaaS; `JaasProperties.enabled` defaults to `false` (`JaasProperties.java:21`). `readingInsideTheWindowStartsTheSession` (`SessionServiceTest.java:241–255`) does not call `enableJaas()` or `setEnabled(true)`. `VERIFIED`.
- Test expectation (`SessionServiceTest.java:243–254`): mocks `findByAppointmentId` returning a `VirtualSession` (default `SCHEDULED`) and `findByIdForParty`; calls `sessionService.session(PATIENT_ID, APPOINTMENT_ID)`; expects `IN_PROGRESS`, `startedAt == NOW`, and `save(session)`. `VERIFIED`.
- Current working-tree implementation (`SessionService.java:92–107`): after the join-window checks, line 102 checks `!jaasProperties.isEnabled()`; line 103 throws `IntegrationUnavailableException`; line 106 `startIfScheduled` is unreachable when disabled. Because the test leaves JaaS disabled, it throws at line 103 before promotion. `VERIFIED` (source).
- Divergence point: disabled guard vs `startIfScheduled` order. Test expects promotion on a disabled-JaaS read; working-tree service treats disabled JaaS as unavailable and skips promotion. `VERIFIED`.
- Committed `main` order: `startIfScheduled` at `main` line 99 precedes disabled branch at lines 101–104; therefore the same test is consistent with `main` source (inferred, not executed). `INFERRED`.
- Feature-branch order: `startIfScheduled` at feature `SessionService.java:116` precedes disabled branch at lines 119–123; feature `SessionServiceTest.java:589–605` expects promotion with `callStartedAt`/`callStartedByUserId` null. `VERIFIED` (source).

### F.3 Is the mismatch intentional, an outdated test, or an implementation defect?

- **Root cause of the saved error is confirmed:** the working-tree service changed the disabled-JaaS contract and guard order, while `readingInsideTheWindowStartsTheSession` was left unchanged and does not enable JaaS. `VERIFIED` (source + saved report).
- **Intent of leaving this test unchanged:** `INSUFFICIENT EVIDENCE` — no commit/message for the working-tree changes exists; only diff content is available.
- **Correct expected behavior:** depends on the disabled-JaaS contract decision. If working-tree 503 policy is approved, the test is outdated relative to that contract (it tests promotion through a disabled JaaS path). If committed `main`/feature behavior is approved, the service change is the deviation. The PRD does not define this behavior (`backend/docs/PRD.md` has no disabled-JaaS rule; only compatibility at `:440`, `:529`), so the correct expectation requires an owner decision. `OWNER DECISION REQUIRED`.
- **Additional decision/evidence required before changing the test:** owner decision on disabled-JaaS GET behavior and on whether promotion may occur before the disabled guard; then either the test or implementation can be updated under an authorized implementation stage. No fix was applied here.

---

## G. Decision Matrix

| Finding | Evidence | Classification | Risk | Recommended Decision |
|---|---|---|---|---|
| Disabled-JaaS GET/updateLink contract: working tree returns `503 SRV-002` and always `422 BIZ-010`; committed `main` and feature branch preserve stored slot `joinUrl` when disabled (feature branch adds call-state fields) | Working tree `SessionService.java:102–105,132–148`; `main` `SessionService.java:99–105,141–150`; feature `SessionService.java:119–123,201–213`; PRD has no disabled rule (`PRD.md:438–440,529`) | `OWNER DECISION REQUIRED` | High — breaks existing disabled-JaaS behavior; creates conflict with both `main` and feature branch; affects tests, frontend, and deployment config | Owner selects canonical contract. Existing committed compatibility plus PRD `:440`/`:529` favors preserving legacy behavior unless owner explicitly approves a breaking 503/422 policy. Do not change code/tests in Stage D1. |
| Session promotion order when JaaS is disabled: working tree skips `startIfScheduled`; `main` and feature branch promote before the disabled check | Working tree `SessionService.java:102–106`; `main` `:99–104`; feature `:116–123`; `SessionServiceTest.java:241–255` vs `main` `:225–239`; feature `:589–605` | `OWNER DECISION REQUIRED` | Medium — state transition on a failing/disabled read; directly causes saved `SessionServiceTest` error | Decide together with disabled-JaaS contract whether a disabled request may promote `SCHEDULED` to `IN_PROGRESS`. If 503 is chosen, state whether promotion should be skipped; document the rule and adjust test/implementation later only with owner approval. |
| Feature-branch call-start contract (`CallState`, `POST /appointments/{id}/session/start`, `VirtualSession.startCall`, call-state fields, V43 columns) is absent from working tree; branch is 5 behind `main` | Feature `SessionService.java:119–186`; feature `VirtualSession.java:49–55,104–113`; feature `CallState.java`; feature commit `dcc1c2e`; branch divergence 5/2; working tree has no `CallState`/`startCall`/call columns | `OWNER DECISION REQUIRED` | High — scope and branch base choice affect API response shape, migration, tests, and all frontend call-flow behavior | Owner decides whether Phase 1 adopts the feature-branch call-start scope or keeps the working-tree join flow. Do not merge/cherry-pick/implement now. Any adoption must be reconciled with `main`'s V44 and working-tree frontend/lazy-join changes. |
| API response rename `meeting.room` → `meeting.roomName` in working tree; committed `main` and feature branch serialize `room`; no dual field/alias | Working `SessionMeetingResponse.java:26`; `main` and feature `SessionMeetingResponse.java:26`; `SessionControllerTest.java:69,82` vs `main:68,81`; frontend `appointmentService.ts:168` vs `main:172`; OpenAPI `docs/api/openapi.yaml:23392–23440` lacks `meeting`; PRD `:438–440` | `CONFIRMED — INTENTIONAL` (working-tree rename deliberately applied to backend, tests, frontend and docs) | High — breaking JSON contract for clients expecting `meeting.room`; PRD forbids breaking changes without explicit authorization | Treat API classification as `CONFIRMED — BREAKING CHANGE` relative to committed `main`. Recommended: retain `room` and add `roomName` only additively (or keep `room` and revert working-tree rename) under owner approval; update OpenAPI/tests after approval. No change now. |
| Working-tree V43 orphan vs `main` V44; feature branch has V43 but not V44; `main` does not track V43 | V43 untracked SHA-256 `e25f0291…` equals `dcc1c2e`/feature; `main` V44 commit `78b6528`; feature has 43 migrations (`V1`–`V43`); working tree/main has 44 (`V1`–`V44`); V44 alters `doctor_reviews` only | `OWNER DECISION REQUIRED` | High — Flyway out-of-order/validation failure on an existing V44 database; schema/entity mismatch if V43 applied without branch code or branch code without V43 | Decide whether V43 becomes part of tracked migration history and how existing V44 databases are upgraded. Do not add/rename/delete migrations now. Verify actual Flyway history in a separately authorized database check before choosing a sequence (e.g., new higher-version migration on V44 DBs vs V43 for fresh/branch DBs). |
| Migration test version assertions: `RefundMigrationUpgradePostgresIntegrationTest` and `AppointmentPaymentExpirySchedulerPostgresIntegrationTest` expect `"41"`; `AppointmentPaymentHoldPostgresIntegrationTest` expects `"44"`; inventory has V1–V44 and no Flyway target override | `RefundMigrationUpgradePostgresIntegrationTest.java:77,139`; `AppointmentPaymentExpirySchedulerPostgresIntegrationTest.java:89`; `AppointmentPaymentHoldPostgresIntegrationTest.java:58`; migration directory 44 files; no `spring.flyway.*` in `application.properties` | `CONFIRMED — UNINTENTIONAL` (stale expected-version assertions relative to current inventory) | Medium — PostgreSQL migration tests would fail once authorized/executed; no current execution evidence | Record as known stale assertion; correct expected version(s) only in an authorized implementation/test-change stage after V43/V44 disposition is decided. Do not edit tests or run them now. |
| Known `SessionServiceTest.readingInsideTheWindowStartsTheSession` error: test expects promotion, working-tree service throws `503` before promotion when JaaS is disabled | Saved report `backend/target/surefire-reports/ir.ArkByte.hamyar.service.SessionServiceTest.txt` (17 tests, 1 error, `SessionService.java:103`, test `:250`); test `:241–255` never enables JaaS; service `:102–106`; `JaasProperties.java:21` default false; `main`/feature order differ | `OWNER DECISION REQUIRED` (source-level root cause `VERIFIED`; desired behavior not defined) | Medium — confirms working-tree test suite has a known error; handling depends on disabled-JaaS contract and branch/scope choice | Resolve together with disabled-JaaS decision: if 503 policy accepted, treat test as outdated and update it in an authorized change; if legacy behavior chosen, restore compatible implementation/test. Do not rerun or edit in Stage D1. |
| Working-tree provenance/intent: 31 modified + 17 untracked files are uncommitted; only V43 matches a commit (`dcc1c2e`); working-tree contract conflicts with both `main` and feature branch | `git status`: 31 M, 17 ??; `git diff` 1321+/139-; V43 matches `dcc1c2e`; other blobs unique; no working-tree commit | `INSUFFICIENT EVIDENCE` on author intent/approval; `VERIFIED` on Git facts | High — cannot assume working-tree behavior is approved product contract or ready for tests/merge | Owner confirms intended change set and provenance before any implementation or test execution. Keep files untouched until then. |
| Actual database migration history and schema compatibility | No database access permitted; existing running DB containers are app DBs with persistent storage; Flyway files only show intended migrations | `INSUFFICIENT EVIDENCE` / `BLOCKED` (no DB connection) | High — cannot confirm whether V43 is safe to add or whether V44 is already applied | Obtain owner-authorized, read-only database verification evidence in a later stage; do not infer DB state from migration files and do not connect now. |
| PRD definition of disabled-JaaS behavior and authorization for `roomName` rename | `backend/docs/PRD.md` no disabled/joinUrl rule; `:438–440` avoid breaking changes; `:529` compatibility | `OWNER DECISION REQUIRED` | Medium — without recorded requirement, conflicting implementations cannot be adjudicated | Owner records the canonical disabled-JaaS contract and API field decision in requirements/decision records before implementation. |

---

## H. Proposed Reconciliation Decisions

These are the exact decisions required before any implementation or test execution. Recommendations are not implemented changes.

### D1. Disabled-JaaS virtual session contract

- **Question:** When JaaS is disabled, should `GET /appointments/{id}/session` for an in-window virtual appointment return `503 SRV-002` (working tree) or preserve the legacy stored slot `joinUrl` / no meeting (committed `main` and feature branch)?
- **Available evidence:** Working tree `SessionService.java:102–105`, `SessionControllerTest.java:93–103`, `SessionServiceTest.java:214–226`; `main` `SessionService.java:99–105` and `SessionServiceTest.java:212–223`; feature `SessionService.java:119–123` and `SessionServiceTest.java:574–587`; PRD has no disabled-JaaS rule; PRD `:440`/`:529` compatibility requirement.
- **Possible consequences:** 503 prevents exposing any raw URL and aligns with working-tree comments/comments in config, but breaks existing disabled-mode behavior and both `main`/feature-branch tests; legacy behavior preserves compatibility but releases a stored unauthenticated URL when JaaS is disabled. Feature-branch call-state gating changes response shape further.
- **Recommended option:** No option is defined by authoritative requirements. Given PRD `:440`/`:529`, the compatibility-preserving option (keep legacy `joinUrl` behavior or adopt it behind an explicit owner-approved policy) is favored unless the owner explicitly approves a breaking 503 policy. Owner must record the choice.
- **Explicit owner approval required:** **Yes.**

### D2. Session promotion when JaaS is disabled

- **Question:** Should a virtual session read inside the window promote `SCHEDULED` to `IN_PROGRESS` when JaaS is disabled (before the disabled guard, as on `main`/feature branch) or skip promotion (working tree)?
- **Available evidence:** Working tree `SessionService.java:102–106`; `main` `:99–104`; feature `:116–123`; working-tree test `SessionServiceTest.java:241–255`; saved error report at `SessionService.java:103`.
- **Possible consequences:** Promoting before the guard mutates state on a request that may fail with 503; skipping avoids state changes on failure but breaks existing promotion expectation and contributes to the known test error.
- **Recommended option:** Decide together with D1. If 503 is adopted, explicitly decide whether promotion must remain skipped or happen before the error; document the choice and then align test/implementation in an authorized stage. No default is inferred from the PRD.
- **Explicit owner approval required:** **Yes.**

### D3. `PUT /appointments/{id}/session/link` when JaaS is disabled

- **Question:** Should `updateLink` always return `422 BIZ-010` (working tree), or allow a doctor to replace the stored slot link when JaaS is disabled (`main` and feature branch)?
- **Available evidence:** Working tree `SessionService.java:132–148`; `main` `:141–150`; feature `:201–213`; working-tree tests `SessionServiceTest.java:228–239` and `SessionControllerTest.java:116–127`; feature test `updateLinkKeepsStartedCallState` (`:491–505`).
- **Possible consequences:** Always 422 keeps managed-room policy consistent and removes a legacy fallback path; allowing when disabled preserves compatibility and the doctor-link fallback workflow. Mixed behavior risks confusion and test divergence.
- **Recommended option:** Align with D1: if JaaS-only/503 policy is approved, keep always-422 and document the breaking change; if legacy compatibility is approved, preserve the disabled-mode link update. Owner must approve.
- **Explicit owner approval required:** **Yes.**

### D4. API response field `room` vs `roomName`

- **Question:** Which JSON field is the canonical contract for the room identifier inside `meeting`: existing `room` (committed `main`/feature branch), new `roomName` (working tree), or additive dual emission?
- **Available evidence:** Working `SessionMeetingResponse.java:26`; `main`/feature `:26`; `SessionControllerTest.java:69,82` vs `main:68,81`; `JaasAttendanceEndToEndAcceptanceTest.java:308,310`; `SessionServiceTest.java:128`; frontend `appointmentService.ts:168` vs `main:172`; `AppointmentDetailPage.tsx:407`; `JaasMeeting.tsx:66`; `docs/api/openapi.yaml:23392–23440` lacking `meeting`; PRD `:438–440` “Avoid breaking changes”. Classification: `CONFIRMED — BREAKING CHANGE` relative to committed API.
- **Possible consequences:** Keeping only `roomName` breaks clients expecting `room`; keeping only `room` requires reverting working-tree DTO/frontend/tests; dual emission preserves compatibility but adds a field and requires serialization annotation/tests and OpenAPI update. No currently deployed external consumer was verified.
- **Recommended option:** Preserve `room` for compatibility and add `roomName` only additively (or keep `room` and revert the rename) under owner approval, per PRD `:440`/`:529`; update OpenAPI and tests in the authorized implementation stage. Do not change DTO/serializer/frontend/test now.
- **Explicit owner approval required:** **Yes.**

### D5. Feature-branch call-start scope and branch disposition

- **Question:** Should Phase 1 adopt the feature branch's doctor call-start contract (`CallState`, `POST /appointments/{id}/session/start`, `VirtualSession.startCall`, call-state response fields, V43) or keep the working-tree join flow (no call-start gate)? What is the base branch for reconciliation?
- **Available evidence:** Feature commits `dcc1c2e`, `4ad5133`; feature `SessionService.java:119–186`, `VirtualSession.java:49–55,104–113`, `CallState.java`; working tree has none of these; branch is 5 behind `main` (missing `main`'s V44 and other commits) and has no frontend changes; working tree has uncommitted frontend lazy-join/Jitsi UI.
- **Possible consequences:** Adopting feature branch adds call-state API fields and a doctor-start gate (breaking/clients/tests change), needs V43 in schema, and conflicts with working-tree disabled/roomName/frontend contracts; rejecting it keeps current working-tree single-step join and leaves V43 unused. Mixing both without decisions risks conflicting APIs and migrations.
- **Recommended option:** Owner decides before any test run or implementation. Do not merge/cherry-pick/rebase/stash now; any adoption must explicitly reconcile with `main` V44 and working-tree frontend/contract changes.
- **Explicit owner approval required:** **Yes.**

### D6. V43 migration disposition and database history verification

- **Question:** Should untracked V43 become part of tracked migration history, be removed from the working tree, or be re-sequenced for databases already at V44? What migration policy applies to existing databases?
- **Available evidence:** V43 file untracked, SHA-256 matches `dcc1c2e`/feature; `main` tracks V44 (`78b6528`) but not V43; feature has V43 but not V44; V44 independent of V43; working-tree entity does not map V43 columns; feature entity does; no Flyway out-of-order/target config; actual DB history `NOT VERIFIED`.
- **Possible consequences:** Adding V43 alongside V44 on a database already at V44 can trigger Flyway out-of-order validation failure; applying V43 without branch code leaves unused columns; feature branch code without V43 fails schema validation/queries. Actual existing DB state may make fresh-sequence assumptions wrong.
- **Recommended option:** Do not add/rename/delete V43 now. Require an owner-authorized read-only verification of actual Flyway history in a later stage; then for databases already at V44 prefer a new higher-version migration rather than out-of-order V43 (proposed only), while fresh/feature-branch databases may use V43 based on the owner's decision. Owner must approve the migration plan.
- **Explicit owner approval required:** **Yes.**

### D7. Stale migration-test version assertions

- **Question:** Should the expected Flyway versions in `RefundMigrationUpgradePostgresIntegrationTest` (`:77,139`, `"41"`), `AppointmentPaymentExpirySchedulerPostgresIntegrationTest` (`:89`, `"41"`), and `AppointmentPaymentHoldPostgresIntegrationTest` (`:58`, `"44"`) be updated, and to what value/strategy?
- **Available evidence:** Migration inventory is `V1`–`V44` (44 files, including working-tree V43); no Flyway target override found; tests are PostgreSQL-gated and were not run; `CommissionPolicyMigrationUpgradePostgresIntegrationTest` targets `33`/`34` explicitly.
- **Possible consequences:** Leaving assertions stale causes failures when PostgreSQL migration tests are later authorized; updating blindly before D6/DB verification may hide a real migration discrepancy or conflict with the chosen migration sequence.
- **Recommended option:** Record these as known stale assertions; after D6 and authorized test-environment verification, update expectations in an authorized implementation/test-change stage (or assert the determined latest version/dynamic expected version). No test edit/run now.
- **Explicit owner approval required:** **Yes.**

### D8. Known `SessionServiceTest` failure handling

- **Question:** After deciding D1/D2, should `SessionServiceTest.readingInsideTheWindowStartsTheSession` be treated as outdated (update test, e.g. enable JaaS for promotion coverage) or should the implementation be changed to restore promotion before the disabled guard?
- **Available evidence:** Saved Surefire report 17 tests/1 error at `SessionService.java:103` (test `:250`), test source `:241–255` never enables JaaS, `JaasProperties.java:21` default false; working-tree service `:102–106`; `main`/feature order differ; PRD silent on disabled JaaS.
- **Possible consequences:** Updating the test without owner contract approval could mask a behavior regression; restoring service order without approval could reintroduce disabled-mode behavior the working-tree author removed. Leaving unresolved keeps the backend baseline red.
- **Recommended option:** Tie to D1/D2. If owner approves working-tree 503 policy, treat the old expectation as outdated and update the test only in an authorized stage; if legacy compatibility is approved, restore compatible behavior/test. No rerun or fix in Stage D1.
- **Explicit owner approval required:** **Yes.**

### D9. Working-tree change-set provenance and authorization

- **Question:** Which of the 31 modified and 17 untracked working-tree files (including new frontend files, V43, docs, reports) are the intended change set, and who authorizes them for future implementation/commit?
- **Available evidence:** `git status`: 31 M, 0 staged, 17 ??; diff 1321+/139-; only V43 matches a commit (`dcc1c2e`); all other blobs unique per Stage A; no commit covers working-tree JaaS contract changes.
- **Possible consequences:** Treating working-tree behavior as approved risks committing conflicting contracts; discarding or mixing files risks losing intended work. Current tests and docs mix working-tree, `main`, and branch semantics.
- **Recommended option:** Owner reviews and confirms the intended change set and provenance before any implementation, test execution, commit, or merge. Keep the working tree untouched in this stage.
- **Explicit owner approval required:** **Yes.**

### D10. Authorization to execute any tests or prepare test infrastructure

- **Question:** After reconciliation decisions D1–D9, is any test execution or test-environment preparation authorized?
- **Available evidence:** Stage C plan requires explicit separate authorization and safeguards; all PostgreSQL/JaaS environment variables are absent per Stage B/C; no disposable PG16 test environment; live JaaS/browser E2E prerequisites missing; known test mismatch and stale PG version assertions remain.
- **Possible consequences:** Running without decisions would execute against an ambiguous contract and may fail on known issues; running PG tests without safeguards risks non-test databases; live JaaS/browser tests need external credentials/approval.
- **Recommended option:** No test execution or infrastructure preparation in Stage D1. Follow Stage C's authorization gates after owner decisions and explicit approval for a later stage.
- **Explicit owner approval required:** **Yes.**

---

## I. Explicit Execution Declaration

Stage D1 confirms all of the following:

- **No tests or builds were run.** No backend unit/integration/PostgreSQL/Testcontainers test, frontend Vitest test, Maven lifecycle/compile/package/verify, `tsc`, type check, or application startup was executed. `VERIFIED`.
- **No database connections or SQL were executed.** No `psql`, JDBC connection, Flyway run, schema query, or migration command was performed. Actual database migration history remains `NOT VERIFIED`/`BLOCKED`. `VERIFIED`.
- **No Docker services were changed.** No container or service was started, stopped, restarted, created, removed, or reconfigured; Docker was not modified in this stage. `VERIFIED`.
- **No JaaS or external requests were made.** No 8x8/JaaS endpoint, webhook, or other external service was contacted. `VERIFIED`.
- **No secrets or environment values were read or printed.** No `.env` or `backend/.env` file was opened; no private key, password, token, JWT, or secret value was read, printed, or copied into this report. Only repository source, test-only configuration keys/comments, Git history, and saved test report text were inspected. `VERIFIED`.
- **No source, test, migration, or configuration files were changed.** No existing tracked or untracked repository file was modified, deleted, renamed, formatted, moved, or staged. `VERIFIED`.
- **No Git operations that modify repository state were performed.** Only read-only commands (`git status`, `git diff`, `git log`, `git show`, `git rev-parse`, `git branch`, `git ls-tree`, `git cat-file`, `git merge-base`, `git rev-list`, `git stash list`, and read-only file inspection) were used. No checkout, switch, reset, clean, restore, stash/pop/apply, cherry-pick, merge, rebase, stage, or commit occurred. No push/merge was performed. `VERIFIED`.
- **Only this audit report was created:** `PHASE-0-STAGE-D1-JAAS-CONTRACT-RECONCILIATION-REPORT.md` at the repository root. Before its creation the working tree had 31 modified tracked files, 0 staged files, and 17 untracked files; after creation it has 31 modified, 0 staged, and 18 untracked files (the added file is this report only). `VERIFIED` after final check.

**Stage D1 stops here.** No Stage D2, implementation, test execution, database preparation, or branch/merge operation was started. Await explicit owner review and approval of this report and its decisions.
