# Phase 0 — Stage A: Read-Only Baseline & Git Disposition Audit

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
**Scope:** Stage A only — read-only inventory and disposition analysis of the Git working tree against reference `main` @ `11eba3e1a14950e810b93d3604988e3271030eeb`.
**Mode:** Strictly read-only. No source, migration, configuration, or documentation file was modified. No file was staged, committed, renamed, or deleted. No test or build was run. No `git checkout`, `switch`, `reset`, `clean`, `restore`, `stash`, `pop`, `apply`, `cherry-pick`, `merge`, or `rebase` was run. No stash was altered. No database was accessed. No `.env` file was read or printed. No secrets were printed. Only this report was created.

**Evidence labels**

- **Verified fact:** Observed directly in the current working tree, Git database, or files during this audit.
- **Inference:** Conclusion drawn from code, diffs, or Git history, not reproduced by execution.
- **Confidence:** High / Medium / Low.

**Snapshot note:** Before this report was created, the working tree had **31 modified tracked files, 14 untracked files, 0 staged changes**. This report adds one untracked file (`PHASE-0-STAGE-A-GIT-DISPOSITION-REPORT.md`), making 15 untracked files.

---

## 1. Executive Summary

1. **Baseline is confirmed unchanged:** current branch `main`, HEAD and `main` and `origin/main` all equal `11eba3e1a14950e810b93d3604988e3271030eeb`. Working tree: **31 modified tracked files, 14 untracked files, 0 staged changes**; unstaged diff `31 files changed, 1321 insertions(+), 139 deletions(-)`. `VERIFIED` (High).
2. **All 31 modified tracked files have working-tree content that is unique relative to `main`, `feat/jaas-01-doctor-call-start`, `dcc1c2e`, and `4ad5133`.** None of the modified files is byte-identical to either branch state. `VERIFIED` (High).
3. **Only one of the 14 untracked files matches Git history:** `V43__jaas_doctor_call_start.sql` is byte-identical (SHA-256 `e25f0291…`) to the file added in `dcc1c2e` and present at the feature-branch tip. All other 13 untracked files have no blob history in any ref. `VERIFIED` (High).
4. **The working tree is JaaS-centric, plus documentation.** No payment, authentication, notification, or availability/scheduling production code is modified in the working tree. All production/test/frontend code changes relate to JaaS session behavior, JaaS response shape/room naming, or the JaaS join UI. The modified/new documentation is broader: it covers the full multi-provider PRD (Phases 1–4) and updates counts across all modules. `VERIFIED` (High).
5. **Highest-risk semantic changes in the working tree:**
   - `SessionService`: disabled JaaS now throws `503 SRV-002`; `startIfScheduled` moved after the disabled check; `updateLink` now always throws `422 BIZ-010` even when JaaS is disabled. This contradicts committed `main` and also contradicts the feature branch's disabled-JaaS behavior. `VERIFIED` (High).
   - `SessionMeetingResponse`: API record component renamed `room` → `roomName`; tests and frontend are updated in the working tree, but the feature branch still has `room`. This is a response-contract change. `VERIFIED` (High).
   - `SessionServiceTest`: one existing test (`readingInsideTheWindowStartsTheSession`) was not adapted to the new disabled-JaaS throw; the saved Surefire report records one error. No test was rerun in Stage A. `VERIFIED` from diffs/saved report, execution `REPORTED`.
   - Frontend `AppointmentDetailPage` changes virtual visits from automatic session fetch to fetch-on-Join, adds Jitsi IFrame join flow, and modifies the virtual-after-wallet-payment test flow. `VERIFIED` (High).
   - `V43` is an orphan in the working tree: untracked, identical to the feature branch, but not required by current `main`/working-tree entity code and lower-numbered than tracked `V44`. `VERIFIED` (High).
6. **Feature branch provenance:** `feat/jaas-01-doctor-call-start` is 2 ahead / 5 behind `main`, base `47793f0`. `dcc1c2e` adds doctor call-start (controller endpoint, `CallState`, `VirtualSession` mapping, `V43`, tests) and is self-contained against its base. `4ad5133` depends on `dcc1c2e` and adds room-settlement locking plus availability-slot validation/locking; parts of its availability-slot work extend beyond JaaS scope. Neither commit is present in the working tree except for the copied `V43` file. `VERIFIED` (High); merge/rebase risks are `INFERENCE` (Medium).
7. **Four stashes exist and were not changed.** They are based on older commits (`99d033d`, `e339045`, `90fb306`). None overlaps current modified/untracked files except `backend/src/main/resources/application.properties` (stash@{1}, different property lines). Stashes `@{2}` and `@{3}` overlap feature-branch-touched files (availability/admin/appointment service); `@{0}` adds HTTP proxy integration files and a demo script; `@{1}` adds Gemini proxy config and deletes docs; `@{3}` removes family-contact notification/reminder code. `VERIFIED` (High).
8. **No repository changes were made. Stage A is complete as an evidence report; no cleanup, merge, cherry-pick, rebase, migration change, or code fix is authorized by this report.** `VERIFIED`.

---

## 2. Verified Baseline and Working-Tree State

### 2.1 Baseline

| Item | Verified value | Confidence |
|---|---|---|
| Repository root | `/run/media/hossein_hb/F1/programing/software_analysis_and_design/hamyar-health` | High |
| Current branch | `main` | High |
| HEAD | `11eba3e1a14950e810b93d3604988e3271030eeb` | High |
| HEAD subject | `feat(financial): implement commission policy management` | High |
| HEAD author/date | `hossein_hb <h.habibi.401@proton.me>`, `2026-12-19 16:43:08 +0330` | High |
| `main` | `11eba3e1a14950e810b93d3604988e3271030eeb` (matches reference) | High |
| `origin/main` | `11eba3e1a14950e810b93d3604988e3271030eeb` (matches `main`) | High |
| Tracking line | `## main...origin/main` (no ahead/behind marker) | High |
| Local branches | 26 | High |
| Existing stashes | 4 (`stash@{0}`–`stash@{3}`) | High |

### 2.2 Working-tree counts and diff

Command evidence (`git status --porcelain`, `git diff --shortstat`, `git diff --cached --name-status`):

- **Modified tracked files:** 31 (` M` entries).
- **Untracked files:** 14 (`??` entries) before this report.
- **Staged changes:** 0 (`git diff --cached --name-status` empty).
- **Unstaged diff:** `31 files changed, 1321 insertions(+), 139 deletions(-)`.
- **Conflict markers:** none reported in this audit run (no code/working-tree change since prior audit); not re-grepped in Stage A. Prior audit verified none. `REPORTED` (High from prior audit) / not re-verified here.

### 2.3 Diff statistics by file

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

Exact untracked list before this report:

