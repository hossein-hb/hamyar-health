# Cross-task verification and final review (B1-07, B1-15, B1-16)

## 1. Alignment matrix

| Aspect | B1-07 ERD / SQL | B1-15 Docker | B1-16 Test plan | Consistent? |
|---|---|---|---|---|
| Database engine | PostgreSQL 16.14 (`btree_gist`, `TIMESTAMPTZ`, `EXCLUDE`), stated in the SQL header | `postgres:16-alpine` | Testcontainers `postgres:16-alpine` or `hamyar_test` DB in the same container | Yes |
| DB / user names | n/a | `hamyar` / `hamyar_user` | same names in all commands | Yes |
| Schema loading | `db/init/001_schema.sql`, `002_reference_data.sql` | mounted at `/docker-entrypoint-initdb.d` (first start only) | same files loaded into `hamyar_test` | Yes |
| Spring Boot service | n/a | optional `backend` profile (off by default, `DB_HOST=postgres`, `BACKEND_PORT`, `SPRING_PROFILES_ACTIVE=dev`; `application-dev.yml` not created yet, see B1-15 section 6) | tests use `hamyar_test`/Testcontainers, never `hamyar` | Yes |
| Booking / double booking | slots, `uq_appt_active_slot`, 3 exclusion constraints | n/a | DOC-002, APT-003/006/007/009, DB-005/012/013 | Yes |
| Reminder draft model | `status`, `source='AI_PARSED'`, `original_text`, `confirmed_at` | n/a | REM-007…013, **REM-016** | Yes |
| Consent model | `notification_settings`, `reminders.notify_family`, `notification_deliveries` | n/a | FAM-001…012 | Yes |
| Family notification for a "selected event" (D12) | `reminders` with `source='APPOINTMENT'` + `notify_family`; no column on `appointments` | n/a | **REM-017**, FAM-006, APT-013 | Yes |
| Family contact has no account (D3) | `family_contacts` has no credential column | n/a | note in §5.3, AUTH-006, FAM-011 | Yes |
| Patient selects type by choosing a typed slot (D13) | `availability_slots.session_type_code` + address/URL | n/a | note in §5.5, SES-001/002, **SES-011** | Yes |
| Consultation type switch | slot-based type | n/a | SES-008, **SES-010** (IN_PERSON to VIRTUAL) | Yes |
| Reminder to family contact is M:N (D14) | `notification_deliveries` | n/a | FAM-004/009/012 | Yes |
| Appointment reminders after reschedule/cancel | `reminders.appointment_id`, `source='APPOINTMENT'` | n/a | APT-013, **APT-016**, **APT-017** (past-time edge case), WF-005…012 (reminder checks added) | Yes |
| Doctor-only data access and profile | `doctors.user_id`, `doctors.specialty_id` | n/a | **DOC-008**, **DOC-009**, AUTH-005 | Yes |
| ELDERLY role | `roles` row `ELDERLY` | n/a | **AUTH-011**, AUTH-010 | Yes |
| Non-functional (security, errors) | CHECKs, FK, hashed password column | health check, loopback port | **SEC-001…004, ERR-001**, PERF-*, USE-* | Yes |
| Dev data safety | n/a | `down -v` deletes the dev DB, documented | tests never use `hamyar`; `down -v` banned as a test reset; README warns about `002_concurrency_*.sql` | Yes |
| External services | AI/voice have no tables beyond `ai_assessments` | n/a | stubs/mocks; real LLM only for KPI 6 | Yes |

## 2. Checks completed

**Executed (real results, Windows + Docker Desktop, PostgreSQL 16.14):**
- `docker compose config` with and without `.env` (missing-password guard works); default services = `postgres` only, with `--profile backend` = `postgres` + `backend`.
- `up -d`, `ps` (healthy, bound to `127.0.0.1:5432`), `logs` (12 tables, 16 reference rows).
- Persistence: probe row survived `down` and `up -d --wait`. Reset: `down -v` then fresh init (12 tables, 0 users).
- 35 constraint checks (`db/verify/001_constraints_check.sql`) passed on each fresh initialisation and again after the header edit.
- Two-session concurrent booking on a disposable `hamyar_test` DB: one commit, one rejection by `ex_appt_no_doctor_overlap`; DB dropped afterwards.
- Port conflict reproduced (`Bind for 127.0.0.1:5432 failed: port is already allocated`).
- `git check-ignore`: `.env` ignored, `.env.example` tracked; `.env` absent from `git status`.
- Mermaid diagram: parsed by the `mermaid` library (type `er`, no error). Its 12 entities, all column names, and all PK/FK markers equal `information_schema`/`pg_constraint` (script comparison). Two real mismatches were found and fixed (see section 6).
- Test plan integrity (script): 136 unique ID rows, no duplicates, every row in §5.1-5.7 has 10 cells.

