# Phase 1 — Stage P1-C: Final Implementation Readiness & Execution Plan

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
**Phase:** Phase 1 — Complete and Stabilize Existing JaaS Integration
**Stage:** P1-C — Final Readiness Check
**Date:** 2026-12-22
**Mode:** Read-only (only this report was created)
**Labels:** `VERIFIED` = observed in current Git/files; `REQUIRED` = needed for the approved contract; `OPTIONAL` = not blocking Phase 1.

---

## 1. Current Git Fingerprint and Differences from Previous Reports

| Check | Current result | Comparison |
|---|---|---|
| Branch | `main` | Unchanged. `VERIFIED` |
| HEAD | `11eba3e1a14950e810b93d3604988e3271030eeb` (`feat(financial): implement commission policy management`, 2026-12-19) | Matches Phase 0/Phase 1 reports. `VERIFIED` |
| Staged changes | None (`git diff --cached` empty) | Unchanged. `VERIFIED` |
| Modified tracked files | 31 files (`M`), unstaged diff `31 files changed, 1321 insertions(+), 139 deletions(-)` | Matches Stage A / D3 / P1-A reports exactly. `VERIFIED` |
| Current unstaged diff SHA-256 | `168412392df52d137823bb864ca867196490370f307fd550c2e0eca2b7be1c48` | Exact fingerprint for this check. `VERIFIED` |
| Untracked files | 21: the same 11 non-report untracked files reported earlier, plus 10 read-only report `.md` files (Stage A/B/C/D1/D2/D3/P1-B, Phase 0 audit/final, Phase 1 audit) | Only report artifacts added; no source/test/config file changed. `VERIFIED` |
| JaaS-related tracked files | `SessionController.java`, `SessionInfoResponse.java`, `SessionMeetingResponse.java`, `SessionService.java`, `JaasProperties.java`, `application.properties`, `SessionControllerTest.java`, `SessionServiceTest.java`, `JaasAttendanceEndToEndAcceptanceTest.java`, `JaasRoomServiceTest.java`, `AppointmentDetailPage.tsx`, `AppointmentDetailPage.test.tsx`, `appointmentService.ts`, `.env.example`, 17 backend architecture docs | Same paths and same diff as reported in P1-A/P1-B. `VERIFIED` |

**Result:** There is no material difference from the previous reports. The working tree is still the mix of uncommitted JaaS changes described in P1-A/P1-B. The previously reported contract conflicts are present right now:

- `SessionService.session` throws `503 SRV-002` when JaaS is disabled and skips `startIfScheduled`.
- `SessionService.updateLink` always throws `422 BIZ-010`, even when JaaS is disabled.
- `SessionMeetingResponse` exposes `roomName` instead of `room` (breaking API change).
- The related tests and frontend were changed to match those conflicting behaviors.
- `SessionServiceTest.readingInsideTheWindowStartsTheSession` still does not enable JaaS and therefore errors with the current production code.

`feat/jaas-01-doctor-call-start` and `V43__jaas_doctor_call_start.sql` remain out of scope. No branch, stash, merge, rebase, or checkout operation was performed.

---

## 2. Previous Findings: Applicability

The previous findings remain applicable:

- Phase 0 baseline, test inventory, and safety rules remain valid.
- P1-A JaaS implementation inventory remains valid.
- P1-B contract reconciliation identified the exact conflicts above; the owner decisions recorded in this task resolve the remaining open questions in P1-B section 9.
- No new owner decision is required. No external dependency is required to start implementation.
- Live JaaS and PostgreSQL verification are unavailable at this read-only stage; this is not a blocker for implementation.

---

## 3. Final Approved Phase 1 Contract

### 3.1 `GET /appointments/{id}/session`

