# Cross-task verification and final review (B1-07, B1-15, B1-16) — schema v2

## 1. Alignment matrix

| Aspect | B1-07 ERD / SQL (v2) | B1-15 Docker | B1-16 Test plan (v2) | Consistent? |
|---|---|---|---|---|
| Database engine | PostgreSQL 16.14 (`btree_gist`, `TIMESTAMPTZ`, `EXCLUDE`), stated in the SQL header | `postgres:16-alpine` | Testcontainers `postgres:16-alpine` or `hamyar_test` DB in the same container | Yes |
| DB / user names | n/a | `hamyar` / `hamyar_user` | same names in all commands | Yes |
| Schema loading | `db/init/001_schema.sql`, `002_reference_data.sql` | mounted at `/docker-entrypoint-initdb.d` (first start only) | same files loaded into `hamyar_test` | Yes |
| Spring Boot service | n/a | optional `backend` profile (off by default, `DB_HOST=postgres`, `BACKEND_PORT`, `SPRING_PROFILES_ACTIVE=dev`; `application-dev.yml` not created yet, see B1-15 §6) | tests use `hamyar_test`/Testcontainers, never `hamyar` | Yes |
| Schema inventory (v2) | **20 tables**, **28 FK constraints**, **34 relationship lines**, **8 triggers**, **16 reference rows** (B1-07 §4, §10) | n/a | CAT-001…007 (`db/verify/003_catalog_check.sql`); 186 app/KPI test cases + 99 DB checks + 7 CAT checks | Yes |
| Booking / double booking | slots, `uq_appt_active_slot`, 3 exclusion constraints | n/a | DOC-002, APT-003/006/007/009, DB-005/012/013 | Yes |
| Reminder draft model | `status`, `source='AI_PARSED'`, `original_text`, `confirmed_at` | n/a | REM-007…013, REM-016 | Yes |
| Consent model | `notification_settings`, `reminders.notify_family`, `notification_deliveries` | n/a | FAM-001…012 | Yes |
| Family notification for a "selected event" (D12) | `reminders` with `source='APPOINTMENT'` + `notify_family`; no column on `appointments` | n/a | REM-017, FAM-006, APT-013 | Yes |
| Family contact has no account (D3) | `family_contacts` has no credential column | n/a | note in §5.3, AUTH-006, FAM-011 | Yes |
| Patient selects type by choosing a typed slot (D13) | `availability_slots.session_type_code` + address/URL | n/a | note in §5.5, SES-001/002, SES-011 | Yes |
| Consultation type switch | slot-based type | n/a | SES-008, SES-010 | Yes |
| Reminder to family contact is M:N (D14) | `notification_deliveries` | n/a | FAM-004/009/012 | Yes |
| Appointment reminders after reschedule/cancel | `reminders.appointment_id`, `source='APPOINTMENT'` | n/a | APT-013, APT-016, APT-017 (past-time edge case), WF-005…012 | Yes |
| Doctor-only data access and profile | `doctors.user_id`, `doctors.specialty_id` | n/a | DOC-008, DOC-009, AUTH-005 | Yes |
| ELDERLY role | `roles` row `ELDERLY` | n/a | AUTH-011, AUTH-010 | Yes |
| Non-functional (security, errors) | CHECKs, FK, hashed password column | health check, loopback port | SEC-001…004, ERR-001, PERF-*, USE-* | Yes |
| Dev data safety | n/a | `down -v` deletes the dev DB, documented | tests never use `hamyar`; `down -v` banned as a test reset; README (v1) warns about `002_concurrency_*.sql` | Yes |
| External services | AI/voice have no tables beyond `ai_assessments` | n/a | stubs/mocks; real LLM only for KPI 6 | Yes |
| **National ID (D15)** | `users.national_id`, `uq_users_national_id`, `ck_users_national_id` | n/a | NID-001…006, DB-036…039 | Yes |
| **Login security fields (D16)** | `users.last_login_at`, `failed_login_attempts`, `password_changed_at`, `ck_users_failed_logins` | n/a | SEC-005…007, DB-040…041 | Yes |
| **Doctor location (D17)** | `doctors.clinic_address`, `latitude`, `longitude`, `ck_doctors_*` | n/a | LOC-001…005, DB-042…046 | Yes |
| **Doctor reviews (D18)** | `doctor_reviews`, `fk_reviews_appointment`, `uq_reviews_appt_patient_doctor`, `ck_reviews_*`, trigger `tr_reviews_require_completed` | n/a | REV-001…006, DB-047…056 | Yes |
| **Medical documents and access log (D19)** | `medical_documents`, `document_access_logs`, `ck_meddocs_*`, triggers `tr_meddocs_*` | n/a | MDO-001…006, DAL-001…003, DB-057…068 | Yes |
| **Prescriptions (D20)** | `prescriptions`, `prescription_items`, `fk_presc_appointment`, `ck_presc_*`, `ck_pitems_*` | n/a | RXP-001…006, DB-069…077 | Yes |
| **Reminder actions (D22)** | `reminder_actions`, `fk_ractions_reminder`, `ck_ractions_action` | n/a | RAC-001…004, DB-078…081 | Yes |
| **Virtual sessions (D21)** | `virtual_sessions`, `uq_vsessions_appointment`, `ck_vsessions_*`, trigger `tr_vsessions_require_virtual` | n/a | VIR-001…006, DB-082…089 | Yes |
| **Audit log (D23)** | `audit_logs`, `fn_audit_row`, triggers `tr_audit_*` | n/a | AUD-001…005, DB-090…099 | Yes |
| **Schema inventory (counts)** | **20 tables, 28 FKs, 8 triggers, 16 reference rows** (B1-07 §4, §10) | n/a | CAT-001…007 (`db/verify/003_catalog_check.sql`) | Yes |