**Manual review:** 12 tables with all 9 assigned entities mapped; 18 relationship rows = 18 diagram lines; text-booking threshold 8 of 9, voice 4 of 4, WF 10 of 12; KPIs 1-8 each have cases and a procedure; no application-level result is claimed.

## 3. Corrections made during earlier review

1. The Compose `.env` check had run before `.env` existed; re-run in sequence.
2. BK threshold "7 of 9" (77.8%) corrected to 8 of 9.
3. REM-013 rewritten as a concrete four-reminder scenario.
4. B1-07 and B1-15 verification notes updated after DB-level concurrency, reset and port-conflict runs.
5. Test-case count corrected from "about 150" to the real count.

## 4. Unresolved assumptions and known limitations

- REST endpoint names, delete-as-cancel for reminders, and the duplicate-submit response (409 vs idempotent 200) are proposals; the team must choose and rename in B1-16.
- Appointment reminder offsets (24 h and 1 h before `start_at`) are **provisional** and must be confirmed before Sprint 3. The past-time rule ("store only if `remind_at` is later than now") is a proposal tested by APT-017.
- `appointments.doctor_id/start_at/end_at` deliberately duplicate slot data (documented 3NF exception, protected by the composite FK).
- The example specialty list and auto-confirm choice are placeholders. Emergency phrases and reference specialties for KPI 6 must come from a medical advisor (`<EXPERT_CASE>`).
- The image tag `postgres:16-alpine` floats within major version 16 (run used 16.14).
- Limitations: no backend/frontend yet; no DBeaver/pgAdmin test (procedure in B1-15 §8.1, `Not Run`); only Windows tested; Mermaid not viewed in a visual renderer; the `backend` Compose profile and the example Dockerfile were not built; application-level concurrency (APT-009) not run.

Resolved in this revision (no longer assumptions): family notification for appointments (D12), consultation type selection (D13), family contact without account (D3 + §5.3 note), M:N relationship handling (D14).

## 5. Still requires real execution

- Visual rendering of the Mermaid diagram (https://mermaid.live).
- DBeaver/pgAdmin and Spring Boot connections; macOS/Linux runs; building the `backend` image.
- Every test with status `Not Run` in B1-16 (API, unit, performance, usability, AI, voice, NFR, application-level concurrency) and all KPI measurements. Some also depend on a medical expert, an emergency-symptom list from a medical advisor, and at least 5 participants.
- Sprint 1 items outside these three tasks (user stories, use cases, wireframes) are not covered here.

## 6. Fixes applied in this revision

| Fix | Description |
|---|---|
| 1 | ERD decision D12: "selected event" family notification is covered by `reminders` with `source='APPOINTMENT'` and `notify_family=true`; no new column; tested by REM-017. |
| 2 | ERD decision D13 and note in test plan §5.5: patient selects the type by choosing a typed slot; type-on-appointment alternative rejected; SES-011 added. |
| 3 | Test plan §5.3 note: family contacts have no account, no login, outbound-only recipients. |
| 4 | Added AUTH-011, REM-016, REM-017, DOC-008, DOC-009, APT-016, APT-017, SES-010, SES-011. The requested AUTH-012 duplicates AUTH-010, so they were merged into AUTH-010 (now also covers PATIENT) and no AUTH-012 exists. |
| 5 | WF-005…WF-012 now check reminder cancellation and re-creation (provisional offsets). Success criterion unchanged. |
| 6 | APT-013 states the offsets are provisional; APT-017 covers reminder times in the past (proposed rule: skip). |
| 7 | This review updated (matrix rows, resolved assumptions, this section). |
| 8 | README: layout reference, warning for `002_concurrency_*.sql`, known limitations. B1-15: §8.1 DBeaver/pgAdmin procedure (`Not Run`), §8.2 limitations. |
| 9 | SQL header states target PostgreSQL 16.14 and that `btree_gist` is required (comment only; DDL unchanged, reloaded and re-tested). |
| 10 | Diagram vs. DDL verified by script. Found and fixed: `created_at`/`updated_at` missing from 8 entities, and `appointments.start_at/end_at` not marked FK (composite FK). Verification note added under the diagram. |
| A | B1-15 section 2 file tree now lists `002_concurrency_fixture.sql` and `002_concurrency_session.sql` (hamyar_test only). |
| B | `.env.example` documents `BACKEND_PORT` with a comment that it applies only to the `backend` profile (the variable itself was added earlier; comment reworded; section 4 of B1-15 matches). |
| C | B1-15 section 6 explains the Spring `dev` profile (documentation only; `application-dev.yml` is not created). |
| Extra | Added 5.8 non-functional cases (SEC-001…004, ERR-001); D14 (M:N reminder-contact); optional `backend` Compose profile with `depends_on: service_healthy`, `.env.example` `BACKEND_PORT`, example Dockerfile; sprint plan and fixtures updated. |