| Condition | Behavior |
|---|---|
| Anonymous | `401 AUTH-002` (unchanged) |
| Not a party of the appointment | `404 RES-001` (unchanged) |
| Status not `PENDING`/`CONFIRMED` | `409 BIZ-004` (unchanged) |
| `IN_PERSON` | `200` with persisted appointment data, `joinUrl=null`, `meeting=null` (unchanged; no promotion, no JaaS) |
| Before `startAt - 15m` | `403 AUTH-012` with `availableFrom` (unchanged) |
| After `endAt` | `403 AUTH-012` (unchanged) |
| Active `VIRTUAL`, inside window, JaaS enabled | `200`; promote `SCHEDULED` → `IN_PROGRESS`; return `joinUrl`, `meeting` with `room`, fresh token, expiry |
| Active `VIRTUAL`, inside window, JaaS disabled | `200`; promote `SCHEDULED` → `IN_PROGRESS`; return persisted appointment/session fields; `joinUrl=null`; `meeting=null`; never report the session as joinable because stored data exists |

`startIfScheduled` runs before the JaaS availability branch. Session lifecycle promotion is independent of JaaS.

### 3.2 `PUT /appointments/{id}/session/link`

Existing checks stay in this order: `ROLE_DOCTOR` (`403 AUTH-011`), ownership (`404 RES-001`), in-person rejection (`422 BIZ-010`), appointment status (`409 BIZ-004`), request validation (`400` for blank/non-`https://`/over 500 chars).

- **JaaS disabled:** save the supplied `joinUrl` to the existing slot field (`availability_slots.meeting_url`), return `200`, `joinUrl=null`, `meeting=null`. Do not expose the stored raw link as joinable.
- **JaaS enabled:** preserve `422 BIZ-010`; do not write the link.

### 3.3 API compatibility

- The API field remains `meeting.room`.
- `roomName` is removed from the API in Phase 1.
- `JaasMeeting` may keep its internal `roomName` prop. The page maps `meeting.room` to that prop.
- No new DTO fields (for example no `joinable`, `provider`, or `providerStatus`) are added.

### 3.4 Frontend behavior

- Fetch `GET /appointments/{id}/session` when the active appointment page loads for both `IN_PERSON` and `VIRTUAL`.
- Show persisted session information from that response.
- Allow joining only when a valid meeting response exists (`meeting` present with non-empty `domain`, `appId`, `room`, `token`, and a valid future `expiresAt` when supplied).
- On Join click, fetch the session again and use the fresh token from that response. Never use the page-load token to initialize JaaS. Never reuse an expired token.
- When JaaS is disabled (`meeting=null`, `joinUrl=null`), show persisted session information and a clear unavailable-service message. Do not display or render the stored raw link.
- If the fresh response has `meeting=null`, is structurally invalid, or is expired, show a clear error and do not initialize JaaS.

### 3.5 Lifecycle and scope

- Preserve `SessionServiceTest.readingInsideTheWindowStartsTheSession`.
- Promotion is independent of JaaS availability for both enabled and disabled JaaS.
- Preserve authorization, appointment lifecycle, payment, notification, and unrelated functionality.
- Doctor Call Start, `V43__jaas_doctor_call_start.sql`, the feature branch, and all migrations are out of scope. Baseline remains `main`.

---

## 4. Essential Files to Modify

### Backend production