```text
Architecture.md
PHASE-0-AUDIT-EVIDENCE.md
PHASE-0-FINAL-READINESS-REPORT.md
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

Ignored local environment files (`.env`, `backend/.env`) exist per `.gitignore` but are excluded from this inventory and were **not read** in this audit.

---

## 3. Complete Modified Tracked-File Inventory

**Change type key:** `M` = modified tracked file. All 31 are unstaged modifications. `Feature relation` means relation to `dcc1c2e` / `4ad5133` / `feat/jaas-01-doctor-call-start`; **all 31 working-tree hashes are unique** (not equal to `main`, branch tip, `dcc1c2e`, or `4ad5133` blobs). `VERIFIED` (High).

### 3.1 Configuration, backend production code, and tests

| Exact path | Change type and actual diff hunks | Category | Feature-branch relation | Scope classification |
|---|---|---|---|---|
| `.env.example` | +6/-4: replaces JaaS comments only. Says JaaS is the only provider, requires `JAAS_ENABLED=true` + 3 credentials, disabled/misconfigured → `503 SRV-002`, never raw URL. No variable names/values changed except comments. | Configuration documentation (JaaS) | Unique; branch does not change this file. | **JaaS-related** |
| `backend/src/main/resources/application.properties` | +4/-4: replaces the `hamyar.jaas.*` comment block only (disabled → 503 instead of returning stored join URL). No property key/default changed. | Configuration (JaaS) | Unique; branch unchanged. | **JaaS-related** |
| `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java` | +5/-5: Javadoc only; says JaaS is the only meeting provider and disabled JaaS returns 503. No field or validation change. | Backend production (JaaS config) | Unique; branch unchanged. | **JaaS-related** |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java` | +15/-8: OpenAPI annotation/Javadoc only. Updates session description ("room name", "JaaS is the only meeting provider", 503 `SRV-002` response); says `PUT /session/link` always answers `422 BIZ-010`. No Java method signature/route change. | Backend API docs/contract (JaaS) | Working-tree content unique; branch `dcc1c2e` changes this file by adding `POST /{id}/session/start` (+48/-... lines) which is absent here. No exact overlap. | **JaaS-related** |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java` | +4/-3: Javadoc/Schema text only; `meeting` description says it carries JaaS data for virtual visits and 503 when unconfigured. No record component change. | Backend DTO docs (JaaS) | Unique; branch adds `callState`/`callStartedAt` record fields (different change). | **JaaS-related** |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java` | +4/-4: Javadoc/Schema wording "room" → "room name" **and renames record component `String room` → `String roomName`**. This changes the JSON response field from `meeting.room` to `meeting.roomName`. | Backend DTO / API contract (JaaS) | Unique; branch keeps `room` (same as `main`). This is a working-tree-only API field rename. | **JaaS-related** (response contract change) |
| `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` | +18/-13 across two hunks: (1) class Javadoc says JaaS is the only provider and disabled → 503; (2) in `session()` moves `startIfScheduled(appointment)` after the `!jaasProperties.isEnabled()` check, and replaces fallback `toSessionInfo(..., slot.getMeetingUrl(), null)` with `throw new IntegrationUnavailableException("سرویس جلسه ویدیویی (JaaS) پیکربندی نشده است")`; (3) `updateLink()` removes the `if (isEnabled())` guard and always throws `BusinessRuleViolationException` (`422 BIZ-010`), removing slot mutation/return. | Backend production (JaaS session behavior) | Unique; branch `dcc1c2e`/`4ad5133` modifies same file heavily for doctor call-start, locks, and **keeps legacy disabled-JaaS joinUrl behavior** — semantic divergence. | **JaaS-related** |
| `backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java` | +14/-3 across hunks: adds `IntegrationUnavailableException` import; changes two assertions from `$.meeting.room` to `$.meeting.roomName`; adds test `unconfiguredJaasIsUnavailable` expecting `503`, code `SRV-002`, no `joinUrl`. | Backend test (JaaS) | Unique; branch adds 85 lines of call-start tests; different content. | **JaaS-related** |
| `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java` | +25/-3: imports `BusinessRuleViolationException`/`IntegrationUnavailableException`; changes `room()` assertion to `roomName()`; replaces `disabledJaasKeepsThePreviousResponse` with `disabledJaasRefusesTheVirtualSession` (expects exception, verifies no token/room interactions); adds `updateLinkIsAlwaysRefused`. **Existing `readingInsideTheWindowStartsTheSession` is not updated** and still never calls `enableJaas()`. | Backend test (JaaS) | Unique; branch has 38-test expanded version including call-start tests and legacy disabled-JaaS contract; not matching. | **JaaS-related** |
| `backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java` | +2/-2: changes JSON assertions from `$.meeting.room` to `$.meeting.roomName` (doctor/patient same-room assertions). | Backend test (JaaS) | Unique; branch `4ad5133` adds 193 lines of additional E2E tests (call-start / concurrency related); working-tree change is the roomName rename only. | **JaaS-related** |
| `backend/src/test/java/ir/ArkByte/hamyar/video/JaasRoomServiceTest.java` | +10: adds test `roomUrlFollowsTheJaasFormat` asserting `https://8x8.vc/{APP_ID}/{room}`, `roomOf(url(room)) == room`, and that a URL without App ID is not recognized. | Backend test (JaaS) | Unique; branch adds 69 lines of slot-lock/rotation tests in same file; working-tree test is separate. | **JaaS-related** |

### 3.2 Frontend changes

| Exact path | Change type and actual diff hunks | Category | Feature-branch relation | Scope classification |
|---|---|---|---|---|
| `frontend/src/features/appointments/AppointmentDetailPage.tsx` | +174/-44: imports `VideoCallIcon`, `SessionMeetingInfo`, `JaasMeeting`; adds state (`activeMeeting`, `joinLoading`, `joinError`, request/joining refs); **stops auto-fetching session data for VIRTUAL visits** (only fetch when Join clicked; in-person keeps existing auto-fetch behavior); adds `handleJoinMeeting` that fetches session, checks virtual type, validates `meeting.domain/appId/roomName/token`, rejects expired `expiresAt`, sets meeting config, and handles `403 AUTH-012`, `BIZ-004`, `503` and generic errors; adds `handleCloseMeeting`; replaces virtual part of card with Join button/JaasMeeting or error alerts; removes old raw `joinUrl` display for virtual visits. | Frontend (JaaS join flow) | Unique; feature branch has no frontend changes. | **JaaS-related** (touches appointment detail UI and payment-confirm flow behavior) |
| `frontend/src/features/appointments/AppointmentDetailPage.test.tsx` | +319/-26: adds mocks/test helpers for session/meeting; renames wallet-payment virtual test to "shows the join action after wallet payment and fetches session data only on join"; changes "virtual join link" test to "fetches session data on Join Meeting and shows a clear error instead of raw link when meeting data missing"; adds 7 tests for Jitsi IFrame join (doctor/patient token, missing auth data, expired token, 503, dispose/leave, no duplicate requests/Jitsi instances). | Frontend test (JaaS + appointment/payment UI) | Unique; branch has no frontend changes. | **JaaS-related test** (also validates payment-confirmed virtual appointment behavior) |
| `frontend/src/services/appointmentService.ts` | +10/-7: extracts exported `SessionMeetingInfo` interface (`domain`, `appId`, `roomName`, `token`, `expiresAt`); changes `SessionInfo.meeting` inline type from `room` to `SessionMeetingInfo` (`roomName`). | Frontend service/types (JaaS) | Unique; branch unchanged. | **JaaS-related** |

### 3.3 Modified architecture documentation (17 files)

All 17 are tracked Markdown docs under `backend/docs/backend-architecture/`. Each diff adds a Persian "orientation guide" at the top, an **As-Is** section (`## الف) وضعیت فعلی (As-Is)`), a **To-Be** section (`## ب) وضعیت هدف (To-Be) — بر اساس PRD`), a **Gap** section (`## ج) شکاف و اقدامات لازم`), and a "changes vs previous version" section; several also revise old counts/statements. `VERIFIED` from hunk headers and sampled content. All 17 are byte-unique vs `main`/feature branch; feature branch does not touch these docs. Scope classification for all: **PRD-scope documentation** (documentation-only, spans all phases/modules; no runtime code change).

