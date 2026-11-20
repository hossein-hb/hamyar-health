# B2-09 — Doctor, Appointment, Session Type Tables

**Status:** Verified — the four tables are present in `db/migration/V1__init.sql`.

## Tables and their location in `V1__init.sql`

| Table | Line in `V1__init.sql` | Key attributes |
|---|---|---|
| `session_types` | 23 | `code` (PK), `display_name`; CHECK `IN_PERSON`, `VIRTUAL` |
| `doctors` | 60 | `user_id` (FK), `specialty_id` (FK), `license_number` (unique), `clinic_address`, `latitude`, `longitude` |
| `availability_slots` | 84 | `doctor_id` (FK), `start_at`, `end_at`, `session_type_code` (FK), `location_address`, `meeting_url`, `is_open`; EXCLUDE constraint `ex_slots_no_doctor_overlap` |
| `appointments` | 116 | `patient_id` (FK), `doctor_id` (FK), `slot_id` (FK), composite FK to slot, `status`, `rescheduled_from_id`; EXCLUDE constraints on doctor and patient overlap |

## Verification

- Migration `V1__init.sql` runs on a fresh database (tested in B2-02, 2026-11-13).
- `\dt` returns 20 tables, including all 4 tables above.
- The columns and constraints match `docs/B1-07-ERD.md` §3 (entity inventory) and §4 (Mermaid diagram).

## Consistency

- ERD: `docs/B1-07-ERD.md` (D5, D6, D7, D13)
- DDL: `db/init/001_schema.sql` (identical to `V1__init.sql`)
- Test plan: `docs/B1-16-test-plan.md` (DOC-001…DOC-009, APT-001…APT-017, SES-001…SES-011)