| File | Current observed behavior | Required change | Essential? |
|---|---|---|---|
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` | `session()` checks JaaS disabled before `startIfScheduled` and throws `503 SRV-002`. `updateLink()` always throws `422 BIZ-010`. Javadoc claims 503 behavior. | Move `startIfScheduled` before the JaaS branch. When disabled, return persisted session data with `joinUrl=null`, `meeting=null`. Remove `IntegrationUnavailableException` usage/import. In `updateLink()`, throw `422 BIZ-010` only when JaaS is enabled; when disabled, apply the link to the slot, save it, and return `200` with `joinUrl=null`, `meeting=null`. Update Javadoc. Do not change booking/end/lifecycle logic. | **Yes** |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java` | Record field is `roomName`; JSON field is `meeting.roomName`. | Rename back to `String room`; restore `room` wording in Javadoc and `@Schema`. Keep field order and other fields unchanged. | **Yes** |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java` | OpenAPI text describes `503 SRV-002`, always-422 PUT, and "room name". | Update OpenAPI/Javadoc only: remove 503 response from GET; describe `200` disabled response with persisted fields and null `joinUrl`/`meeting`; describe PUT disabled `200` save without exposing link, enabled `422 BIZ-010`; keep routes and method signatures unchanged. | **Yes** |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java` | Javadoc/schema says JaaS is always enabled or answers 503; `meeting` only null for in-person. | Update Javadoc/schema: `joinUrl=null` and `meeting=null` when JaaS is disabled/unavailable; no field changes. | **Yes** |
| `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java` | Javadoc says disabled JaaS returns 503. | Correct Javadoc to the approved contract. Behavior/config keys unchanged. | **Yes** (comment only) |
| `backend/src/main/resources/application.properties` | Comment says disabled JaaS answers 503 SRV-002. | Correct comment: disabled JaaS returns persisted session data with null `joinUrl`/`meeting`; no 503. Keys/defaults unchanged. | **Yes** (comment only) |
| `.env.example` | Comment says disabled/misconfigured JaaS answers 503 SRV-002. | Correct comment to match approved contract. Values unchanged. | **Yes** (comment only) |

### Backend tests

| File | Current observed behavior | Required change | Essential? |
|---|---|---|---|
| `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java` | Uses `meeting().roomName()`; `disabledJaasRefusesTheVirtualSession` expects `IntegrationUnavailableException`; `updateLinkIsAlwaysRefused` expects 422 with JaaS disabled; `readingInsideTheWindowStartsTheSession` is not updated and errors under current code. | Change `roomName()` to `room()`. Rewrite disabled GET test to expect `200`, `meeting=null`, `joinUrl=null`, no token/room interaction. Preserve `readingInsideTheWindowStartsTheSession` and add an enabled-JaaS variant; assert promotion with disabled JaaS. Split PUT tests: disabled saves link and returns nulls; enabled throws 422 and saves nothing. Add service tests for in-person, inactive status, and non-owner PUT; keep all existing authorization/window/in-person/cancel/complete tests. | **Yes** |
| `backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java` | Asserts `$.meeting.roomName`; has `503 SRV-002` test; has PUT 422 and doctor-only tests. | Assert `$.meeting.room` (and optionally that `roomName` does not exist). Replace 503 test with disabled GET `200` with persisted fields and null `joinUrl`/`meeting`. Add disabled PUT `200` returning `joinUrl=null`, `meeting=null`; keep enabled PUT `422 BIZ-010`; add 404/409/in-person 422 controller coverage where useful; keep doctor-only 403 and anonymous 401. | **Yes** |
| `backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java` | Asserts `$.meeting.roomName` for doctor and patient. | Change JSON paths to `$.meeting.room`. Add a disabled-JaaS acceptance case only if it can run against the disposable PostgreSQL database; at minimum keep the file compiling and contract-consistent. | **Yes** (PG-gated test) |
| `backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java` | Added URL-format test; no contract conflict. | Keep unchanged. | No (regression only) |

### Frontend

| File | Current observed behavior | Required change | Essential? |
|---|---|---|---|
| `frontend/src/services/appointmentService.ts` | `SessionMeetingInfo` uses `roomName?`; `SessionInfo.meeting` nullable. | Rename `roomName?` to `room?`; keep nullable `meeting` and other types/endpoints unchanged. | **Yes** |
| `frontend/src/features/appointments/AppointmentDetailPage.tsx` | `loadSession` skips VIRTUAL visits (lazy fetch only on Join); `handleJoinMeeting` reads `meeting.roomName` and handles GET 503; no persisted virtual session info or disabled-service message. | Fetch session on page load for active `VIRTUAL` appointments as already done for `IN_PERSON`. Show persisted session info from the response. When `meeting=null`/`joinUrl=null`, show a clear "video service unavailable" message and do not enable join or expose the raw link. Enable join only for a valid meeting response. Map `meeting.room` to `JaasMeetingConfig.roomName`. Keep AUTH-012/BIZ-004 handling and existing payment/cancel/role UI unchanged. | **Yes** |
| `frontend/src/features/appointments/AppointmentDetailPage.test.tsx` | Fixture uses `meeting.roomName`; tests assert no session GET on page load for VIRTUAL, 503 error, and lazy join; contains payment/cancel/role/review tests. | Change fixtures to `meeting.room`. Replace lazy-fetch assertions with page-load GET assertions. Add/update tests: persisted info displayed, disabled-JaaS `meeting=null` shows unavailable message with no raw link and no JaaS init, join disabled/blocked when `meeting` is null/invalid. Keep and pass all payment, cancellation, role, review, and authorization tests. | **Yes** |