| Exact path | Numstat (+/-) | Diff content summary | Scope |
|---|---:|---|---|
| `backend/docs/backend-architecture/01-system-overview.md` | +42/-1 | Adds guide, As-Is (module list incl. video/payment/wallet/ticket/assistant; JaaS-only; tables incl. V43; count 28 controllers/44 entities/44 migrations V1–V44; missing provider abstraction; corrections about jjwt/Testcontainers/MeetingUrlGenerator), To-Be (provider port/selection, target fields/stack/failover), Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/02-overall-architecture.md` | +42/-1 | Guide, As-Is (modular monolith, video package JaaS-only, direct appointment→video and doctor→video dependencies, missing abstraction/failover), To-Be, Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/03-modules-and-packages.md` | +48/-3 | Guide, As-Is (packages incl. new modules, counts/diagram updates), To-Be, Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/04-architectural-layers.md` | +38/-0 | Guide, As-Is (layer mapping and corrected counts), To-Be, Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/05-api-and-endpoints.md` | +52/-1 | Guide, As-Is (session/webhook endpoints, non-breaking contract notes), To-Be (target endpoints), Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/06-authentication-and-authorization.md` | +40/-0 | Guide, As-Is (public webhook, appointment party ownership, session auth), To-Be, Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/07-database-architecture.md` | +56/-0 | Guide, As-Is (44 migrations, JaaS tables, V43 columns, constraints), To-Be (target `VirtualSession` fields), Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/08-redis-and-caching.md` | +32/-0 | Guide, As-Is, To-Be (health cache), Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/09-email-and-notifications.md` | +29/-0 | Guide, As-Is, To-Be, Gap, changes (no notification runtime change). | PRD documentation |
| `backend/docs/backend-architecture/10-configuration-and-startup.md` | +35/-0 | Guide, As-Is (`hamyar.jaas.*` only, no `HAMYAR_JITSI_*`), To-Be (provider env config), Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/11-business-execution-flows.md` | +88/-0 | Guide, As-Is flows, To-Be flow for provider selection/failover/reconnect, Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/12-module-dependencies.md` | +36/-0 | Guide, As-Is (direct appointment→video dependency), To-Be (port-based dependencies), Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/13-error-handling-and-validation.md` | +45/-0 | Guide, As-Is error codes (`422 BIZ-010`, `503 SRV-002`, `401 AUTH-013`), To-Be, Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/14-testing-architecture.md` | +36/-0 | Guide, As-Is (134 tests/15 video tests, Testcontainers corrected, H2 default/Flyway disabled), To-Be, Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/15-architectural-evaluation.md` | +53/-0 | Guide, As-Is evaluation, To-Be, Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/16-developer-learning-roadmap.md` | +33/-0 | Guide, As-Is, adds proposed step 11 (multi-provider architecture), Gap, changes. | PRD documentation |
| `backend/docs/backend-architecture/README.md` | +39/-4 | Guide, As-Is (17 docs now, 28 controllers/44 entities/44 migrations/134 tests, JaaS-only video, missing providers), To-Be, Gap, updates old counts and links to doc 17, changes. | PRD documentation |

**Note on documentation content:** docs describe `V43`/call-start columns and `503`/`422` behavior as current; those correspond to the mixed working tree/feature branch, not committed `main`. This is a documentation-vs-Git-state risk, not a code change. `VERIFIED` (High).

---

## 4. Complete Untracked-File Inventory

All untracked files were verified on disk with `sha256sum`, `file`, `wc`, and Git tree/blob lookups. Only `V43` exists in any Git ref; all other 13 untracked blobs have `git log --all --find-object` = none. `VERIFIED` (High).

| Exact path | Type / size | Purpose and content summary | Git history / feature-branch comparison | Classification |
|---|---|---|---|---|
| `Architecture.md` | Markdown, 184 lines, 17,483 bytes | Persian root architecture report: current JaaS-only architecture (`As-Is`), target three-provider architecture (`To-Be`), Mermaid diagrams, links to 18 architecture docs; says PRD file missing and lists `VirtualSession` call-start columns/V43. | No path or blob history in `main`, feature branch, `dcc1c2e`, or `4ad5133`; unique blob. | Documentation (audit/architecture) |
| `Progress.md` | Markdown, 134 lines, 19,424 bytes | Persian phase-status doc: four PRD phases, counts (28 controllers, 44 entities, 44 migrations, 134 test files, 15 video tests, 35 video Java files, 18 docs), Phase 1 details incl. V43/doctor start, gaps, next step; says tests not run/code unchanged. | No history; unique blob. | Documentation (status/planning) |
| `Testing-Strategy.md` | Markdown, 213 lines, 37,119 bytes | Persian testing strategy: existing test infrastructure (JUnit/Testcontainers/PostgreSQL gating), 17 PRD scenarios matrix, regression requirements, acceptance criteria, failure simulation, gaps, run commands; says tests not run. | No history; unique blob. | Documentation (test strategy) |
| `backend/docs/PRD.md` | Markdown, 595 lines, 19,084 bytes | PRD titled `PRD — Multi-Provider Video Calling System`: overview, business goals, provider architecture, Phases 1–4 (requirements 4.1–4.17, acceptance criteria), data model, API, security, observability, testing scenarios, NFRs, constraints, definition of done, governance; line 122 "Update virtual session states." | No history; unique blob. | Documentation (requirements) |
| `backend/docs/project_instructions.md` | Markdown, 68 lines, 2,546 bytes | Project workflow instructions: phase order, mandatory inspect-before-workflow, stage management, scope protection, architecture principles, communication, commit-message rule. | No history; unique blob. | Documentation / project instructions |
| `backend/docs/backend-architecture/17-video-provider-architecture.md` | Markdown, 175 lines, 21,575 bytes | New architecture doc: As-Is single provider/model/integration/security; To-Be provider abstraction, selection service, target `VirtualSession` fields, Self-hosted Jitsi target, health/failover/recovery, shared fallback link, security/observability, API contracts; gaps/actions. | No history; unique blob. | Documentation (architecture) |
| `docs/features/jaas-deployment.md` | Markdown, 71 lines, 3,973 bytes | JaaS deployment guide: 8x8 console credential steps, required env vars (`JAAS_ENABLED`, `JAAS_APP_ID`, `JAAS_API_KEY_ID`, `JAAS_PRIVATE_KEY`, optional domain/TTL/webhook secret/tuning), server setup, room URL and legacy link rotation rules, refusal of `PUT /session/link`. | No history; unique blob. | Documentation (deployment) |
| `backend/src/main/resources/db/migration/V43__jaas_doctor_call_start.sql` | SQL, 29 lines, 1,364 bytes | Adds `virtual_sessions.call_started_at TIMESTAMPTZ`, `call_started_by_user_id BIGINT`, FK `fk_vsessions_call_started_by` → `users(id) ON DELETE RESTRICT`, checks `ck_vsessions_call_start_pair` and `ck_vsessions_call_start_status`. | **Exact match** to feature branch/`dcc1c2e` (SHA-256 `e25f0291c9f64b2a566cb15faca1ea12947e0fe319249ab6533f9509c151795c`); absent on `main`. History: `dcc1c2e feat(jaas): allow doctors to start virtual appointment calls`. | Migration (feature-branch orphan) |
| `frontend/src/features/appointments/JaasMeeting.tsx` | TSX source, 211 lines, 5,866 bytes | New React component: loads Jitsi IFrame API for domain/App ID, creates `JitsiMeetExternalAPI` with `roomName: appId/roomName`, `jwt` token, width/height, `onload`; handles `readyToClose`; disposes instance and removes listener on cleanup/unmount; shows loading overlay, error alert, retry button, leave button; no secrets embedded. | No history; absent on feature branch; unique blob. | Source code (frontend JaaS UI) |
| `frontend/src/features/appointments/JaasMeeting.test.tsx` | TSX test source, 147 lines, 4,953 bytes | New Vitest test file mocking `jitsiExternalApi` with `FakeJitsiMeetExternalAPI`; four tests: creates one instance/no recreate on rerender; removes `readyToClose` listener and disposes on unmount; calls `onClose` on `readyToClose`; error state + retry on API load failure. | No history; unique blob. | Test (frontend JaaS) |
| `frontend/src/services/jitsiExternalApi.ts` | TS source, 96 lines, 2,953 bytes | New Jitsi loader utility: builds `https://<domain>/<appId>/external_api.js`, caches shared load promise, reuses existing `window.JitsiMeetExternalAPI`, injects script with cleanup on error and cache reset for retry. | No history; unique blob. | Source code (frontend JaaS integration) |
| `PHASE-0-AUDIT-EVIDENCE.md` | Markdown report, 1282 lines, 98,052 bytes | Previous Phase 0 audit evidence report (Parts 1–7, embedded test/evidence, migration and webhook assessment). | No history; unique blob; generated audit artifact. | Audit documentation |
| `PHASE-0-FINAL-READINESS-REPORT.md` | Markdown report, 604 lines, 56,134 bytes | Previous Phase 0 final readiness report (baseline refresh, branch/migration/environment readiness, docs contradictions). | No history; unique blob; generated audit artifact. | Audit documentation |
| `PHASE-1-JAAS-AUDIT-REPORT.md` | Markdown report, 499 lines, 89,636 bytes | Previous Phase 1 JaaS audit report (PRD compliance, defects/risks, test commands/results). | No history; unique blob; generated audit artifact. | Audit documentation |