## 2. Checks completed

**Executed (real results, Windows + Docker Desktop, PostgreSQL 16.14):**
- `docker compose config` with and without `.env` (missing-password guard works); default services = `postgres` only, with `--profile backend` = `postgres` + `backend`.
- `up -d`, `ps` (healthy, bound to `127.0.0.1:5432`), `logs` (v1: 12 tables, 16 reference rows).
- Persistence: probe row survived `down` and `up -d --wait`. Reset: `down -v` then fresh init (v1: 12 tables, 0 users).
- **v1:** 35 constraint checks (`db/verify/001_constraints_check.sql` on schema v1) passed on each fresh initialisation.
- **v2 (2026-11-01):** 99 constraint checks (`db/verify/001_constraints_check.sql` on schema v2) and 7 catalog checks (`db/verify/003_catalog_check.sql`) **all PASSED** on PostgreSQL 16.14 in Docker (Windows).
  - 99+ `PASS: DB-0xx` notices, no `FAIL`.
  - 7 `PASS: CAT-00x` notices, no `FAIL`.
- Two-session concurrent booking on a disposable `hamyar_test` DB: one commit, one rejection by `ex_appt_no_doctor_overlap`; DB dropped afterwards. **v2 concurrency test (2026-11-01):** two simultaneous sessions booking the same slot — one committed, the other rejected by `ex_appt_no_doctor_overlap` (SQLSTATE 23P01); exactly 1 appointment row remained.
- Port conflict reproduced (`Bind for 127.0.0.1:5432 failed: port is already allocated`).
- `git check-ignore`: `.env` ignored, `.env.example` tracked; `.env` absent from `git status`.
- Mermaid diagram (v1): parsed by the `mermaid` library (type `er`, no error). 12 entities, all column names, and all PK/FK markers equal `information_schema`/`pg_constraint` (script comparison). Two real mismatches were found and fixed (see section 6).
- **v2 Mermaid diagram:** 20 entities, 34 relationship lines; the counts and the exact table list are asserted by `db/verify/003_catalog_check.sql` (CAT-001…007). Visual rendering in a browser is still open.
- Test plan integrity (v2): **186 application/KPI test cases** (136 original + 50 new in §5.9) + 99 DB checks + 7 CAT checks; no duplicate IDs; every row in §5.1–5.9 has the 12 required fields.

**Manual review:**
- v1: 12 tables with all 9 assigned entities mapped; 18 relationship rows = 18 diagram lines; text-booking threshold 8 of 9, voice 4 of 4, WF 10 of 12; KPIs 1–8 each have cases and a procedure; no application-level result is claimed.
- v2: 20 tables; 34 relationship rows = 34 diagram lines (28 FKs + 6 extra lines from 4 composite FKs); 8 triggers; 99 DB checks + 7 CAT checks; 186 app/KPI test cases; no application-level result is claimed.
- **No test result is claimed for any new §5.9 application case.** They are all `Not Run` until the backend exists. Database checks (DB-001…099 and CAT-001…007) and the concurrency test are the only v2 results recorded.

## 3. Corrections made during earlier review

1. The Compose `.env` check had run before `.env` existed; re-run in sequence.
2. BK threshold "7 of 9" (77.8%) corrected to 8 of 9.
3. REM-013 rewritten as a concrete four-reminder scenario.
4. B1-07 and B1-15 verification notes updated after DB-level concurrency, reset and port-conflict runs.
5. Test-case count corrected from "about 150" to the real count (136 in v1, 186 in v2).

## 4. Unresolved assumptions and known limitations