### Documentation

| File | Current observed behavior | Required change | Essential? |
|---|---|---|---|
| `docs/features/jaas-deployment.md` | States disabled JaaS answers `503 SRV-002` and `PUT /session/link` is always refused. | Correct to approved contract: disabled GET returns persisted data with null `joinUrl`/`meeting`; disabled PUT saves link but exposes no joinable meeting; enabled PUT stays `422 BIZ-010`; frontend shows persisted info and unavailable-service message. Keep credential/setup instructions unchanged. | **Yes** |

---

## 5. Optional Files and Why They Are Optional

| File | Reason optional |
|---|---|
| `frontend/src/features/appointments/JaasMeeting.tsx` and `JaasMeeting.test.tsx` | Internal prop `roomName` is approved to stay. The page maps `meeting.room` to it. No contract change is needed. Keep existing tests as regression coverage. |
| `frontend/src/services/jitsiExternalApi.ts` | No Phase 1 contract change. Script loading and cleanup behavior stay as-is; direct tests can be added later. |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/mapper/AppointmentMapper.java` | Mapper already accepts explicit `joinUrl` and `meeting` parameters. Passing `null` from `SessionService` implements the disabled contract without mapper logic changes. Optional Javadoc wording only. |
| `backend/src/test/java/ir/ArkByte/hamyar/mapper/AppointmentMapperTest.java` | Existing mapper tests are compatible. The test named `sessionInfoCarriesNoMeetingWhenJaasIsDisabled` passes a non-null join URL directly to the mapper; mapper behavior is unchanged, so it does not block the service contract. Optional rename/extension. |
| `Architecture.md` (line 127 states disabled JaaS returns `503 SRV-002`) | Status document, not runtime contract; optional targeted correction after code is settled. |
| `Progress.md` (states disabled JaaS 503 / PUT always 422) | Status document; optional targeted correction after implementation. |
| `Testing-Strategy.md` (line 85 cites 503 tests; line 57 mentions always-refused link change) | Test-planning document; optional targeted correction after test changes land. |
| `backend/docs/backend-architecture/04-architectural-layers.md`, `05-api-and-endpoints.md`, `06-authentication-and-authorization.md`, `11-business-execution-flows.md`, `13-error-handling-and-validation.md`, `17-video-provider-architecture.md` | These contain outdated `roomName`/`503`/always-422 descriptions. Do not rewrite the 17 architecture documents in Phase 1 implementation; schedule a small targeted correction later if needed. |
| `docs/api/openapi.yaml` | Snapshot is already stale relative to `main` (its `SessionInfoResponse` schema lacks `meeting`). Optional regeneration/update after the contract is final; not a runtime blocker. |
| `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql` and branch `feat/jaas-01-doctor-call-start` | Explicitly out of scope. Do not modify or merge. |

---

## 6. Implementation Stages in Execution Order

### Stage 1 — Backend session lifecycle and `GET /session` when JaaS is disabled

**Files:** `SessionService.java` (GET path, Javadoc/imports).

**Expected behavior:**
- After ownership, status, in-person, and time-window checks, call `startIfScheduled(appointment)` unconditionally for active virtual appointments inside the window.
- If JaaS is disabled, return `appointmentMapper.toSessionInfo(appointment, true, null, null)` with `200`; fields are persisted appointment/session data, `joinUrl=null`, `meeting=null`.
- If JaaS is enabled, keep existing `withMeeting` behavior (subject to Stage 2 field rename).
- No token or room call when disabled.
- Too-early, too-late, cancelled/completed, in-person, and unauthorized behavior stays unchanged.

**Tests:** Update `SessionServiceTest` (disabled GET test, promotion for enabled and disabled JaaS, verify `readingInsideTheWindowStartsTheSession` passes unchanged); keep existing `strangerGetsNoMeeting`, `cancelledAppointmentIsRefused`, `tooEarlyIsRefused`, `tooLateIsRefused`, `inPersonVisitHasNoMeeting`, booking and cancel/complete tests.

**Rerun:** `SessionServiceTest` (and `SessionControllerTest` once Stage 2 updates expectations).

**Acceptance:** Disabled GET is `200` inside the window; `joinUrl` and `meeting` are null; `virtual_sessions.status` becomes `IN_PROGRESS` with `startedAt` for both JaaS states; no token/room interactions when disabled; existing window/status/party/in-person rules still pass.

**Out of scope:** PUT, DTO rename, frontend, webhooks, attendance, migrations, call-start.

### Stage 2 — Backend `PUT /session/link` and API field `meeting.room`

**Files:** `SessionService.java` (PUT path), `SessionMeetingResponse.java`, `SessionController.java` (OpenAPI only), `SessionInfoResponse.java` (Javadoc/schema only).

**Expected behavior:**
- `SessionMeetingResponse` record field returns to `room`; JSON is `meeting.room`; `roomName` does not exist in the API.
- JaaS disabled PUT: after existing doctor/ownership/in-person/status/validation checks, write `request.joinUrl()` to the slot via `applySessionLink` + `slotRepository.save(slot)` and return `200` with `joinUrl=null`, `meeting=null`.
- JaaS enabled PUT: throw `BusinessRuleViolationException` → `422 BIZ-010`, no save.
- Controller behavior unchanged; only OpenAPI descriptions/responses updated.

**Tests:** Update `SessionServiceTest` PUT tests and `room()` assertion; update `SessionControllerTest` JSON path to `$.meeting.room`, replace 503 test with disabled 200 test, add PUT disabled/enabled contract tests; update `JaasAttendanceEndToEndAcceptanceTest` JSON paths to `$.meeting.room`.

**Rerun:** `SessionServiceTest`, `SessionControllerTest`, `AppointmentMapperTest`; `JaasAttendanceEndToEndAcceptanceTest` only with a disposable PostgreSQL `HAMYAR_PG_TEST_URL`.

**Acceptance:** API emits `meeting.room` only; disabled PUT persists the link and returns null `joinUrl`/`meeting`; enabled PUT preserves `422 BIZ-010`; authorization/status/validation unchanged.

**Out of scope:** Frontend, API additions (`joinable`, `provider*`), migrations, call-start.

### Stage 3 — Backend regression tests

**Files:** `SessionServiceTest.java`, `SessionControllerTest.java` (only if gaps found).

**Required coverage:**
- `readingInsideTheWindowStartsTheSession` preserved.
- GET enabled and GET disabled.
- Lifecycle promotion with JaaS disabled and enabled.
- Disabled GET returns persisted data without joinable URL/token.
- Disabled PUT saves link, returns `200` with null `joinUrl`/`meeting`.
- Enabled PUT returns `422 BIZ-010` and does not save.
- `meeting.room` present, `roomName` absent.
- Authorization, status, time-window, in-person, too-early, too-late, cancelled, and non-party cases remain covered.
- Existing `Atom`-free unit tests stay offline-safe; no live JaaS.

**Acceptance:** All updated backend unit/controller tests pass offline; PG-gated tests remain gated and are not run against a non-disposable database.

**Out of scope:** New integration infrastructure, migrations, provider abstraction.

### Stage 4 — Frontend API contract and page-load session behavior

**Files:** `appointmentService.ts`, `AppointmentDetailPage.tsx`, `AppointmentDetailPage.test.tsx`.

**Expected behavior:**
- `SessionMeetingInfo.room` is used instead of `roomName`.
- Active appointment page load fetches `GET /appointments/{id}/session` for `VIRTUAL` as well as `IN_PERSON`; request/response races are still guarded by existing refs.
- The page displays persisted session information from the response.
- If `meeting=null` / `joinUrl=null` (JaaS disabled or unavailable), show a clear "video service unavailable" message; do not render the raw stored link; do not show/keep an enabled Join action without a valid meeting.
- Map `meeting.room` to `JaasMeetingConfig.roomName` only when constructing a meeting from a validated response.
- Existing AUTH-012, BIZ-004, and generic error handling stays.

**Tests:** Update fixtures to `meeting.room`; update page-load assertions from lazy fetch to one GET on load; add disabled-JaaS `200` test with persisted info and unavailable message; add test that no JaaS SDK loads and no raw join link appears when `meeting=null`; keep payment/cancel/role/review tests intact.

**Acceptance:** Active virtual page loads session once on mount; disabled response shows persisted info and unavailable message; no raw link is rendered; payment/cancel/role tests still pass.

**Out of scope:** Fresh-token join logic and full real-time connection handlers (Stage 5; connection monitoring is not part of this minimal contract change).

### Stage 5 — Fresh-token join behavior and frontend regression tests

**Files:** `AppointmentDetailPage.tsx`, `AppointmentDetailPage.test.tsx`.

**Expected behavior:**
- Join action is available only when the current session response has a valid meeting shape; when unavailable, joining is disabled/refused with a clear message.
- On Join click, always call `GET /appointments/{id}/session` again, sharing the in-flight guard (`joiningRef`) against duplicate requests.
- Validate the fresh response before initializing JaaS: `sessionType==='VIRTUAL'`, non-empty `domain`, `appId`, `room`, `token`, and not expired (`expiresAt` valid and in the future when present).
- Use the fresh token to create `JaasMeeting`; never use the page-load token. A stale/expired page-load token is never passed to Jitsi.
- If fresh response has `meeting=null`, missing fields, or is expired, show a clear error and do not load the Jitsi SDK.
- Existing leave/dispose/`readyToClose`, doctor/patient token separation, and duplicate-click behavior stay.

**Tests:** Add a test where page-load GET returns `token-1` and click GET returns `token-2`, and assert Jitsi receives `token-2` and `/session` was called twice. Add/adjust tests for `meeting=null` after click, malformed meeting, expired fresh token, and unavailable service. Keep duplicate-click (one join GET at a time), leave/dispose, role-specific token, payment, cancellation, and review tests.

**Acceptance:** Every successful join uses the token from the click-time GET; no Jitsi instance is created for null/invalid/expired fresh responses; page-load session data alone never opens Jitsi.

**Out of scope:** Retry/reconnect UI, additional Jitsi event listeners, real browser/JaaS verification.

### Stage 6 — Essential documentation corrections

**Files:** `docs/features/jaas-deployment.md`, `.env.example`, `backend/src/main/resources/application.properties`, `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java` (comments/Javadoc only; if not already updated with Stages 1–2).

**Expected behavior:** Deployment/configuration documentation matches the final contract: disabled GET returns `200` with persisted info and null `joinUrl`/`meeting`; disabled PUT saves link with null `joinUrl`/`meeting`; enabled PUT is `422 BIZ-010`; frontend shows persisted info plus an unavailable message without opening a raw link.

**Optional follow-up (not in Phase 1 implementation):** Targeted corrections to `Architecture.md` line 127, `Progress.md` 503/always-422 claims, `Testing-Strategy.md` line 85/test references, the listed backend architecture docs, and `docs/api/openapi.yaml`. These do not change runtime behavior and are not required to finish Phase 1.

**Acceptance:** No essential doc says disabled GET/PUT fail with 503 or that PUT is always refused.

**Out of scope:** Rewriting the 17 backend architecture documents, Phase 2–4 design docs, PRD changes.

---

## 7. Test and Regression Matrix

| Requirement / risk | Backend coverage (file/test) | Frontend coverage (file/test) | Status / action |
|---|---|---|---|
| `readingInsideTheWindowStartsTheSession` preserved | `SessionServiceTest#readingInsideTheWindowStartsTheSession` | — | Preserve; must pass unchanged after Stage 1 |
| GET with JaaS enabled | `SessionServiceTest#doctorGetsAModeratorToken`, `#patientGetsAParticipantToken`; `SessionControllerTest#doctorReceivesTheMeetingBlock`, `#patientUsesTheSameEndpoint`; `JaasAttendanceEndToEndAcceptanceTest#fullJourneyFromSignedWebhookToCompleteReport` | `AppointmentDetailPage.test.tsx` join tests | Update `roomName` → `room`; keep behavior |
| GET with JaaS disabled (`200`, persisted info, nulls) | Replace `SessionServiceTest#disabledJaasRefusesTheVirtualSession`; replace `SessionControllerTest#unconfiguredJaasIsUnavailable` | New disabled `200` test in `AppointmentDetailPage.test.tsx` | Add |
| Lifecycle promotion when JaaS disabled | `SessionServiceTest#readingInsideTheWindowStartsTheSession` + enabled variant | — | Preserve/expand |
| Persisted info not shown as joinable | `SessionServiceTest` disabled GET asserts `joinUrl`/`meeting` null | Disabled test asserts unavailable message, no raw link, join blocked | Add |
| Disabled PUT persists link, no exposure | `SessionServiceTest` disabled PUT test; `SessionControllerTest` disabled PUT test | No UI call site (service type only) | Rewrite existing always-422 test; add |
| Enabled PUT preserves `422 BIZ-010` | `SessionServiceTest` enabled PUT test; `SessionControllerTest#replacingTheManagedRoomIsRefused` | — | Keep/add |
| `meeting.room` API field | `SessionControllerTest`, `SessionServiceTest`, `JaasAttendanceEndToEndAcceptanceTest`; `AppointmentMapperTest` constructor unchanged | `appointmentService.ts`, `AppointmentDetailPage.test.tsx`, `JaasMeeting.test.tsx` (internal prop only) | Rename back; assert `roomName` absent |
| Authorization and appointment status unchanged | `SessionServiceTest#strangerGetsNoMeeting`, `#cancelledAppointmentIsRefused`; `SessionControllerTest#anonymousIsUnauthorized`, `#replacingTheLinkIsDoctorOnly`; add PUT 404/409/in-person tests | Existing role/privacy tests in `AppointmentDetailPage.test.tsx` | Preserve/expand |
| Too early / too late / cancelled / in-person / unauthorized | `SessionServiceTest#tooEarlyIsRefused`, `#tooLateIsRefused`, `#cancelledAppointmentIsRefused`, `#inPersonVisitHasNoMeeting`, `#strangerGetsNoMeeting`; `SessionControllerTest#outsideTheWindowIsForbidden`, `#anonymousIsUnauthorized` | `AppointmentDetailPage.test.tsx` cancelled/expired/completed no-session tests; AUTH-012/BIZ-004 tests | Preserve |
| Frontend fresh GET/token on join | — | `AppointmentDetailPage.test.tsx`: page-load GET then join-time GET; assert fresh token used | Add/rewrite |
| Frontend does not join with null/invalid `meeting` | — | `AppointmentDetailPage.test.tsx`: missing meeting, empty token, expired token, missing auth data | Preserve/update |
| Frontend duplicate join guard, leave/dispose, readiness | — | `AppointmentDetailPage.test.tsx` duplicate click/leave tests; `JaasMeeting.test.tsx` 4 tests | Preserve/update |
| Payment, cancellation, role, review frontend tests protected | — | `AppointmentDetailPage.test.tsx` payment, countdown, wallet, cancellation, privacy/role, review tests; `appointmentService.test.ts` | Keep green; do not delete/disable |
| JaaS room, JWT, webhook, attendance regression | `JaasTokenIssuerTest` (16), `JaasRoomServiceTest` (7), `JaasSignatureVerifierTest` (15), `JaasWebhookControllerTest` (11), `JaasWebhookIntakeServiceTest` (3), `JaasWebhookProcessingTest` (9), `JaasWebhookProcessingSchedulerTest` (5), `JaasWebhookProcessingStateServiceTest` (11), `JaasRoomBindingHandlerTest` (13), `JaasParticipantConnectionTest` (13), `JaasParticipantIdentityTest` (19), `JaasConnectionDurationServiceTest` (13), `JaasAttendanceServiceTest` (26), `AttendanceReportServiceTest` (29), `AttendanceReportControllerTest` (9), `AppointmentMapperTest` | — | Rerun; keep unchanged |
| PostgreSQL-gated E2E/migration tests | `JaasAttendanceEndToEndAcceptanceTest`, `AttendanceReportPostgresIntegrationTest`, `JaasWebhookPostgresTransactionTest`, migration tests | — | Compile-consistent; run only against disposable PostgreSQL; do not use a non-disposable DB |