**Generated/local artifacts check:** none of the untracked items is a build output or local config except the intentionally ignored `.env`/`backend/.env` (not listed because ignored). No files were added to Git.

---

## 5. Feature-Branch Provenance Analysis

### 5.1 Branch and commit facts

| Fact | Evidence | Label |
|---|---|---|
| Feature branch tip | `4ad5133bd9baac59b78ba3574aa6461703cc3b0f` | `VERIFIED` (High) |
| Merge base with `main` | `47793f03d1b2fc6e5ad0fe907d40607c0c3dc279` | `VERIFIED` (High) |
| Divergence | `git rev-list --left-right --count main...feat/jaas-01-doctor-call-start` = `5 2`: 5 commits only on `main`, 2 only on feature | `VERIFIED` (High) |
| Commits only on feature | `dcc1c2e feat(jaas): allow doctors to start virtual appointment calls`; `4ad5133 fix(jaas): harden room settlement and availability slots` | `VERIFIED` (High) |
| Commits only on `main` | `11eba3e`, `78b6528`, `3e5454d`, `436687b`, `b59e23d` | `VERIFIED` (High) |
| `dcc1c2e` size | 15 files, +1177/-67 | `VERIFIED` (High) |
| `4ad5133` size | 17 files, +1296/-43 | `VERIFIED` (High) |

### 5.2 `dcc1c2e` production/test/migration changes

- `SessionController.java`: adds `POST /appointments/{id}/session/start` (`startCall`) and updated session API docs.
- `SessionInfoResponse.java` + new `CallState.java`: adds `callState` enum (`NOT_STARTED`, `WAITING_FOR_DOCTOR`, `STARTED`) and `callStartedAt`.
- `VirtualSession.java`: maps `call_started_at` and `call_started_by_user_id`; adds `startCall(...)` idempotent behavior.
- `AppointmentMapper.java`: `toSessionInfo(...)` adds `callState`/`callStartedAt` arguments.
- `SessionService.java`: adds appointment-row locks in `session()`/`startCall()`, doctor/patient waiting rules, call-start persistence; disabled JaaS keeps returning legacy slot `joinUrl` with call state.
- `AppointmentService.java`: one-line `complete()` lock change (`findByIdAndDoctorUserIdForUpdate`).
- `V43__jaas_doctor_call_start.sql` added.
- Tests: new `SessionCallStartConcurrencyTest` (376 lines, 5 tests), expanded `SessionServiceTest` (38 tests on branch), `SessionControllerTest`, `EndpointRouteCoverageTest`, `AppointmentMapperTest`, `AppointmentServiceTest`, `JaasAttendanceEndToEndAcceptanceTest`. `VERIFIED` (High).

### 5.3 `4ad5133` production/test changes

- `JaasRoomService.java`: adds `EntityManager` slot reload + `PESSIMISTIC_WRITE`, `@Transactional(propagation = MANDATORY)`, `rotateGeneratedRoom(...)`, `lockSlot(...)`.
- `AppointmentService.java`: reschedule locks previous/target slot in ascending id order; rotation delegates to `JaasRoomService.rotateGeneratedRoom`.
- `SessionService.java`: +4 lines in `openIfVirtual` locking appointment before session creation/room settlement.
- Availability slot scope extension: `AvailabilitySlotController`, `AvailabilitySlotRepository`, `CreateSlotRequest`, `BulkCreateSlotsRequest`, `UpdateSlotRequest`, `AvailabilitySlotService` — update uses row lock; validates meeting URL (HTTPS, max 500, no URL on IN_PERSON); rejects client-supplied meeting URL when JaaS enabled (`422 BIZ-010`); DTO constraints tightened.
- Tests: `JaasRoomSettlementConcurrencyTest` (440 lines, 6 tests), `AvailabilitySlotControllerTest` (new), `AvailabilitySlotServiceTest` (+255), `DtoValidationTest` (+48), `JaasRoomServiceTest` (+69), `SessionServiceTest` (+6), `JaasAttendanceEndToEndAcceptanceTest` (+193), `AppointmentServiceTest` (+27). `VERIFIED` (High).

### 5.4 Working-tree-to-feature provenance matrix (summary)

**All 31 modified tracked files:** working-tree SHA-256 is unique — not equal to `main`, `feat/jaas-01-doctor-call-start`, `dcc1c2e`, or `4ad5133`. `VERIFIED` (High). Working-tree vs feature-branch `git diff --numstat` confirms large differences on the overlapping files (examples: `SessionService.java` +44/-156, `SessionServiceTest.java` +35/-399, `SessionController.java` +15/-56, `SessionControllerTest.java` +15/-85, `SessionInfoResponse.java` +9/-31, `JaasAttendanceEndToEndAcceptanceTest.java` +3/-211, `JaasRoomServiceTest.java` +11/-68). `VERIFIED` (High).