- REST endpoint names, delete-as-cancel for reminders, and the duplicate-submit response (409 vs idempotent 200) are proposals; the team must choose and rename in B1-16.
- Appointment reminder offsets (24 h and 1 h before `start_at`) are **provisional** and must be confirmed before Sprint 3. The past-time rule ("store only if `remind_at` is later than now") is a proposal tested by APT-017.
- `appointments.doctor_id/start_at/end_at` deliberately duplicate slot data (documented 3NF exception, protected by the composite FK).
- The example specialty list and auto-confirm choice are placeholders. Emergency phrases and reference specialties for KPI 6 must come from a medical advisor (`<EXPERT_CASE>`).
- The image tag `postgres:16-alpine` floats within major version 16 (run used 16.14).
- **v2 (D15–D25):** national ID is mandatory for all four roles (D15); doctor location uses the simple three-column form, not a separate table (D17); doctor reviews require a COMPLETED appointment and are one per appointment (D18); medical documents store an opaque `storage_key`, never a public URL (D19); prescriptions accept only DRAFT / ISSUED / CANCELLED (no DISPENSED) (D20); `virtual_sessions.recording_url` is reserved (D21); reminder actions are append-only (D22); audit rows are written by triggers and use `hamyar.user_id` for the actor (D23); two recommended tables (doctor_specialties, user_notification_preferences) were **deferred** with reasons (D25).
- **v2 limitations:** national-ID check-digit validation is not a DB rule (Spring Boot may add it); uploaded file antivirus/encryption is out of scope; audit is not tamper-proof (needs DB roles to REVOKE UPDATE/DELETE); `prescription_items` was added to the audit list even though the original request named only the header; `application-dev.yml` is not created yet; `recording_url` must stay NULL.
- **README.md was not updated for v2** (kept at v1). This is a documented limitation: the README still describes v1 (12 tables, 35 checks) and does not mention `003_catalog_check.sql`, v2 tables, or the new test cases. The team must either update the README before release or accept the discrepancy.
- **B1-15 §2 file tree** does not list `003_catalog_check.sql`; the file exists and is referenced in B1-16 §9 and this document, but the B1-15 tree was not changed.

## 5. Still requires real execution

- Visual rendering of the Mermaid diagram (https://mermaid.live) for v1 and v2.
- DBeaver/pgAdmin and Spring Boot connections; macOS/Linux runs; building the `backend` image.
- **v2 database checks:** ✅ **Done on 2026-11-01** — 99 constraint checks (DB-001…099) and 7 catalog checks (CAT-001…007) passed on PostgreSQL 16.14 in Docker (Windows). Results recorded in §6 of this document and §9 of B1-16.
- **v2 concurrency fixture:** ✅ **Done on 2026-11-01** — two simultaneous sessions booking the same slot: one committed, one rejected by `ex_appt_no_doctor_overlap`; exactly 1 appointment row remained.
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
| **V2-A** | Schema v2 adds 8 tables (`doctor_reviews`, `medical_documents`, `document_access_logs`, `prescriptions`, `prescription_items`, `reminder_actions`, `virtual_sessions`, `audit_logs`) and 2 columns on `users` + 3 on `doctors`; 20 tables, 28 FKs, 34 relationship lines, 8 triggers, 16 reference rows. D15–D25 documented in B1-07 §1. |
| **V2-B** | Test plan §5.9 adds 50 new cases (NID-*, SEC-005…007, LOC-*, REV-*, MDO-*, DAL-*, RXP-*, RAC-*, VIR-*, AUD-*); total = 186 app/KPI cases + 99 DB checks + 7 CAT checks. |
| **V2-C** | `db/verify/001_constraints_check.sql` extended to 99 checks (DB-036…099); `db/verify/003_catalog_check.sql` added (CAT-001…007); `002_concurrency_fixture.sql` updated with `national_id`. |
| **V2-D** | `docs/B1-16-test-plan.md` §9 and §10 updated for v2: DB-001…099 and CAT-001…007 are `Passed` (2026-11-01); all §5.9 application cases remain `Not Run`; acceptance criteria 6 and 7 added. |
| **V2-E** | `docs/B1-07-ERD.md` updated: D15–D25, 20-entity Mermaid diagram, 34 relationship rows, 3 documented 3NF exceptions, v2 verification checklist. |
| **V2-F** | `docs/B1-15-docker-setup.md` unchanged (Docker setup did not change in v2); a note in the SQL header that v1 volumes are not migrated by `001_schema.sql` (reset with `docker compose down -v`, dev DB only). |

## 7. Definition of Done (v2)

The v2 revision is considered **recorded** when:

1. ✅ `docker compose down -v` then `docker compose up -d --wait` has been run on the dev machine (2026-11-01).
2. ✅ `hamyar_test` has been created and `001_schema.sql` + `002_reference_data.sql` loaded (2026-11-01).
3. ✅ `db/verify/001_constraints_check.sql` prints 99+ `PASS: DB-0xx` notices and no `FAIL` (2026-11-01).
4. ✅ `db/verify/003_catalog_check.sql` prints 7 `PASS: CAT-00x` notices and no `FAIL` (2026-11-01).
5. ✅ `db/verify/002_concurrency_*.sql` on `hamyar_test` shows one commit and one rejection (2026-11-01).
6. ⏳ The Mermaid diagram has been pasted into https://mermaid.live without a syntax error (a screenshot is attached to the PR) — **still open**.
7. ✅ The results above are recorded in §2 of this document and §9 of B1-16.
8. ✅ All other v2 application-level tests remain `Not Run` (no backend exists) and this is stated explicitly.