No existing test may be deleted or disabled to make the implementation pass. Existing test files not listed keep their current assertions.

---

## 8. Risks, Blockers, and Dependencies

**Blockers:** None. All owner decisions needed for implementation are already approved. No new external dependency is required.

**Risks to manage during implementation:**

1. **Current working tree is the conflict source.** The uncommitted files already contain the opposite contract (`roomName`, 503, always-422). Implementation must intentionally correct them, not build on top of those values. Do not merge `feat/jaas-01-doctor-call-start` or add `V43`.
2. **Page-load GET issues a token earlier.** The approved contract requires fetching session data on page load, so a short-lived token may be created and returned at page load. The frontend must never use that token for Join and must not display it; join always performs a fresh GET and uses the fresh response. This is a behavioral requirement to test explicitly.
3. **Token expiry and timing.** Page-load tokens can expire while the page is open. Join must re-fetch and validate the fresh `expiresAt`; an expired page-load value must not block the fresh fetch logic incorrectly or get passed to Jitsi.
4. **Request races and duplicate clicks.** Existing request-id and `joiningRef` guards must be preserved while adding the page-load fetch and the click-time fetch; tests must keep the duplicate-click guarantee.
5. **Existing frontend tests encode lazy fetch.** Several `AppointmentDetailPage.test.tsx` tests assert zero `/session` calls on load or 503 handling. They must be rewritten for the new contract while preserving payment/cancel/role assertions.
6. **PostgreSQL and live JaaS unverified in this stage.** The backend test run from P1-A had one error (`readingInsideTheWindowStartsTheSession`); Stage 1 is expected to resolve it. PG-gated tests require a disposable `HAMYAR_PG_TEST_URL`. Live JaaS behavior remains unverified and is not a readiness blocker.
7. **Documentation drift.** Several docs (including backend architecture docs and `openapi.yaml`) still describe 503/roomName/always-422. Stage 6 fixes only essential docs; remaining docs are optional cleanup and do not block code implementation.
8. **Test safety.** Do not run database-dependent tests against a non-disposable database. Keep migrations and `V43` untouched. No Docker or live JaaS calls are needed for implementation or offline tests.

**Dependencies:** None beyond the existing repository dependencies and test tools. Disposable PostgreSQL is needed only for PG-gated acceptance/integration tests; live JaaS credentials are needed only for later end-to-end verification.

---

## 9. Read-Only Confirmation

In this stage, only this report file was created. No source code, test code, configuration, database, or migration was modified. No build, test, typecheck, database command, migration, Docker service, live JaaS request, or Git mutation (commit, push, merge, rebase, reset, checkout, stash) was executed. All earlier working-tree files, branches, stashes, and the baseline `main` at `11eba3e1a14950e810b93d3604988e3271030eeb` remain untouched.

READY_TO_IMPLEMENT