| Focus area | Working tree | Feature branch | Attribution |
|---|---|---|---|
| Doctor call-start implementation | **Absent:** no `startCall`, no `CallState`, no `/session/start` in `SessionController`/`SessionService`; `VirtualSession` has no call-start fields; no `SessionCallStartConcurrencyTest` in working tree. | Present in `dcc1c2e` (and retained in `4ad5133`). | Present only on feature branch. `VERIFIED` (High) |
| JaaS room settlement and concurrency hardening | **Absent:** `JaasRoomService.java`, `AppointmentService.java`, `AvailabilitySlotService.java` are unmodified vs `main` (no lock/rotate changes); no `JaasRoomSettlementConcurrencyTest`. | Present in `4ad5133`. | Present only on feature branch. `VERIFIED` (High) |
| Availability slot changes beyond JaaS | **Absent.** | Present in `4ad5133` (DTO validation/locking plus managed-room rejection); partly JaaS-related, partly general slot API hardening. | Present only on feature branch; mixed scope flagged. `VERIFIED` (High) |
| `VirtualSession` mapping | Working-tree/`main` entity lacks `callStartedAt`/`callStartedByUserId`; V43 is untracked and unused by current code. | Branch maps both columns and adds `startCall()`. | Mapping present only on feature branch; `V43` copied into working tree untracked. `VERIFIED` (High) |
| `V43` / `V44` migrations | `V43` untracked and byte-identical to feature branch; `V44` tracked and unmodified (present on `main`, absent on branch base). | Branch adds `V43`, lacks `V44` (predates `78b6528`; no branch commit deletes it). | `V43` matches feature branch exactly; `V44` is `main`-only. `VERIFIED` (High) |
| Disabled-JaaS behavior | Working tree changes `SessionService.session` to throw `503 SRV-002` when disabled, moves `startIfScheduled` after the check, and makes `updateLink` always throw `422 BIZ-010`. | Branch keeps legacy disabled-JaaS behavior: returns stored slot `joinUrl` inside window and reports call state; tests expect that contract. | Working-tree-only change; **semantically opposite** to feature branch. `VERIFIED` (High) |
| Response field naming | Working tree renames `SessionMeetingResponse.room` → `roomName` and updates frontend/tests. | Branch keeps `room` (same as `main`). | Working-tree-only contract change. `VERIFIED` (High) |
| Other working-tree modified files | `.env.example`, `application.properties`, `JaasProperties` comments/Javadoc; 17 architecture docs; frontend page/test/service (lazy join + IFrame). | Branch touches none of these except? None of the listed docs/frontend/config files are changed by `dcc1c2e`/`4ad5133`. | Present only in working tree. `VERIFIED` (High) |
| Untracked docs/frontend/migration | All unique except `V43`; no history in any ref. | None present on feature branch. | Cannot attribute to a commit; appears to be uncommitted working-tree material plus copied V43. `VERIFIED` (High) / origin author `UNKNOWN` |

**Provenance conclusion:** The working tree is **not** a checkout or partial cherry-pick of `feat/jaas-01-doctor-call-start`. It contains a separate set of uncommitted JaaS changes (disabled-JaaS 503 contract, `roomName` rename, lazy frontend join/IFrame), copied `V43` from the feature branch, and untracked planning/audit docs. The only directly attributable artifact is `V43` (from `dcc1c2e`). `VERIFIED` (High).

### 5.5 Semantic risks of merging/rebasing (informational only, no action taken)

- **Opposite disabled-JaaS contract:** merging/cherry-picking `dcc1c2e`/`4ad5133` onto the working-tree contract would conflict conceptually: branch expects legacy `joinUrl` when disabled and tests assert it; working tree throws 503 before `startIfScheduled`. `VERIFIED` code difference; impact `INFERENCE` (High).
- **API field rename:** working tree `roomName` vs branch `room`; tests and frontend in working tree use `roomName`, branch tests use `room`. Resolution choice required to avoid breaking one side. `INFERENCE` (High).
- **Migration ordering:** `main` tracks `V44` (`78b6528`); feature branch predates it and adds `V43`. Merging keeps both in one directory. On a database already at `V44`, `V43` is out-of-order under default Flyway; no out-of-order property exists. `INFERENCE` (High).
- **Scope extension in `4ad5133`:** availability-slot DTO validation and controller/service changes affect non-JaaS slot editing; merging them together with JaaS stabilization increases regression surface. `INFERENCE` (Medium-High).
- **Dirty working tree overlap:** merge/cherry-pick/rebase cannot be done cleanly while the working tree has uncommitted changes to overlapping files (`SessionService`, `SessionController`, DTOs, tests, frontend). No operation was attempted. `VERIFIED` (High).
- **Divergence behind `main`:** branch misses five `main` commits (360-degree: review moderation `78b6528`/V44, commission policy `11eba3e`, assessment fix `436687b`, payment/schedule fix `b59e23d`, merge `3e5454d`). `VERIFIED` (High).

---

## 6. Stash Inventory (Read-Only)

All four stash entries were inspected via `git stash list`, commit metadata, and diffs against their base (`stash@{n}^1`) and third parent (`stash@{n}^3`, untracked files). Nothing was applied, popped, dropped, or altered. `VERIFIED` (High).

