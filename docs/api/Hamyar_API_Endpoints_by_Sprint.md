# Hamyar (Smart Health Assistant): REST API Endpoints by Sprint

Team ArcByte · K. N. Toosi University of Technology — **v2 (Final Approved Design – Implementation Ready)**

This revision is the companion of `B1-07-ERD.md` **schema v3**. Every entity, attribute, enum and rule below maps 1:1 to that schema (traceability in Appendix A). v2 was produced by the cross-document review against the Project Proposal and the MVP Scope, plus a competitor review of nobat.ir / پذیرش۲۴-style booking platforms, Zocdoc/Doctolib and Medisafe.

## Conventions

- **Base URL:** `/api/v1`
- **Auth:** JWT bearer token (Spring Security). **Roles: `PATIENT`, `ELDERLY`, `DOCTOR`, `ADMIN`.** Family members and caregivers are **contact records, not accounts** (ERD D3): the MVP family feature is opt-in outbound notification with consent; a family portal is a future enhancement. `PATIENT, ELDERLY` below means any authenticated non-doctor, non-admin user.
- **Format:** JSON. Audio uploads use `multipart/form-data`. Timestamps are ISO-8601 UTC (e.g. `2026-11-09T07:30:00Z`); dates are `YYYY-MM-DD`; the client shows them in Jalali. Database names are `snake_case`; JSON fields are the same names in `camelCase`, with two documented exceptions: `session_type_code` → `sessionType`, and a doctor’s `users.full_name` → `name` in doctor DTOs.
- **Error format:** `{ "timestamp", "status", "code", "message", "fieldErrors": [] }` — see Appendix B for the standard code table.
- **Pagination:** `?page=0&size=20&sort=field,asc`; list responses use the page envelope of Appendix C.
- **Tokens:** access token 15 min (stateless JWT), refresh token 7 days (stored hashed in `refresh_tokens`, rotated on refresh, revoked on logout/password change).
- **Safety rule:** AI endpoints only create **drafts**, **proposals** or **assessments**. Nothing is saved as a real reminder, appointment or prescription until a separate `confirm` call (FR-02, FR-04, FR-06).
- **Ownership rule:** Every `{id}` resource is checked so a user can only access their own data (NFR-02, NFR-04). Doctors see only their own appointments; family contacts have no login at all.
- **Priority:** Must / Should / Could.
- **Verification status of doctors:** only `VERIFIED` doctors appear in patient search and can publish slots or receive bookings; `PENDING` doctors may log in and edit their profile (FR-03, ERD D31).

### What changed in v2 (summary)

**Removed (33) with reasons** — full detail in the review report: password forgot/reset (no e-mail/SMS channel exists in the MVP); contact invitation accept, `linked-patients` ×3, `FAMILY`/`CAREGIVER` roles (family are contact records, ERD D3); `PUT /reminders/{id}/recipients` (per-reminder recipient targeting replaced by `notify_family` + per-contact settings, ERD D14); `GET/PUT /consents` (consent lives with the resource it governs: per-contact settings and per-appointment sharing); user-level `notification-settings` (deferred, ERD D25-I); `devices` ×2 (no real push in the MVP); `/search` (covered by `/doctors` + `/specialties`); `slots/block` (vacation management out of scope); `queue/today`, `appointments/upcoming`, `appointments/history` (filter recipes on existing lists); `no-show` (out of MVP scope); `ics` export (deferred); `dependants` ×4 (out of MVP scope, schema impact); `recording-consent` (recording explicitly out of scope, ERD D21); `audit-logs/me` (read-audit infrastructure does not exist; `audit_logs` is admin-only); doctor `report` + admin reports ×3, favorites ×3 (out of MVP scope, no schema).
**Added (3):** `PATCH /reminders/{id}/dismiss` (ERD D22 `DISMISS` action); `GET /admin/reviews` + `PATCH /admin/reviews/{id}/approve` (review moderation required by ERD D18).
**Restructured:** `POST /notifications/test` → `POST /contacts/{id}/test-notification`; `POST /appointments/{id}/reminders` → `PUT` (replace-the-set semantics); consents folded into contacts and appointment sharing; all enums aligned to ERD v3 (see Sprint 1).

## Sprint Overview

| Sprint | Week | Focus | Endpoint groups | Count |
|---|---|---|---|---|
| 1 | 1-2 | Requirements and design | API contract (OpenAPI draft), project skeleton, health check | 1 |
| 2 | 3-4 | Core product | Auth basics, profile and preferences, reminders, schedule | 18 |
| 3 | 5-6 | Integration | Drafts, notifications, contacts, doctors, slots, appointments, sessions, voice booking, admin verification and review moderation | 56 |
| 4 | 7-8 | Assessment, testing, polish | AI assessment and referral, test scenarios, privacy tools | 12 |

**Total: 87 endpoints** (v1 had 117; 33 removed, 3 added — see above).

---

## Sprint 1: Requirements and Initial Design (Week 1-2)

Sprint 1 has no business endpoints. The goal is the API contract and a runnable skeleton.


## Sprint 2: Core Product Development (Week 3-4)

**Output:** a runnable version for creating and managing reminders.

### 2.1 Authentication and Account (basic)

The proposal's feature list puts "User account and access" in Sprint 2, so basic register and login are here. Fine-grained access control and password change come in Sprint 3. Admin accounts are created by the seed script, not by an endpoint.

**Register — request fields**