| Stash | Stash commit | Base commit (parent 1) | Date | Contents summary | File count | Overlap with working tree / feature branch |
|---|---|---|---|---:|---|---|
| `stash@{0}` | `53a68fba0535a577d6eaf67370e0d0a1ff0fe5a5` — `WIP on chore/no-task-integrate-working-changes: 99d033d test(video): add end-to-end attendance acceptance tests` | `99d033df8f7786ef0c0522ed6d3ff49bd88dd819` (`test(video): add end-to-end attendance acceptance tests`, 2026-12-11) | 2026-12-12 22:15:23 +0330 | No tracked diff vs base; third parent `436dd11367e11ee5189d476214ee9efa7de51cc7` adds only 3 untracked files (256 lines): `backend/src/main/java/ir/ArkByte/hamyar/common/integration/ExternalHttpClientFactory.java` (71), `ExternalProxyProperties.java` (69), `scripts/check-demo.sh` (116). HTTP proxy integration + demo check script. | 3 | None with current modified/untracked files; none with branch diff. Files absent from current tree. |
| `stash@{1}` | `c701bf19f63b8281472837edbf58ea91ffc0739b` — `WIP on chore/no-task-integrate-working-changes: 99d033d test(video): add end-to-end attendance acceptance tests` | `99d033df8f7786ef0c0522ed6d3ff49bd88dd819` (same as stash@{0}) | 2026-12-12 22:13:55 +0330 | 11 tracked files, +50/-31152: adds Gemini HTTP proxy env vars/comments to `.env.example`, proxy config to `application.properties`, proxy handling in `GeminiClient.java` and `GeminiTextToSpeechClient.java`, compose proxy wiring; deletes 6 docs/PDF/docx files (`docs/COMMIT_CONVENTIONS.md`, `docs/api/Hamyar_API_Endpoints_by_Sprint.md`, `docs/api/openapi.yaml`, backlog PDFs/docx). | 11 | File-level overlap only: `backend/src/main/resources/application.properties` is currently modified, but stash changes Gemini proxy lines (`hamyar.proxy.*`) vs current JaaS comment lines (`hamyar.jaas.*`) — different regions; `.env.example` is also modified in working tree but stash change is Gemini proxy block vs JaaS comment block. No overlap with untracked files; no overlap with feature-branch diff paths. |
| `stash@{2}` | `3a60935e722effee398198aa1ce1961301a688a9` — `WIP on main: e339045 test: expand backend test coverage` | `e339045db7be9aa30812c0e7e9984408dc7344b8` (`test: expand backend test coverage`, 2026-12-05) | 2026-12-05 19:12:30 +0330 | 27 tracked files + 8 untracked, +712/-205 (+ untracked): admin doctor management (`AdminController/Mapper/Service`, tests), appointment status/lifecycle (`AppointmentController`, `Appointment`, `AppointmentStatus`, `AppointmentService`, `BookingProposalService`, tests), availability slot query/filter changes (`AvailabilitySlotController/Repository/Specifications/Service`, tests), Docker/README/.env/compose, `docs/api/openapi.yaml`, frontend `apiClient.ts`/`authService.ts`; untracked tests (`AppointmentBookingConcurrencyTest`, `AppointmentSlotUniquenessTest`, `SlotAvailabilityQueryTest`, frontend apiClient tests), `backend/.dockerignore`, `AdminDoctorDetailResponse.java`, and generated `backend/src/test.zip`. | 35 (27 tracked + 8 untracked) | No overlap with current modified or untracked files. **13-file overlap with feature-branch diff paths:** `AdminController.java`, `AdminMapper.java`, `AdminService.java`, `AppointmentService.java`, `BookingProposalService.java`, `AvailabilitySlotController.java`, `AvailabilitySlotRepository.java`, `AvailabilitySlotService.java`, `AdminControllerTest.java`, `EndpointRouteCoverageTest.java`, `AdminMapperTest.java`, `AppointmentServiceTest.java`, `AvailabilitySlotServiceTest.java`. |
| `stash@{3}` | `1edfbfa8751b368537624e16d21191745e3de808` — `WIP on main: 90fb306 feat(auth): implement 3-step email OTP flow for registration and password reset` | `90fb306737cb9f1270190017f4785db57b6e0eb3` (`feat(auth): implement 3-step email OTP flow for registration and password reset`, 2026-11-28) | 2026-11-28 12:57:23 +0330 | 36 tracked files, +269/-1609: removes family-contact notification API/domain/service classes (`FamilyContact*`, `UpdateFamilyContactRequest`), modifies notification domain/delivery/settings/types/mapper/service/templates, reminder DTOs/domain/mapper/parser, user `Role`/`RoleName`/`User`/`UserPreference`/mapper/service/export DTO, `AppointmentService.java`, `backend/pom.xml`. Categories: notifications/reminders/user/role/auth-adjacent, with large deletions. | 36 | No overlap with current modified or untracked files. **One-path overlap with feature-branch diff:** `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/AppointmentService.java` (branch changes reschedule/complete locking; stash changes other appointment code). |

**Stash observations:**

- All four stash base commits are ancestors of both `HEAD` and the feature branch base (`99d033d`, `e339045`, `90fb306`). They are old work-in-progress snapshots, not based on current `11eba3e`. `VERIFIED` (High).
- `stash@{0}` and `stash@{1}` share the same base (`99d033d`) and were created ~90 seconds apart; `stash@{0}` contains only untracked HTTP-proxy/demo files; `stash@{1}` contains tracked Gemini proxy changes plus documentation deletions. `VERIFIED` (High).
- `stash@{2}` is the only stash with a generated artifact (`backend/src/test.zip`) and frontend/auth-adjacent changes; `stash@{3}` is largest by deletions (-1609) and removes family-contact notification features. `VERIFIED` (High).
- No stash was modified or removed. `VERIFIED` (High).

---

## 7. PRD Scope Classification

Reference PRD: `backend/docs/PRD.md` (untracked, read in prior audit; required scenarios and phase rules). The PRD Phase 1 scope is "JaaS Completion": room management, authentication/authorization, webhook processing (including "Update virtual session states"), frontend integration, testing. `VERIFIED` from PRD.

### 7.1 Classification of current working-tree changes

| Change group | Files | Classification | Evidence / notes |
|---|---|---|---|
| JaaS disabled-policy and API-contract changes | `SessionService.java`, `SessionController.java`, `SessionInfoResponse.java`, `SessionMeetingResponse.java`, `JaasProperties.java`, `application.properties`, `.env.example`, `SessionControllerTest.java`, `SessionServiceTest.java`, `JaasAttendanceEndToEndAcceptanceTest.java`, `JaasRoomServiceTest.java` | **JaaS-related** | All diffs concern JaaS configuration comments, session response shape (`roomName`), disabled-JaaS 503 behavior, `updateLink` refusal, or JaaS tests. `VERIFIED` (High). |
| Frontend JaaS join flow | `AppointmentDetailPage.tsx`, `AppointmentDetailPage.test.tsx`, `appointmentService.ts`, untracked `JaasMeeting.tsx`, `JaasMeeting.test.tsx`, `jitsiExternalApi.ts` | **JaaS-related** (with appointment/payment UI interaction) | Adds IFrame join, token validation, lazy session fetch, tests. Also changes the virtual-after-wallet-payment test flow in `AppointmentDetailPage.test.tsx`. `VERIFIED` (High). |
| V43 migration | untracked `V43__jaas_doctor_call_start.sql` | **JaaS-related (feature-branch orphan)** | Adds `virtual_sessions` call-start columns; required only by feature-branch doctor call-start code, not current working-tree code. `VERIFIED` (High). |
| Architecture/planning docs | 17 modified `backend/docs/backend-architecture/*.md`, untracked `Architecture.md`, `Progress.md`, `Testing-Strategy.md`, `backend/docs/PRD.md`, `backend/docs/project_instructions.md`, `17-video-provider-architecture.md`, `docs/features/jaas-deployment.md` | **Other PRD-scope work (documentation)** | Describe current and target multi-provider architecture, requirements, testing strategy, deployment; documentation-only; spans Phases 1–4 and all backend modules. `VERIFIED` (High). |
| Audit reports | `PHASE-0-AUDIT-EVIDENCE.md`, `PHASE-0-FINAL-READINESS-REPORT.md`, `PHASE-1-JAAS-AUDIT-REPORT.md` | **Other PRD-scope work (audit evidence)** | Phase 0/1 read-only audit deliverables; not application runtime. `VERIFIED` (High). |
| Unrelated production code | None found in current modified/untracked files | **None** | No payment, auth, notification, or availability production code is modified in the working tree. `VERIFIED` (High). |
| Mixed-scope work | Modified architecture docs (cover all modules/phases), `AppointmentDetailPage.tsx`/test (JaaS + appointment/payment confirm flow), `SessionService` change (also affects appointment lifecycle/session-link behavior) | **Mixed-scope (documentation/UI/behavior)** | See section 8 for risk detail. Even though the code change is JaaS-motivated, its effects cross appointment lifecycle and payment-confirm UI tests. `VERIFIED`/`INFERENCE` (High). |

### 7.2 Feature-branch scope classification

| Feature-branch change | Scope classification | Notes |
|---|---|---|
| `dcc1c2e` doctor call-start (`CallState`, `startCall` endpoint/service, `VirtualSession` mapping, `V43`, mapper response fields, tests) | **JaaS-related video feature / arguably beyond minimal PRD Phase 1** | Adds explicit doctor-start gate; PRD Phase 1 text emphasizes completing existing JaaS; this is an additional workflow feature. `INFERENCE` (Medium). |
| `4ad5133` room settlement locking (`JaasRoomService`, `AppointmentService` reschedule lock order, `SessionService.openIfVirtual` appointment lock) | **JaaS-related / concurrency hardening** | Directly addresses duplicate room creation/concurrency risks in PRD. `INFERENCE` (High). |
| `4ad5133` availability slot changes (`AvailabilitySlotService/Controller/DTOs/Repository`, tests) | **Mixed-scope** | Managed-room rejection when JaaS enabled is JaaS-related; general HTTPS/length/IN_PERSON validation and DTO tightening affect non-JaaS slot editing. `INFERENCE` (High). |

---

## 8. Regression and Semantic Risk Assessment

| Area | Affected files / evidence | Risk description | Confidence |
|---|---|---|---|
| **Existing JaaS behavior** | `SessionService.java` (+18/-13): disabled JaaS throws `503 SRV-002`; `startIfScheduled` moved after check; `updateLink` always throws `422`. `SessionMeetingResponse.java`: `room` → `roomName`. Tests updated accordingly. | 1) Disabled-JaaS API behavior changes from returning legacy slot `joinUrl` to 503; this changes contract and can break callers/environments with `JAAS_ENABLED=false`. 2) Session is no longer promoted to `IN_PROGRESS` on a read when JaaS is disabled (because check now precedes `startIfScheduled`). 3) `updateLink` now refuses even when disabled, removing a previously allowed fallback. 4) Response key rename `meeting.room` → `meeting.roomName` is a breaking JSON change for clients not updated (feature branch still uses `room`). 5) The unchanged test `readingInsideTheWindowStartsTheSession` conflicts with the new 503-before-promotion order and the saved Surefire report shows an error there. | High |
| **Appointment lifecycle** | `SessionService.java` session/updateLink changes; `VirtualSession` / V43; frontend lazy session fetch. | Session state promotion, cancellation/completion, and doctor link-update behavior are touched indirectly: promotion now depends on JaaS enabled; updateLink no longer mutates the slot; V43 adds schema columns unused by current entity. Feature branch has additional locking/call-start behavior not in working tree. | High (working-tree code facts); Medium (runtime impact, no tests run) |
| **Payment functionality** | No payment code changed. `frontend/src/features/appointments/AppointmentDetailPage.test.tsx` and `AppointmentDetailPage.tsx` change how virtual appointment session loads after wallet payment confirmation. | No backend payment logic changed; however the frontend test previously asserted session reload after wallet payment and is now changed to lazy Join fetch after payment. A regression in payment-confirmed virtual appointment UI/session refresh is possible; test coverage was updated, not run in Stage A. | Medium-High (UI test flow changed, execution unverified) |
| **Authentication** | No auth code changed in working tree (`Jwt*`, Security, auth services untouched). Frontend join passes server-issued JWT to IFrame; no auth changes. | Direct auth risk is low. JaaS token validation depends on server response; `JaasTokenIssuer` is unchanged in working tree. Feature branch changes route authorization for new `POST /session/start` (not in working tree). | High (no auth diff) |
| **Notifications** | No notification production code modified in working tree. Architecture docs mention notifications (documentation only). `stash@{3}` would remove/modify notification code but is not applied. | Low risk from current working tree. Stash content remains isolated and untouched. | High |
| **Availability and scheduling** | Working tree: no availability/slot production code changes. Feature branch `4ad5133` changes slot validation/locking and reschedule locking (not in working tree). Stash@{2} has slot changes (not applied). | Low risk in current working tree. Future integration of `4ad5133` changes slot validation behavior (HTTPS/max length/IN_PERSON/no client URL when JaaS enabled) and locking; needs focused regression tests. | High (working tree); Medium (future integration) |
| **Frontend / appointment detail** | `AppointmentDetailPage.tsx` (+174/-44), test (+319/-26), `appointmentService.ts`, new `JaasMeeting.tsx`/`jitsiExternalApi.ts`/test. | Behavior change: virtual appointments no longer fetch session info on page load; only on Join click. This changes loading states, raw join-link display removal, error mapping (403 `AUTH-012`, `BIZ-004`, 503), IFrame lifecycle (load/dispose/retry), and duplicate-click guards. Potential UX regressions for in-person/virtual and payment-confirm flows; Jitsi mocked in tests; no browser/live verification. | High (code diff); Medium (runtime behavior unverified) |
| **Other unrelated features** | None modified in working tree; 17 architecture docs and planning docs reference many modules (assistant, payment, wallet, ticket, etc.) but are documentation-only. Tracked stray file `tatus -sbgit status -sbgit status -sb` exists from history (not changed). | Low code risk; documentation statements may be stale/mixed-ref. | High |

**Mixed-scope changes flagged separately (not recommended for removal):**

1. `AppointmentDetailPage.tsx` / `AppointmentDetailPage.test.tsx`: JaaS join behavior also changes appointment-detail loading and the payment-confirm virtual appointment flow.
2. `SessionService.java`: JaaS disabled/response behavior also alters app appointment/session-link behavior (`updateLink`, `startIfScheduled` timing).
3. Architecture docs (`01`–`16`, `README`, `17-video-provider-architecture.md`, root docs): documentation spans all modules and Phases 1–4, with some claims tied to the mixed ref state.
4. `4ad5133` availability-slot changes (feature branch, not working tree): JaaS managed-room rule mixed with general slot validation/DTO changes.

---

## 9. Unknowns and Evidence Gaps

| Unknown | Why it matters | Needed evidence to resolve | Stage A or later? |
|---|---|---|---|
| Author/time/intent of the 31 uncommitted modifications and 13 unique untracked files | Provenance cannot be inferred from Git; affects ownership, review, and whether changes are approved drafts or abandoned work. | Author statements, editor history, or a controlled commit/PR review; Git has no record. | Stage A gap (cannot be resolved by read-only repo evidence alone); requires owner input. |
| Whether working-tree changes compile/pass tests | Current diff includes a known test-contract mismatch (`SessionServiceTest.readingInsideTheWindowStartsTheSession`) and frontend test changes; no test/build was run by Stage A rules. | Authorized build/test run in a later stage; saved Surefire only covers prior run (1 error, 40 skipped). | Later Phase 0 stage (Stage B or approved verification stage), not Stage A. |
| Why `SessionMeetingResponse.room` was renamed to `roomName` and whether other clients/contracts expect `room` | Breaking API field change; feature branch uses `room`; could break external/frontend consumers or branch integration. | Owner/API contract decision and consumer inventory; feature-branch reconciliation plan. | Stage A decision item; resolution later. |
| Whether `updateLink` should always refuse `422` even when JaaS is disabled, and whether disabled JaaS should be `503` vs legacy link | Directly drives test failure and feature-branch semantic conflict. | Owner product decision and PRD/JaaS contract confirmation; currently PRD does not explicitly define disabled-JaaS HTTP code in inspected requirements. | Stage A decision item; implementation later. |
| Whether `V43` should stay in working tree, be renumbered, or wait for feature-branch integration; actual database/Flyway state | Out-of-order risk vs tracked `V44`; `V43` unused by current code. | Database `flyway_schema_history` (not inspected), deployment state, and owner migration-numbering decision. | Decision Stage A; DB verification later. |
| Feature-branch tests/build status and runtime behavior | Branch has 11 concurrency tests (H2) and expanded E2E tests; none run in Stage A; branch differs from `main`/working tree contracts. | Authorized build/test run on feature branch in a separate stage; PostgreSQL environment for E2E. | Later stage, not Stage A. |
| Whether stashes are still needed or obsolete | Four old WIP stashes overlap feature-branch files (`@{2}`, `@{3}`) and one working-tree file (`@{1}`); accidental future apply could conflict or restore removed docs/features. | Owner review of stash contents and intent; stash not modified in Stage A. | Stage A documentation; disposal decision later. |
| Origin/approval status of untracked PRD, architecture, progress, testing strategy, deployment, audit docs | They are substantive planning/requirements documents with no Git history; some statements conflict with committed `main`/feature branch. | Owner confirmation of authoritative documents and which should be committed; PRD source-of-truth confirmation. | Stage A decision item; docs edits later. |
| Whether ignored local `.env`/`backend/.env` contain valid/test credentials or secrets | Needed later for environment readiness/JaaS E2E; Stage A prohibits reading/printing; not part of Git inventory. | Later authorized environment readiness check that inspects presence/shape only without printing secrets. | Later Phase 0 stage. |
| Whether full repository has other untracked/ignored build artifacts or local config | `git status` excludes ignored files; build outputs under `target/`/`node_modules/` exist but are ignored. | Controlled ignored-file inventory in a later stage if needed; not part of trackable disposition. | Later stage if required. |