| Field | Type | Required | Constraints |
|---|---|---|---|
| `email` | string | yes | valid e-mail, unique, stored lowercase |
| `password` | string | yes | ≥ 8 chars, at least one letter and one digit |
| `fullName` | string | yes | 1…100 chars |
| `nationalId` | string | yes | exactly 10 digits (Persian/Arabic-Indic digits normalised server-side); unique; **never returned by any response** (ERD D15) |
| `phone` | string | no | `^0\d{10}$` (Iranian) |
| `role` | string | yes | `PATIENT` or `ELDERLY` (doctors use 3.1.1; family members are contacts, not accounts) |
| `birthDate` | string | no | `YYYY-MM-DD`, in the past |

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 2.1.1 | POST | `/auth/register` | Register a patient or elderly user; returns tokens (auto-login) | Public | Must |
| 2.1.2 | POST | `/auth/login` | `{email, password}` → tokens + basic profile. 401 `AUTH-001` wrong credentials; 401 `AUTH-003` account locked (5 consecutive failures → 15 min via `users.locked_until`, ERD D16); 401 `AUTH-004` account disabled | Public | Must |
| 2.1.3 | POST | `/auth/refresh` | `{refreshToken}` → new token pair; the old refresh token is revoked (rotation). 401 `AUTH-002` invalid/expired/revoked | Public | Must |
| 2.1.4 | POST | `/auth/logout` | Revoke the given (or current) refresh token. 204 | Authenticated | Must |
| 2.1.5 | GET | `/users/me` | Current profile: `id, role, email, fullName, phone, birthDate, createdAt` (never `nationalId`) | Authenticated | Must |
| 2.1.6 | PUT | `/users/me` | Update `fullName`, `phone`, `birthDate` (e-mail and role are immutable) | Authenticated | Must |
| 2.1.7 | GET | `/users/me/preferences` | UI preferences: `fontSize` (`SMALL/MEDIUM/LARGE`), `simpleMode`, `voiceEnabled`, `highContrast` (NFR-01 elderly mode, ERD D28) | Authenticated | Must |
| 2.1.8 | PUT | `/users/me/preferences` | Update the four preference fields (whole-object PUT) | Authenticated | Must |

**Example: `POST /auth/register`**

```json
// Request
{
  "email": "ali@example.com",
  "password": "Secret1234",
  "fullName": "علی رضایی",
  "nationalId": "0012345678",
  "phone": "09121234567",
  "role": "ELDERLY",
  "birthDate": "1955-03-12"
}
// 201 Created
{
  "user": { "id": 42, "role": "ELDERLY", "fullName": "علی رضایی", "email": "ali@example.com" },
  "accessToken": "…", "tokenType": "Bearer", "expiresIn": 900,
  "refreshToken": "…"
}
// Errors: 409 BIZ-001 (email or nationalId already exists) · 422 VAL-010 (field validation, fieldErrors listed)
```

### 2.2 Reminders (FR-01)

**ReminderDTO** (used by create/edit/list/today): `id`, `title` (1…200), `description` (≤ 2000, optional), `remindAt` (ISO-8601, must be in the future → 422 `BIZ-010`), `type`, `repeatRule` (null = one-time), `status`, `source`, `notifyFamily` (default false), `appointmentId` (read-only, for appointment reminders), `overdue` (computed: `remindAt` in the past and status `CONFIRMED`), `createdAt`, `updatedAt`. Drafts additionally expose `originalText` and `needsConfirmation`.

**Repeat semantics (ERD D32):** a repeating reminder is **one row**; `remindAt` holds the next occurrence. `complete` on a repeating reminder advances `remindAt` to the next occurrence and logs a `DONE` action; on a one-time reminder it sets `status=COMPLETED` + `completedAt`. `snooze` shifts `remindAt` by N minutes (logs `SNOOZE`). `dismiss` skips the occurrence (repeating: advance; one-time: `status=CANCELLED`; logs `DISMISS`). `GET /reminders/today` computes occurrences from `remindAt` + `repeatRule`.

> **Implementation status (backend MVP).** This table is the original sprint plan. The served contract has no `POST /reminders`, no `PUT /reminders/{id}`, no `DELETE /reminders/{id}` and no `PATCH /reminders/{id}/snooze`: a reminder is created, re-timed and cancelled by the booking flow (`POST /appointments`). The user can read it, mark it done (2.2.6), dismiss it (2.2.8) or store its settings (`PATCH /reminders/{id}/lead-time`, API 2.2.10) — the on/off switch `active` and the offset as independent `hours` (0…24) and `minutes` (0…59), whose total stays inside 5…1440 minutes. `is_active`, `remind_before_hours` and `remind_before_minutes` are the stored columns (Migration `V17`); `leadTimeMinutes` in the responses remains their total. The consumed routes are listed in `backend/docs/backend-architecture/05-api-and-endpoints.md`.

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 2.2.1 | POST | `/reminders` | Create a reminder (title, remindAt, type, repeatRule?, notifyFamily?). 201 | Authenticated | Must |
| 2.2.2 | GET | `/reminders?from=&to=&status=&type=&page=&size=&sort=` | List own reminders (statuses `DRAFT`/`REJECTED` excluded — drafts have their own resource). 200 page envelope | Authenticated | Must |
| 2.2.3 | GET | `/reminders/today` | Today's occurrences for the home page (incl. computed repeats, each with `time` and status) | Authenticated | Must |
| 2.2.4 | GET | `/reminders/{id}` | Get one reminder (404 `RES-001` if not the owner's) | Authenticated | Must |
| 2.2.5 | PUT | `/reminders/{id}` | Edit title/description/remindAt/type/repeatRule/notifyFamily. 409 `BIZ-004` if status is `DRAFT` (use 3.2.4) | Authenticated | Must |
| 2.2.6 | PATCH | `/reminders/{id}/complete` | Mark as done per the repeat semantics above; returns the updated reminder | Authenticated | Must |
| 2.2.7 | PATCH | `/reminders/{id}/snooze` | Body `{ "minutes": 1…1440, default 10 }` → shifts `remindAt`, logs `SNOOZE` | Authenticated | Should |
| 2.2.8 | PATCH | `/reminders/{id}/dismiss` | Skip the current occurrence (see semantics); logs `DISMISS` (ERD D22) | Authenticated | Should |
| 2.2.9 | DELETE | `/reminders/{id}` | Hard delete (cascades actions and deliveries — personal convenience data, ERD §5). 204 | Authenticated | Must |

**Example: `POST /reminders`**

```json
// Request
{
  "title": "قرص فشار خون",
  "description": "بعد از صبحانه",
  "remindAt": "2026-11-07T04:30:00Z",
  "type": "MEDICATION",
  "repeatRule": "DAILY",
  "notifyFamily": true
}
// 201 Created
{
  "id": 11, "title": "قرص فشار خون", "description": "بعد از صبحانه",
  "remindAt": "2026-11-07T04:30:00Z", "type": "MEDICATION", "repeatRule": "DAILY",
  "status": "CONFIRMED", "source": "USER", "notifyFamily": true,
  "appointmentId": null, "overdue": false
}
```

### 2.3 Schedule

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 2.3.1 | GET | `/schedule?date=YYYY-MM-DD` | "My Schedule" (برنامه من) for one day: `{date, reminders: [...], appointments: [...]}` — reminders are that day's occurrences, appointments are the day's non-cancelled appointments. In Sprint 2 the appointments array is empty | Authenticated | Must |

### 2.4 Database tasks for doctors and appointments (no endpoints yet)

Migrate the full schema v3 (24 tables, ERD §11): `refresh_tokens`, `user_preferences`, `specialties`, `doctors` (incl. verification columns), `session_types` (incl. `BOTH`), `availability_slots`, `appointments` (incl. `session_type_code`, `assessment_id`, `share_summary_with_doctor`), `booking_proposals`, plus the ninth trigger, so Sprint 3 can start immediately.

**Sprint 2 exit check:** a user can register, log in, create, edit, complete and delete reminders, and see today's list.

---

## Sprint 3: Feature Completion and Integration (Week 5-6)

**Output:** an integrated version with core features plus the doctor, appointment and virtual/in-person session module.

### 3.1 Authentication and Account (completion)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.1.1 | POST | `/auth/doctor/register` | Register a doctor: register fields **plus** `specialtyId` (existing specialty), `licenseNumber` (unique, 5…20 chars), `bio?` (≤ 2000), `clinicAddress?`, `latitude?` (−90…90), `longitude?` (−180…180). Creates the account (role `DOCTOR`) and the profile with `verificationStatus=PENDING`. The doctor may log in and edit the profile but is hidden from search and cannot publish slots until `VERIFIED` (ERD D31). 409 `BIZ-001` email/nationalId/license taken | Public | Must |
| 3.1.2 | PUT | `/users/me/password` | `{currentPassword, newPassword}` → 204; revokes all refresh tokens; 401 `AUTH-001` wrong current password; 422 `VAL-010` weak new password | Authenticated | Should |
| 3.1.3 | DELETE | `/users/me` | Account removal (privacy). If the user has no doctor profile, appointments (as patient or canceller), slots, reviews (written or approved), documents (uploaded or accessed), prescriptions or audit entries → hard delete (cascades reminders, contacts, assessments, proposals, notifications, tokens). Otherwise → deactivate (`isActive=false`), revoke tokens, purge convenience data; medical/booking records remain for integrity (ERD §5). 204 | Authenticated | Should |

*Password forgot/reset is not in the MVP: there is no e-mail/SMS channel to deliver a reset token (out of MVP scope). It is a future enhancement.*

### 3.2 Smart Text and Voice Requests (FR-02)

A draft is a `reminders` row with `status=DRAFT`, `source=AI_PARSED` (ERD D8) — same ReminderDTO, never counted as a real reminder.

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.2.1 | POST | `/requests/text` | Body `{ "text": 1…1000 chars }` → parses a **draft** (persisted, `originalText` = input) and returns it. If the LLM is unavailable, rule-based parsing is used (proposal fallback). 201 | Authenticated | Should |
| 3.2.2 | POST | `/requests/voice` | `multipart/form-data`: `audio` (webm/wav/mp3, ≤ 10 MiB) → speech-to-text → transcript + persisted draft. 413 `VAL-003` too large; 415 `VAL-002` unsupported type. 201 | Authenticated | Should |
| 3.2.3 | GET | `/drafts/{id}` | View one draft (owner only). 409 `BIZ-004` if already confirmed/rejected | Authenticated | Should |
| 3.2.4 | PUT | `/drafts/{id}` | Edit the draft before confirming (title, remindAt, type, repeatRule, notifyFamily). 200 | Authenticated | Should |
| 3.2.5 | POST | `/drafts/{id}/confirm` | Confirm: `status=CONFIRMED`, `confirmedAt=now()` → 201 returns the real reminder. 409 `BIZ-004` if not `DRAFT` | Authenticated | Should |
| 3.2.6 | DELETE | `/drafts/{id}` | Reject the draft: `status=REJECTED` (soft, kept for AI-quality analysis). 204 | Authenticated | Should |

**Example: `POST /requests/text`**

```json
// Request
{ "text": "فردا ساعت ۸ صبح قرص فشار خون بخورم" }
// 201 Created
{
  "id": 41,
  "title": "قرص فشار خون",
  "type": "MEDICATION",
  "remindAt": "2026-11-07T04:30:00Z",
  "repeatRule": null,
  "status": "DRAFT",
  "source": "AI_PARSED",
  "notifyFamily": false,
  "originalText": "فردا ساعت ۸ صبح قرص فشار خون بخورم",
  "needsConfirmation": true
}
```

### 3.3 Notifications, Contacts and Consent (NFR-02)

**NotificationDTO:** `id`, `type` (enum, Sprint 1), `title` (≤ 200), `body` (≤ 1000), `entityType?` (`REMINDER` / `APPOINTMENT` / `DOCTOR`), `entityId?`, `isRead`, `createdAt`.

**ContactDTO:** `id`, `fullName` (1…100), `relationship` (free text, ≤ 50), `phone?` (`^0\d{10}$`), `email?`, and its `settings`: `channel` (`SMS` requires `phone`, `EMAIL` requires `email` — 422 `BIZ-010` otherwise), `isEnabled` (default true), `notifyReminders`, `notifyAppointments`, `includeDetails`. Consent is given by the patient when they enable a contact (`consentGivenAt`); disabling sets `consentRevokedAt` (ERD D4). In the MVP the outbound send is **simulated** and recorded in `notification_deliveries` (no real SMS/push).

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.3.1 | GET | `/notifications?unreadOnly=&page=&size=` | Own in-app notification feed, newest first | Authenticated | Should |
| 3.3.2 | PATCH | `/notifications/{id}/read` | Mark one as read. 200 | Authenticated | Should |
| 3.3.3 | POST | `/notifications/read-all` | Mark all as read. 204 | Authenticated | Could |
| 3.3.4 | POST | `/contacts` | Add a family member / caregiver contact with its notification settings (this **is** the consent step). 201 | Authenticated | Should |
| 3.3.5 | GET | `/contacts` | List contacts with settings. 200 | Authenticated | Should |
| 3.3.6 | PUT | `/contacts/{id}` | Update contact fields and/or settings; setting `isEnabled=false` revokes consent. 200 | Authenticated | Should |
| 3.3.7 | DELETE | `/contacts/{id}` | Remove the contact and revoke access (cascades settings and delivery log). 204 | Authenticated | Should |
| 3.3.8 | POST | `/contacts/{id}/test-notification` | Send the MVP test notification: simulates the outbound send to the contact and creates a `TEST` in-app notification for the user (MVP scope: “a test notification”). **No `notification_deliveries` row is written**: that table requires a reminder (`reminder_id NOT NULL`, ERD D14). 200 | Authenticated | Should |

*Removed in v2: invitation acceptance (family have no accounts), per-reminder recipients, the generic consents registry (consent now lives with the contact settings and per-appointment sharing), user-level notification settings, device registration. See "What changed in v2".*

**Example: `POST /contacts`**

```json
// Request
{
  "fullName": "مریم رضایی",
  "relationship": "دختر",
  "phone": "09123334455",
  "settings": { "channel": "SMS", "isEnabled": true, "notifyReminders": true, "notifyAppointments": true, "includeDetails": false }
}
// 201 Created
{
  "id": 5, "fullName": "مریم رضایی", "relationship": "دختر", "phone": "09123334455", "email": null,
  "settings": { "channel": "SMS", "isEnabled": true, "consentGivenAt": "2026-11-06T09:12:00Z",
                "notifyReminders": true, "notifyAppointments": true, "includeDetails": false }
}
```

### 3.4 Specialties, Doctors and Availability (FR-03)

**Patient side**

**DoctorPublicDTO:** `id`, `name`, `specialty {id, name}`, `bio?`, `clinicAddress?`, `ratingAverage?` (approved reviews only, ERD D18), `ratingCount?`, `isAcceptingBookings`, `distanceKm?` (only in `/doctors/nearby`).

**SlotPublicDTO:** `id`, `startAt`, `endAt`, `sessionType` (`VIRTUAL` / `IN_PERSON` / `BOTH`), `locationAddress?` (shown for `IN_PERSON`/`BOTH`), `isBookable` (open ∧ future ∧ no active appointment). **`meetingUrl` is never exposed here** — only via 3.5.9, to the two parties, inside the time window (NFR-04).

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.4.1 | GET | `/specialties` | List medical specialties (`id`, `name`) | Authenticated | Must |
| 3.4.2 | GET | `/doctors?specialtyId=&sessionType=&name=&date=&page=&size=` | Search **VERIFIED** doctors. `sessionType` matches doctors having an open future slot of that type (`BOTH` slots match both). `date=YYYY-MM-DD` requires an open slot that day. Each item carries `firstAvailableSlot` (earliest bookable window, server-computed) or `null`. 200 page envelope | Authenticated | Must |
| 3.4.3 | GET | `/doctors/{id}` | Doctor public profile (VERIFIED only; 404 otherwise, ERD D31) | Authenticated | Must |
| 3.4.4 | GET | `/doctors/{id}/slots?from=&to=&sessionType=&includeUnavailable=` | Slots (`from`/`to` default today…+14d) with `status`: `AVAILABLE`, `BOOKED`, `UNAVAILABLE` or `PAST`; `isBookable` is true only for `AVAILABLE`. Default returns bookable windows only; `includeUnavailable=true` also returns booked/closed/past ones so a booking screen can show them as non-selectable. `sessionType` filter: exact match **or** `BOTH`. Response excludes `meetingUrl` and any patient data | Authenticated | Must |
| 3.4.5 | GET | `/doctors/{id}/next-available?sessionType=` | Earliest open slot of the type (used by the voice assistant). 200 or 204 when none | Authenticated | Should |
| 3.4.6 | GET | `/doctors/nearby?lat=&lng=&radiusKm=` | VERIFIED doctors with coordinates and ≥ 1 future open `IN_PERSON`/`BOTH` slot, within `radiusKm` (default 10, max 100), sorted by distance (ERD D17) | Authenticated | Could |

**Doctor panel**

**DoctorOwnDTO:** DoctorPublicDTO **plus** `email`, `licenseNumber`, `verificationStatus`, `verifiedAt?`, `rejectionReason?`, `latitude?`, `longitude?`.

**SlotOwnDTO:** SlotPublicDTO **plus** `meetingUrl?` (visible to its doctor), `isOpen`, `bookedAppointmentId?`.

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.4.7 | GET | `/doctors/me/profile` | Own profile incl. verification status | DOCTOR | Must |
| 3.4.8 | PUT | `/doctors/me/profile` | Update `specialtyId`, `bio`, `clinicAddress`, `latitude`, `longitude` (both-or-neither), `isAcceptingBookings`. 200 | DOCTOR | Must |
| 3.4.9 | POST | `/doctors/me/slots` | Add a visit time: `{startAt, endAt, sessionType, locationAddress?, meetingUrl?}` — `IN_PERSON` ⇒ address; `VIRTUAL` ⇒ `https://` URL (auto-generated Jitsi link if omitted); `BOTH` ⇒ address (URL auto-generated). 409 `BIZ-003` overlap with own open slots; 403 `AUTH-011` if not VERIFIED. 201 | DOCTOR | Must |
| 3.4.10 | POST | `/doctors/me/slots/bulk` | Recurring weekly availability: `{dayOfWeek (MON…SUN), startTime "HH:mm", endTime "HH:mm", sessionType, locationAddress?/meetingUrl?, effectiveFrom, effectiveTo?}` → generates concrete slots, skipping conflicts; returns `{createdCount, skippedConflicts}`. 201 | DOCTOR | Should |
| 3.4.11 | GET | `/doctors/me/slots?from=&to=&onlyOpen=` | List own slots (SlotOwnDTO) | DOCTOR | Must |
| 3.4.12 | PUT | `/doctors/me/slots/{slotId}` | Edit a slot. **Times and sessionType are immutable while an active appointment references the slot** (409 `BIZ-004`; the composite FK also blocks time changes in the DB, but `sessionType` is guarded by the application only — ERD §6). `locationAddress`, `meetingUrl` (`https://`) and `isOpen` are always editable — closing a slot stops new bookings without touching existing ones. 200 | DOCTOR | Must |
| 3.4.13 | DELETE | `/doctors/me/slots/{slotId}` | Remove a slot. 409 `BIZ-004` if any appointment references it (hint: cancel appointments or set `isOpen=false`); otherwise 204 (proposals referencing it keep it NULL, ERD D27) | DOCTOR | Must |
| 3.4.14 | GET | `/doctors/me/appointments?date=&status=&sessionType=&page=` | Own appointments, filters on status/sessionType/date | DOCTOR | Must |
| 3.4.15 | GET | `/doctors/me/appointments/{id}/patient-summary` | The patient's shared assessment summary — **only if** the appointment has `assessmentId` and `shareSummaryWithDoctor=true` (NFR-03). 403 `AUTH-011` when not shared | DOCTOR | Should |

*Removed in v2: `/search` (covered by 3.4.1/3.4.2), `slots/block` (vacation management), `queue/today` (use 3.4.14 with `date=today`).*

### 3.5 Appointments and Sessions (FR-06, FR-07, NFR-04)

**AppointmentDTO** (projection depends on caller — patient sees doctor info, doctor sees patient info): `id`, `doctor {id, name, specialty}`, `patient {id, name}` (doctor view), `startAt`, `endAt`, `sessionType`, `status`, `reason?` (patient-entered, ≤ 500), `assessmentShared` (bool, read-only), `rescheduledFromId?`, `cancelledAt?`, `cancelledBy?`, `cancellationReason?`, `createdAt`. The address / join URL are **not** part of the DTO — they come from 3.5.9 only.

**Booking rules (shared by 3.5.1/3.5.2/3.6.4):** the slot must exist, be open, belong to the given doctor, start in the future and have no active appointment (else 409 `BIZ-002`); `sessionType` is required when the slot is `BOTH` and must be `IN_PERSON`/`VIRTUAL`; a typed slot fixes the type (422 `BIZ-010` on mismatch). One transaction books the slot; DB exclusion constraints are the final guard against double booking (ERD §7). Booking a VIRTUAL appointment also creates the `virtual_sessions` row (`SCHEDULED`, ERD D21), creates reminder rows (`source=APPOINTMENT`, `type=APPOINTMENT`, default offsets 1440/60 minutes, `notifyFamily` as chosen — ERD D12), and creates an `APPOINTMENT_BOOKED` notification for both parties.

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.5.1 | POST | `/appointments/preview` | Validate slot + type, return the **summary** without side effects: doctor, time, sessionType, `attendance` (`{method: VIDEO, joinUrlAvailableFrom}` for virtual, `{method: IN_PERSON, locationAddress}` for in-person), assessment-sharing state, planned reminder offsets. 200 | Authenticated | Must |
| 3.5.2 | POST | `/appointments` | Final booking after the user confirms the summary. Body: `{doctorId, slotId, sessionType?, assessmentId?, shareSummaryWithDoctor?, notifyFamily?, reminderOffsetsMinutes?}` (offsets: positive ints ≤ 43200, default `[1440, 60]`; `assessmentId` must be the caller's own → 422). 201 + created reminder ids | Authenticated | Must |
| 3.5.3 | GET | `/appointments?status=&from=&to=&page=&size=` | Own appointments. Recipes: upcoming = `?status=CONFIRMED&from=now`; history = `?status=COMPLETED,CANCELLED&to=now` | Authenticated | Must |
| 3.5.4 | GET | `/appointments/{id}` | Details (patient of the appointment or its doctor only) | Authenticated | Must |
| 3.5.5 | PATCH | `/appointments/{id}/reschedule` | Body `{slotId, sessionType?}` (patient or doctor). Semantics (ERD D7): old → `CANCELLED` (`cancellationReason="RESCHEDULED"`), new appointment created with `rescheduledFromId` and inherited assessment link/flags; appointment reminders re-created for the new time. 200 returns the new appointment | Authenticated | Must |
| 3.5.6 | PATCH | `/appointments/{id}/cancel` | Body `{reason? ≤ 500}` (patient or doctor). Allowed while `PENDING/CONFIRMED` and before `startAt`; sets `cancelledAt/by/reason`; cancels the appointment's reminder rows and the virtual session; notifies both parties. 200 | Authenticated | Must |
| 3.5.7 | PATCH | `/appointments/{id}/complete` | Doctor marks the visit `COMPLETED` (only from `CONFIRMED`, only when `startAt ≤ now` — else 422 `BIZ-010`); ends the virtual session. 200 | DOCTOR | Should |
| 3.5.8 | PUT | `/appointments/{id}/share-summary` | Body `{assessmentId?, shareSummaryWithDoctor}` (PATIENT/ELDERLY only; `assessmentId` must be own and replaces the link). 200 | PATIENT, ELDERLY | Should |
| 3.5.9 | GET | `/appointments/{id}/session` | Attendance details — **only to the patient and the doctor of this appointment**. `IN_PERSON` → `{sessionType, locationAddress, startAt, endAt, status}`. `VIRTUAL` → adds `joinUrl`, available from `startAt − 15 min` until `endAt` (403 `AUTH-012` before the window with `availableFrom` in the message). First fetch inside the window marks the virtual session `IN_PROGRESS` (ERD D21) | Authenticated (party) | Must |
| 3.5.10 | PUT | `/appointments/{id}/session/link` | Doctor replaces the video link: body `{joinUrl}` (`https://`, ≤ 500) → writes the **slot's** `meetingUrl` (ERD D5/D13; only while the appointment is active and virtual). When a virtual slot's appointment is cancelled, the app regenerates an auto-generated Jitsi room so a rebooking patient never receives the old URL (NFR-04). 200 | DOCTOR | Should |
| 3.5.11 | PUT | `/appointments/{id}/reminders` | Set the appointment's reminder offsets: body `{offsetsMinutes: [positive ints ≤ 43200], notifyFamily?}` → cancels the old `source=APPOINTMENT` rows and creates new ones (ERD D12). 200 returns the reminder rows | Authenticated (patient) | Should |

*Removed in v2: `upcoming`/`history` (filter recipes on 3.5.3), `no-show` (deferred), `recording-consent` (recording out of scope, ERD D21), `ics` export (deferred), `dependants` (out of MVP scope).*

**Example: `POST /appointments/preview` → `POST /appointments`**

```json
// POST /appointments/preview — Request
{ "doctorId": 12, "slotId": 345, "sessionType": "VIRTUAL" }
// 200 OK
{
  "doctor": { "id": 12, "name": "دکتر مریم احمدی", "specialty": { "id": 4, "name": "قلب و عروق" } },
  "slot": { "id": 345, "startAt": "2026-11-09T07:30:00Z", "endAt": "2026-11-09T08:00:00Z" },
  "sessionType": "VIRTUAL",
  "attendance": { "method": "VIDEO", "joinUrlAvailableFrom": "2026-11-09T07:15:00Z" },
  "assessmentShared": false,
  "reminderOffsetsMinutes": [1440, 60],
  "notifyFamily": false
}

// POST /appointments — Request
{
  "doctorId": 12, "slotId": 345, "sessionType": "VIRTUAL",
  "assessmentId": 77, "shareSummaryWithDoctor": true,
  "notifyFamily": true, "reminderOffsetsMinutes": [1440, 60]
}
// 201 Created
{
  "id": 501, "status": "CONFIRMED", "sessionType": "VIRTUAL",
  "doctor": { "id": 12, "name": "دکتر مریم احمدی" },
  "startAt": "2026-11-09T07:30:00Z", "endAt": "2026-11-09T08:00:00Z",
  "assessmentShared": true, "rescheduledFromId": null,
  "reminderIds": [61, 62]
}
// Errors: 409 BIZ-002 slot already booked · 409 BIZ-003 overlap · 422 BIZ-010 type mismatch / past slot / foreign assessmentId
```

### 3.6 Voice Assistant Booking (FR-04)

**ProposalDTO** (persisted resource, ERD D27): `id`, `status` (`DRAFT/CONFIRMED/REJECTED/EXPIRED`), `specialty?`, `doctor?`, `slot? {id, startAt, endAt}`, `sessionType?`, `assessmentId?`, `appointmentId?`, `createdAt`.

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.6.1 | POST | `/voice-assistant/appointments` | Body `{text}` **or** multipart `audio`. Speech-to-text → intent → a persisted **proposal** (DRAFT). If a concrete suggestion is found it is pre-filled (doctor, slot, type); otherwise only `specialty` is set and the client refines it via 3.6.3. 201 returns `{transcript?, proposal}`; a proposal is always created so the flow is resumable | Authenticated | Should |
| 3.6.2 | GET | `/voice-assistant/appointments/{proposalId}` | View a proposal. Proposals whose slot's `startAt` has passed are lazily marked `EXPIRED` | Authenticated | Should |
| 3.6.3 | PUT | `/voice-assistant/appointments/{proposalId}` | Refine the proposal: `{doctorId?, slotId?, sessionType?}` — validated together (slot belongs to doctor, open, future, type compatible; 422/409 as in 3.5). 200 | Authenticated | Should |
| 3.6.4 | POST | `/voice-assistant/appointments/{proposalId}/confirm` | Body `{shareSummaryWithDoctor?}` (assessment link inherited from the proposal). Re-validates the slot (409 `BIZ-002` if taken — the proposal stays `DRAFT` so the user can pick another slot), then books exactly as 3.5.2 and marks the proposal `CONFIRMED` + `appointmentId`. 201 returns the appointment | Authenticated | Should |
| 3.6.5 | DELETE | `/voice-assistant/appointments/{proposalId}` | Discard: `status=REJECTED`. 204 | Authenticated | Should |

**Example: `POST /voice-assistant/appointments`**

```json
// Request
{ "text": "یه نوبت قلبی این هفته می‌خوام" }
// 201 Created
{
  "transcript": "یه نوبت قلبی این هفته می‌خوام",
  "proposal": {
    "id": 9, "status": "DRAFT",
    "specialty": { "id": 4, "name": "قلب و عروق" },
    "doctor": { "id": 12, "name": "دکتر مریم احمدی" },
    "slot": { "id": 345, "startAt": "2026-11-09T07:30:00Z", "endAt": "2026-11-09T08:00:00Z" },
    "sessionType": "VIRTUAL",
    "assessmentId": null, "appointmentId": null
  }
}
```

### 3.7 Admin (verification, reference data, moderation)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.7.1 | GET | `/admin/doctors?status=&page=&size=` | Doctors by verification status (e.g. `PENDING`); includes license and profile data | ADMIN | Must |
| 3.7.2 | PATCH | `/admin/doctors/{id}/verify` | Approve: `verificationStatus=VERIFIED`, `verifiedAt=now()`; allowed from `PENDING` **or** `REJECTED` (correction path); notifies the doctor (`DOCTOR_VERIFIED`). 200 | ADMIN | Must |
| 3.7.3 | PATCH | `/admin/doctors/{id}/reject` | Body `{reason ≤ 500}` → `REJECTED` + `rejectionReason`; notifies the doctor (`DOCTOR_REJECTED`). 200 | ADMIN | Must |
| 3.7.4 | PATCH | `/admin/users/{id}/status` | Body `{isActive}` enable/disable (cannot target own account — 422). 200 | ADMIN | Should |
| 3.7.5 | POST | `/admin/specialties` | Body `{name ≤ 100}` → 201; 409 `BIZ-001` duplicate | ADMIN | Should |
| 3.7.6 | PUT | `/admin/specialties/{id}` | Rename. 200 | ADMIN | Should |
| 3.7.7 | GET | `/admin/reviews?isApproved=&page=&size=` | Review moderation queue (ERD D18). 200 | ADMIN | Could |
| 3.7.8 | PATCH | `/admin/reviews/{id}/approve` | `isApproved=true`, `approvedBy=admin` → the review becomes public. There is intentionally **no reject state**: a rejected review simply stays unapproved. 200 | ADMIN | Could |

**Sprint 3 exit check:** a patient can book a virtual and an in-person appointment (including on a `BOTH` slot) with confirmation, a doctor can manage slots and see bookings, and the designated contact receives only the notifications the patient consented to.

---

## Sprint 4: Testing, Bug Fixing and Deployment (Week 7-8)

**Output:** the final demo version, test report and documentation, plus the trial AI assessment and specialist referral.

### 4.1 AI Initial Assessment and Referral (FR-05, NFR-03)

**AssessmentDTO:** `id`, `text` (own view), `suggestedSpecialty {specialtyId, name}`, `isEmergency`, `emergencyMessage?`, `disclaimer` (always returned), `nextStepSuggestion` (`BOOK_APPOINTMENT` / `EMERGENCY_CARE` / `NONE`), `usefulnessRating?` (1–5, null until rated), `createdAt`. One suggested specialty per assessment is stored (ERD D33); no confidence score is stored — the rule-based fallback cannot produce a meaningful value.

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 4.1.1 | POST | `/assessments` | Body `{ "text": 1…2000 }` → assessment (persisted: `symptom_text`, suggested specialty, emergency flag, engine). 201 | Authenticated | Should |
| 4.1.2 | POST | `/assessments/voice` | multipart `audio` (≤ 10 MiB) → transcript + assessment. 201 | Authenticated | Should |
| 4.1.3 | GET | `/assessments?page=&size=` | History of own assessments | Authenticated | Should |
| 4.1.4 | GET | `/assessments/{id}` | One assessment (owner only) | Authenticated | Should |
| 4.1.5 | POST | `/assessments/{id}/book` | Turn the suggested specialty into a **booking proposal** (`specialty` pre-filled, `assessmentId` linked) and continue in the 3.6 flow. 201 returns the proposal | Authenticated | Should |
| 4.1.6 | POST | `/assessments/{id}/feedback` | Body `{ "rating": 1…5 }` → stores `usefulness_rating` (supports the KPI-6 review). 409 `BIZ-004` if already rated. 200 | Authenticated | Should |
| 4.1.7 | DELETE | `/assessments/{id}` | Delete stored health information (privacy, NFR-02): cascades; appointments referencing it keep their row with `assessmentId=null` (ERD D33). 204 | Authenticated | Should |

**Example response: `POST /assessments`**

```json
{
  "id": 77,
  "suggestedSpecialty": { "specialtyId": 4, "name": "قلب و عروق" },
  "isEmergency": true,
  "emergencyMessage": "علائم شما ممکن است فوری باشد؛ لطفاً بلافاصله با اورژانس ۱۱۵ تماس بگیرید یا به نزدیک‌ترین مرکز اورژانس مراجعه کنید.",
  "disclaimer": "این ارزیابی صرفاً راهنمایی اولیه است و جایگزین تشخیص پزشک نیست.",
  "nextStepSuggestion": "EMERGENCY_CARE",
  "usefulnessRating": null
}
```

When warning signs are detected, `isEmergency` is `true`, `nextStepSuggestion` is `EMERGENCY_CARE` and the message directs the user to emergency services (115) or a doctor. The disclaimer is **always** returned (NFR-03).

### 4.2 Testing and Admin Support

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 4.2.1 | GET | `/admin/assessment-scenarios` | Test scenarios for assessment-accuracy checks (KPI 6): a **static** JSON served from the classpath (`{scenarioId, inputText, expectedSpecialtyId, expectedEmergency}`) — no table, no state | ADMIN | Must |

### 4.3 Privacy and Trust Extras (optional)

Reviews are backed by ERD D18 (moderated, one per completed appointment); if time is short, drop 4.3.2–4.3.4 first — it does not affect the success criteria.

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 4.3.1 | GET | `/users/me/data-export` | Export the user's own data as JSON (profile, preferences, reminders, contacts, appointments, assessments, proposals, notifications) — NFR-02 | Authenticated | Could |
| 4.3.2 | POST | `/appointments/{id}/review` | Body `{rating: 1…5, comment? ≤ 2000}` — only the patient of a **COMPLETED** appointment (trigger-enforced), one review per appointment (409 `BIZ-001` duplicate; 422 `BIZ-010` if not completed). Created with `isApproved=false` (moderation) | PATIENT, ELDERLY | Could |
| 4.3.3 | GET | `/doctors/{id}/reviews?page=` | Public reviews of a VERIFIED doctor — **approved reviews only**, newest first | Authenticated | Could |
| 4.3.4 | DELETE | `/reviews/{id}` | Delete own review (the average recomputes). 204 | Authenticated | Could |

*(Review moderation endpoints 3.7.7/3.7.8 complete this feature.)*

### 4.4 Sprint 4 Non-endpoint Tasks

- [ ] Unit tests with at least 70% coverage on the reminders service
- [ ] API tests: 95% of main API calls under 1 second
- [ ] Permission checks: every `{id}` endpoint rejects other users' data (incl. doctor isolation)
- [ ] Booking scenarios: virtual and in-person (incl. `BOTH` slot with each concrete type), reschedule, cancel, double-booking attempt (HTTP 409)
- [ ] Assessment test set reviewed by a medical expert (at least 70% correct specialty — scenarios from 4.2.1)
- [ ] Voice and text booking test set (at least 80% correct — proposals vs. resulting appointments)
- [ ] Usability test with at least 5 pilot users
- [ ] Run guide, test report and presentation

---

## Later or Commercial Phase (not in the 4 sprints)

Deferred with the schema/upgrade path noted in the review report; the first block is already **schema-ready** (ERD v2 change request):

| Method | Endpoint | Description |
|---|---|---|
| POST/GET | `/doctors/me/appointments/{id}/prescriptions` | Issue/list prescriptions (schema-ready: `prescriptions`, `prescription_items`) |
| POST/GET | `/appointments/{id}/documents` | Upload/list medical documents for virtual visits (schema-ready: `medical_documents`, `document_access_logs`) |
| GET | `/admin/audit-logs` | Admin access to the change-history audit log (schema-ready: `audit_logs`) |
| POST | `/auth/password/forgot`, `/auth/password/reset` | Requires an e-mail/SMS channel (out of MVP scope) |
| — | Family/caregiver accounts and `linked-patients` portal | Requires a role/consent model extension (ERD D3 upgrade path) |
| POST | `/appointments` with `dependantId` | Booking for someone else (needs a `dependants` table) |
| PATCH | `/appointments/{id}/no-show` | No-show tracking (adds a terminal status) |
| POST/DELETE | `/devices` | Real push notifications (FCM/web push) |
| PUT | `/reminders/{id}/recipients` | Per-reminder recipient targeting |
| POST | `/appointments/{id}/session/recording-consent` | Recording with explicit two-party consent (ERD D21 reserved column) |
| GET | `/search?q=` | Unified doctor/specialty search |
| GET | `/appointments/{id}/ics` | Calendar export |
| GET | `/schedule/range` | Multi-day schedule view |
| POST | `/doctors/{id}/report`, `/admin/reports` | Doctor reporting/moderation |
| POST/GET/DELETE | `/favorites/doctors[/{doctorId}]` | Favorite doctors |
| GET | `/audit-logs/me` | "Who accessed my health data" (needs read-audit infrastructure) |
| POST | `/appointments/{id}/payment`, `/payments`, `/appointments/{id}/refund`, `/doctors/{id}/fees` | Payments and refunds (commercial phase) |
| GET | `/centers`, `/centers/{id}` | Clinics and hospitals |
| POST/GET | `/support/tickets` | Support requests |
| GET/POST | `/doctors/{id}/gallery`, `/doctors/me/gallery` | Office photos |
| GET | `/doctors/me/stats` | Appointment counts by status and session type |
| PUT | `/doctors/me/visit-settings` | Visit duration, buffer time, cancellation deadline |
| — | `doctor_specialties` (multi-specialty), per-user notification channels, multi-clinic `doctor_locations` | ERD D25/D17 upgrade paths |

## Design Notes

- Every confirmable AI output is its own persisted resource (`draft` = a `reminders` row, `proposal` = `booking_proposals`, `assessment` = `ai_assessments`), which enforces the rule that nothing is auto-executed and gives the KPI-8 measurement base (proposals vs. confirmed appointments).
- Prevent double booking with the DB: partial unique index on active appointments per slot + exclusion constraints per doctor/patient + composite FK to the slot; the API catches SQLSTATE 23505/23P01 and returns 409 (ERD §7).
- `BOTH` slots: the patient picks the concrete type (`IN_PERSON`/`VIRTUAL`) at booking; a trigger validates compatibility; one active appointment per slot regardless of type (ERD D26).
- Return the video link only to the two parties and only from 15 minutes before start to the end (NFR-04); slot lists never expose `meetingUrl`.
- If the LLM or speech-to-text API is unavailable, fall back to rule-based parsing, as the proposal allows (`engine` column records which one produced an assessment).
- SMS or push on booking, before the visit and on reschedule/cancel are server-side events triggered by the existing endpoints, so they need no new endpoints. In the MVP they are simulated into `notification_deliveries` + the `notifications` feed.
- Users are deactivated, not deleted, once they have medical records (ERD §5); convenience data is purged.

## Appendix A — Endpoint → table traceability

| Table (ERD v3) | Endpoints that read/write it |
|---|---|
| `roles` | reference data for auth/RBAC (no direct endpoints) |
| `users` | 2.1.1–2.1.6, 3.1.1–3.1.3, 3.7.4 |
| `refresh_tokens` | 2.1.2–2.1.4, 3.1.2/3.1.3 (server-side, no direct resource) |
| `user_preferences` | 2.1.7–2.1.8 |
| `specialties` | 3.4.1, 3.7.5–3.7.6; referenced by 3.1.1, 3.4.2/3.4.8, 4.1.* |
| `doctors` | 3.1.1, 3.4.2–3.4.15, 3.7.1–3.7.3 |
| `session_types` | reference data (slots/proposals/appointments) |
| `availability_slots` | 3.4.4–3.4.6, 3.4.9–3.4.13, 3.5.1–3.5.2, 3.5.5, 3.6.1–3.6.4 |
| `appointments` | 3.5.1–3.5.11, 3.4.14–3.4.15, 3.6.4, 4.3.2 |
| `booking_proposals` | 3.6.1–3.6.5, 4.1.5 |
| `reminders` | 2.2.1–2.2.9, 2.3.1, 3.2.1–3.2.6, 3.5.2/3.5.5/3.5.11 (auto-created rows) |
| `reminder_actions` | 2.2.6–2.2.8 (implicit log; KPI-4 evidence) |
| `family_contacts` | 3.3.4–3.3.7 |
| `notification_settings` | 3.3.4–3.3.6 (embedded in the contacts API) |
| `notification_deliveries` | scheduler (simulated sends of reminders to contacts) |
| `notifications` | 3.3.1–3.3.3 (+ events written by 3.5.2/3.5.5–3.5.7, 3.7.2–3.7.3, 3.3.8, scheduler) |
| `ai_assessments` | 4.1.1–4.1.7; linked by 3.5.2/3.5.8, 3.4.15, 3.6.4 |
| `doctor_reviews` | 4.3.2–4.3.4, 3.7.7–3.7.8 |
| `virtual_sessions` | implicit lifecycle via 3.5.2 (create), 3.5.9 (progress), 3.5.7 (complete), 3.5.6 (cancel) |
| `prescriptions`, `prescription_items`, `medical_documents`, `document_access_logs` | **no MVP endpoints** — schema-ready (Later phase) |
| `audit_logs` | DB-internal (trigger-written); admin-only future endpoint |

## Appendix B — Standard error codes

| HTTP | Code | When |
|---|---|---|
| 400 | `VAL-001` | Malformed request (invalid JSON, wrong types) |
| 401 | `AUTH-001` | Wrong e-mail or password |
| 401 | `AUTH-002` | Missing, invalid or expired access/refresh token |
| 401 | `AUTH-003` | Account temporarily locked (5 consecutive failures, 15 min) |
| 401 | `AUTH-004` | Account disabled |
| 403 | `AUTH-011` | Authenticated but not allowed (wrong role, not the owner, not a party to the resource) |
| 403 | `AUTH-012` | Session link requested outside its availability window (message includes `availableFrom`) |
| 404 | `RES-001` | Resource not found or not visible to this user |
| 405 | `VAL-001` | The path exists but not for this HTTP method (the `Allow` header lists the methods it serves) |
| 409 | `BIZ-001` | Uniqueness conflict (e-mail, nationalId, license, duplicate review) |
| 409 | `BIZ-002` | Slot already booked (double-booking attempt) |
| 409 | `BIZ-003` | Overlapping slot or appointment |
| 409 | `BIZ-004` | Invalid state transition (confirm a rejected draft, edit a booked slot's time, wrong status) |
| 413 | `VAL-003` | Upload too large |
| 415 | `VAL-002` | Unsupported media type |
| 422 | `VAL-010` | Field validation failed (`fieldErrors` listed) |
| 422 | `BIZ-010` | Business rule violated (past `remindAt`, session-type mismatch, missing address/URL, completing before start) |
| 500 | `SRV-001` | Unexpected server error |

Error body: `{ "timestamp": "…", "status": 409, "code": "BIZ-002", "message": "این زمان قبلاً رزرو شده است", "fieldErrors": [] }`

## Appendix C — Shared schemas

**Page envelope** (all list endpoints): `{ "content": [ … ], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }`

**Common field rules:** ids are JSON numbers (BIGINT); timestamps ISO-8601 UTC with `Z`; dates `YYYY-MM-DD`; booleans as `true/false`; nulls omitted only where marked optional. Persian text is stored and returned as-is (UTF-8); the client renders Jalali dates.