---

## 10. Recommended Disposition Options (Informational Only — No Action Taken)

These options are for owner review. This report does not authorize or perform any of them.

### Option A — Keep working tree as one reviewed commit on `main` after resolving contract choices

- **Includes:** all 31 modified tracked files (JaaS behavior/API field rename/frontend join flow/tests) and selected untracked JaaS source/migration/docs.
- **Conditions before any action:** decide disabled-JaaS contract (`503` vs legacy link), fix/adapt `readingInsideTheWindowStartsTheSession` or production order, confirm `roomName` API rename, decide whether `V43` belongs on this branch, decide which docs/audit files to commit.
- **Risk:** API field rename and 503/updateLink changes are breaking/semantic; one test currently fails by source inspection/saved report; `V43` conflicts in numbering with tracked `V44` on an already-migrated DB. `INFERENCE` (Medium).

### Option B — Split working-tree disposition by scope

1. **JaaS runtime/API slice:** `SessionService`, `SessionController`, DTOs (`SessionInfoResponse`, `SessionMeetingResponse`), `JaasProperties`, `application.properties`, `.env.example`, backend tests, frontend join files and tests.
2. **Documentation slice:** 17 architecture docs + untracked `Architecture.md`, `Progress.md`, `Testing-Strategy.md`, `17-video-provider-architecture.md`, `docs/features/jaas-deployment.md`, `backend/docs/PRD.md`, `backend/docs/project_instructions.md` (after reconciling contradictory claims).
3. **Audit artifacts:** keep the three `PHASE-*` reports separate or untracked as agreed.
4. **Feature-branch orphan:** keep/decide `V43` only together with a concrete migration/feature disposition.
- **Benefit:** isolates breaking runtime changes from documentation and reduces review/regression surface. `INFERENCE` (High).

### Option C — Feature-branch disposition choices (separate from working tree)

- **C1: Do not integrate now; preserve branch as-is** until working tree contract is settled. Safest for avoiding semantic conflict; branch remains 2 ahead / 5 behind. `INFERENCE` (Medium-High).
- **C2: Rebase/cherry-pick as a stack (`dcc1c2e` then `4ad5133`)** after cleaning the working tree, with explicit resolution of: disabled-JaaS contract, `room` vs `roomName`, V43 vs V44 numbering, availability-slot validation scope, and five missing `main` commits. `INFERENCE` (Medium).
- **C3: Split `4ad5133`** into (a) room/lock hardening and (b) availability-slot validation/DTO changes, and review `dcc1c2e` separately as a feature (doctor call-start) because it adds new endpoints/response fields beyond the minimal Phase 1 stabilization list. `INFERENCE` (Medium).
- **Note:** `4ad5133` depends on `dcc1c2e` (linear history; tests use `CallState`/`callState` and branch `SessionServiceTest` structure), so it must not be applied alone. `VERIFIED` (High).

### Option D — Migration disposition choices

- **D1:** Keep `V44` on `main` and renumber the branch migration to a new version after `V44` (for example `V45__jaas_doctor_call_start.sql`) before integration, so databases already at `V44` can upgrade in order. `INFERENCE` (Medium-High).
- **D2:** Keep `V43` number only if owner confirms no affected database is at `V44` (or explicitly accepts Flyway out-of-order configuration, which is not present now). `INFERENCE` (Low-Medium).
- **D3:** Leave `V43` untracked/uncommitted until branch integration; current `main` code does not require it. `VERIFIED` (High for code not requiring it).

### Option E — Stash disposition

- **Leave all four stashes untouched for now** while Stage A/Phase 0 review continues. If later needed, inspect individually: `stash@{1}` file-overlap with current `application.properties` is in a different section; `stash@{2}`/`@{3}` overlap feature-branch paths and old bases; `stash@{2}` contains a generated `backend/src/test.zip`. `INFERENCE` (High).

---

## 11. Final Stage A Readiness Assessment

**Stage A status: COMPLETE as a read-only inventory and disposition report.**

- Reference baseline is **confirmed**: `main` == `origin/main` == `11eba3e1a14950e810b93d3604988e3271030eeb`; working tree has **31 modified tracked files, 14 untracked files (before this report), 0 staged changes**, and unstaged diff `31 files changed, 1321 insertions(+), 139 deletions(-)`. `VERIFIED` (High).
- **All 31 modified files are uncommitted working-tree changes with unique content**; none is a direct match to `main` or feature-branch commits. `VERIFIED` (High).
- **Only `V43__jaas_doctor_call_start.sql` is directly attributable** (byte-identical to `dcc1c2e`/feature branch); the remaining 13 untracked files have no Git history. `VERIFIED` (High).
- **Working-tree code is JaaS-focused but carries high-impact semantic changes** (disabled-JaaS 503 + start-order change + updateLink always-refuse, `meeting.room` → `meeting.roomName` breaking field rename, lazy frontend join + payment-confirm UI test flow change, known failing test). `VERIFIED` code/diff; runtime impact unverified because no tests/builds were permitted. `INFERENCE`/`UNKNOWN`.
- **Feature branch is diverged and semantically opposite on disabled-JaaS behavior**, missing five `main` commits, with migration ordering and mixed-scope availability-slot risks. No merge/rebase/cherry-pick is recommended without explicit owner decisions and conflict resolution. `INFERENCE` (Medium-High).
- **Four old stashes were inventoried and left untouched**; they are not part of the current working tree and have limited file-level overlap with current changes/branch paths. `VERIFIED` (High).
- **Safety/evidence limitations:** no tests or builds were run; no database contents were accessed; no `.env` values were read or printed; no branch/stash/working-tree modifications were made. Earlier saved test results (1 error, 40 skipped) remain `REPORTED`, not re-verified by execution. Deeper runtime, PostgreSQL, and JaaS environment checks belong to later approved Phase 0 stages, not Stage A.

**Stop point:** Stage A report delivered. Waiting for explicit review and approval before any subsequent stage. No repository cleanup, commit, cherry-pick, merge, rebase, migration change, or code fix is authorized by this report.
