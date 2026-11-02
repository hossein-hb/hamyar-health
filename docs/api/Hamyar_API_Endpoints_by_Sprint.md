# Hamyar (Smart Health Assistant): REST API Endpoints by Sprint

Team ArcByte · K. N. Toosi University of Technology

## Conventions

- **Base URL:** `/api/v1`
- **Auth:** JWT bearer token (Spring Security). Roles: `PATIENT`, `ELDERLY`, `FAMILY`, `CAREGIVER`, `DOCTOR`, `ADMIN`.
- **Format:** JSON. Audio uploads use `multipart/form-data`. Timestamps are ISO-8601 UTC; the client shows them in Jalali.
- **Error format:** `{ "timestamp", "status", "code", "message", "fieldErrors": [] }`
- **Pagination:** `?page=0&size=20&sort=field,asc`
- **Safety rule:** AI endpoints only create drafts, proposals or assessments. Nothing is saved or booked until a separate `confirm` call (FR-02, FR-04, FR-06).
- **Ownership rule:** Every `{id}` resource is checked so a user can only access their own data (NFR-02, NFR-04).
- **Priority:** Must / Should / Could. "(new)" marks endpoints added after the competitor review of nobat.ir-style platforms.

## Sprint Overview

| Sprint | Week | Focus | Endpoint groups | Count |
|---|---|---|---|---|
| 1 | 1 | Requirements and design | API contract (OpenAPI draft), project skeleton, health check | 1 |
| 2 | 2 | Core product | Auth basics, profile and preferences, reminders, schedule | 18 |
| 3 | 3 | Integration | Drafts, notifications, contacts, consents, doctors, slots, appointments, sessions, voice booking, admin verification | 79 |
| 4 | 4 | Assessment, testing, polish | AI assessment and referral, test scenarios, privacy tools, extras | 19 |

---

## Sprint 1: Requirements and Initial Design (Week 1)

Sprint 1 has no business endpoints. The goal is the API contract and a runnable skeleton.

**Deliverables for the API**

- [ ] OpenAPI 3 draft covering all sprints below
- [ ] Spring Boot project skeleton, Git repo, Docker Compose with PostgreSQL
- [ ] ERD for: `users`, `user_preferences`, `reminders`, `drafts`, `contacts`, `consents`, `notifications`, `specialties`, `doctor_profiles`, `availability_slots`, `appointments`, `session_info`, `assessments`, `booking_proposals`
- [ ] Error format and status enums agreed

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 1.1 | GET | `/actuator/health` | Health check for Docker and deployment | Public | Must |

**Suggested enums to agree on now**

- Reminder `type`: `MEDICATION`, `APPOINTMENT`, `DAILY`, `OTHER`
- Reminder `status`: `PENDING`, `DONE`, `SNOOZED`, `MISSED`
- Appointment `status`: `BOOKED`, `COMPLETED`, `CANCELLED`, `RESCHEDULED`, `NO_SHOW`
- `sessionType`: `VIRTUAL`, `IN_PERSON`. For doctor slots also `BOTH`.
- Doctor `status`: `PENDING`, `VERIFIED`, `REJECTED`

---

## Sprint 2: Core Product Development (Week 2)

**Output:** a runnable version for creating and managing reminders.

### 2.1 Authentication and Account (basic)

The feature list puts "User account and access" in Sprint 2, so basic register and login are here. Fine-grained access control and consent come in Sprint 3.

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 2.1.1 | POST | `/auth/register` | Register a patient, elderly user, family member or caregiver | Public | Must |
| 2.1.2 | POST | `/auth/login` | Log in, returns access and refresh tokens | Public | Must |
| 2.1.3 | POST | `/auth/refresh` | Issue a new access token | Public | Must |
| 2.1.4 | POST | `/auth/logout` | Invalidate the refresh token | Authenticated | Must |
| 2.1.5 | GET | `/users/me` | Get the current profile | Authenticated | Must |
| 2.1.6 | PUT | `/users/me` | Update profile (name, phone, birth date) | Authenticated | Must |
| 2.1.7 | GET | `/users/me/preferences` | Get UI preferences (font size, simple mode, voice enabled) | Authenticated | Must |
| 2.1.8 | PUT | `/users/me/preferences` | Update UI preferences (elderly-friendly UI) | Authenticated | Must |

### 2.2 Reminders (FR-01)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 2.2.1 | POST | `/reminders` | Create a reminder (title, dateTime, repeat rule, type) | Authenticated | Must |
| 2.2.2 | GET | `/reminders` | List reminders (filters: `from`, `to`, `status`, `type`) | Authenticated | Must |
| 2.2.3 | GET | `/reminders/today` | Today's reminders for the home page | Authenticated | Must |
| 2.2.4 | GET | `/reminders/{id}` | Get one reminder | Authenticated | Must |
| 2.2.5 | PUT | `/reminders/{id}` | Edit a reminder | Authenticated | Must |
| 2.2.6 | PATCH | `/reminders/{id}/complete` | Mark as done | Authenticated | Must |
| 2.2.7 | PATCH | `/reminders/{id}/snooze` | Snooze (e.g. `minutes=10`) | Authenticated | Should |
| 2.2.8 | DELETE | `/reminders/{id}` | Delete a reminder | Authenticated | Must |

### 2.3 Schedule

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 2.3.1 | GET | `/schedule?date=YYYY-MM-DD` | "My Schedule" for one day (reminders now, appointments added in Sprint 3) | Authenticated | Must |
| 2.3.2 | GET | `/schedule/range?from=&to=` | Schedule for a date range | Authenticated | Should |

### 2.4 Database tasks for doctors and appointments (no endpoints yet)

Design and migrate `specialties`, `doctor_profiles`, `availability_slots`, `appointments` and `session_info` with the `sessionType` column, so Sprint 3 can start immediately.

**Sprint 2 exit check:** a user can register, log in, create, edit, complete and delete reminders, and see today's list.

---

## Sprint 3: Feature Completion and Integration (Week 3)

**Output:** an integrated version with core features plus the doctor, appointment and virtual/in-person session module.

### 3.1 Authentication and Account (completion)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.1.1 | POST | `/auth/doctor/register` | Register a doctor with specialty and license number (status `PENDING`) | Public | Must |
| 3.1.2 | POST | `/auth/password/forgot` | Request a password reset | Public | Should |
| 3.1.3 | POST | `/auth/password/reset` | Reset password using a token | Public | Should |
| 3.1.4 | PUT | `/users/me/password` | Change password | Authenticated | Should |
| 3.1.5 | DELETE | `/users/me` | Delete the account and its data (privacy) | Authenticated | Should |

### 3.2 Smart Text and Voice Requests (FR-02)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.2.1 | POST | `/requests/text` | Free text in, **draft** reminder out (title, suggested time, confidence) | Authenticated | Should |
| 3.2.2 | POST | `/requests/voice` | Upload audio, speech-to-text, returns transcript and draft | Authenticated | Should |
| 3.2.3 | GET | `/drafts/{id}` | View a draft | Authenticated | Should |
| 3.2.4 | PUT | `/drafts/{id}` | Edit the draft before confirming | Authenticated | Should |
| 3.2.5 | POST | `/drafts/{id}/confirm` | Confirm and save as a real reminder | Authenticated | Should |
| 3.2.6 | DELETE | `/drafts/{id}` | Discard the draft | Authenticated | Should |

**Example: `POST /requests/text`**

```json
// Request
{ "text": "فردا ساعت ۸ صبح قرص فشار خون بخورم" }

// Response 200
{
  "draftId": 41,
  "type": "MEDICATION",
  "title": "قرص فشار خون",
  "suggestedDateTime": "2026-11-01T04:30:00Z",
  "repeat": null,
  "needsConfirmation": true
}
```

### 3.3 Notifications, Contacts and Consent (NFR-02)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.3.1 | GET | `/notifications` | List in-app notifications | Authenticated | Should |
| 3.3.2 | PATCH | `/notifications/{id}/read` | Mark as read | Authenticated | Should |
| 3.3.3 | POST | `/notifications/read-all` (new) | Mark all as read | Authenticated | Could |
| 3.3.4 | POST | `/notifications/test` | Send a test notification | Authenticated | Should |
| 3.3.5 | GET | `/notification-settings` | Get notification settings | Authenticated | Should |
| 3.3.6 | PUT | `/notification-settings` | Update settings (channels, quiet hours) | Authenticated | Should |
| 3.3.7 | POST | `/contacts` | Add or invite a family member or caregiver | Authenticated | Should |
| 3.3.8 | GET | `/contacts` | List the user's contacts | Authenticated | Should |
| 3.3.9 | PUT | `/contacts/{id}` | Update a contact and permissions | Authenticated | Should |
| 3.3.10 | DELETE | `/contacts/{id}` | Remove a contact and revoke access | Authenticated | Should |
| 3.3.11 | POST | `/contacts/invitations/{token}/accept` | Contact accepts the invitation | Public or Authenticated | Should |
| 3.3.12 | PUT | `/reminders/{id}/recipients` | Choose contacts to notify for a reminder (opt-in) | Authenticated | Should |
| 3.3.13 | GET | `/consents` | List consent records | Authenticated | Must |
| 3.3.14 | PUT | `/consents/{type}` | Grant or revoke consent (`FAMILY_NOTIFY`, `SHARE_HEALTH_SUMMARY`, `RECORD_SESSION`) | Authenticated | Must |
| 3.3.15 | GET | `/linked-patients` | Patients who granted me access | FAMILY, CAREGIVER | Should |
| 3.3.16 | GET | `/linked-patients/{patientId}/reminders` | Permitted reminders and status only | FAMILY, CAREGIVER | Should |
| 3.3.17 | GET | `/linked-patients/{patientId}/appointments` (new) | Permitted appointments (time, doctor name, session type only) | FAMILY, CAREGIVER | Could |
| 3.3.18 | POST | `/devices` (new) | Register a push token (FCM or web push) | Authenticated | Could |
| 3.3.19 | DELETE | `/devices/{id}` (new) | Unregister a device | Authenticated | Could |

### 3.4 Specialties, Doctors and Availability (FR-03)

**Patient side**

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.4.1 | GET | `/specialties` | List medical specialties | Authenticated | Must |
| 3.4.2 | GET | `/doctors` | Search doctors (`specialty`, `sessionType`, `name`, `date`) | Authenticated | Must |
| 3.4.3 | GET | `/doctors/{id}` | Doctor public profile | Authenticated | Must |
| 3.4.4 | GET | `/doctors/{id}/slots?date=&sessionType=` | Available slots matching the session type (FR-06) | Authenticated | Must |
| 3.4.5 | GET | `/doctors/{id}/next-available` (new) | Earliest free slot, used by the voice assistant | Authenticated | Should |
| 3.4.6 | GET | `/search?q=` (new) | One search over doctors and specialties | Authenticated | Could |
| 3.4.7 | GET | `/doctors/nearby?lat=&lng=&radius=` (new) | In-person doctors near the user | Authenticated | Could |

**Doctor panel**

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.4.8 | GET | `/doctors/me/profile` | Get own profile | DOCTOR | Must |
| 3.4.9 | PUT | `/doctors/me/profile` | Update specialty, bio, office or center address | DOCTOR | Must |
| 3.4.10 | POST | `/doctors/me/slots` | Add a visit time (start, end, `VIRTUAL`, `IN_PERSON`, `BOTH`) | DOCTOR | Must |
| 3.4.11 | POST | `/doctors/me/slots/bulk` | Add recurring weekly availability | DOCTOR | Should |
| 3.4.12 | GET | `/doctors/me/slots` | List own slots | DOCTOR | Must |
| 3.4.13 | PUT | `/doctors/me/slots/{slotId}` | Edit a slot (blocked if already booked) | DOCTOR | Must |
| 3.4.14 | DELETE | `/doctors/me/slots/{slotId}` | Remove a slot | DOCTOR | Must |
| 3.4.15 | POST | `/doctors/me/slots/block` (new) | Block a vacation or day off, notify affected patients | DOCTOR | Could |
| 3.4.16 | GET | `/doctors/me/appointments` | Own appointments (filters: `date`, `status`, `sessionType`) | DOCTOR | Must |
| 3.4.17 | GET | `/doctors/me/queue/today` (new) | Today's patient queue | DOCTOR | Could |
| 3.4.18 | GET | `/doctors/me/appointments/{id}/patient-summary` | Problem summary, only if the patient consented (NFR-03) | DOCTOR | Should |

### 3.5 Appointments and Sessions (FR-04, FR-06, FR-07)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.5.1 | POST | `/appointments/preview` | Validate slot and session type, returns a **summary** (doctor, time, type, address or attendance method) | Authenticated | Must |
| 3.5.2 | POST | `/appointments` | Final booking after the user confirms the summary (also creates the reminder) | Authenticated | Must |
| 3.5.3 | GET | `/appointments` | The user's own appointments (filters: `status`, `from`, `to`) | Authenticated | Must |
| 3.5.4 | GET | `/appointments/upcoming` (new) | Next appointments for the home page | Authenticated | Should |
| 3.5.5 | GET | `/appointments/history` (new) | Past, completed and cancelled appointments | Authenticated | Should |
| 3.5.6 | GET | `/appointments/{id}` | Appointment details | Authenticated | Must |
| 3.5.7 | PATCH | `/appointments/{id}/reschedule` | Change slot or time (patient or doctor) | Authenticated | Must |
| 3.5.8 | PATCH | `/appointments/{id}/cancel` | Cancel with optional reason (patient or doctor) | Authenticated | Must |
| 3.5.9 | PATCH | `/appointments/{id}/complete` | Mark as completed | DOCTOR | Should |
| 3.5.10 | PATCH | `/doctors/me/appointments/{id}/no-show` (new) | Mark a no-show | DOCTOR | Could |
| 3.5.11 | PUT | `/appointments/{id}/share-summary` | Allow or deny sharing the assessment summary with the doctor | PATIENT, ELDERLY | Should |
| 3.5.12 | GET | `/appointments/{id}/session` | Address (in-person) or video link (virtual). Link only near start time, only to the two parties (NFR-04) | Authenticated | Must |
| 3.5.13 | PUT | `/appointments/{id}/session/link` | Doctor sets or replaces the video link (fallback: auto-generated Jitsi link) | DOCTOR | Should |
| 3.5.14 | POST | `/appointments/{id}/session/recording-consent` | Each party records consent. Recording stays off unless both consent (NFR-04) | Authenticated | Should |
| 3.5.15 | POST | `/appointments/{id}/reminders` (new) | Add or change reminder times for an appointment | Authenticated | Should |
| 3.5.16 | GET | `/appointments/{id}/ics` (new) | Export to a calendar file | Authenticated | Could |

**Booking for someone else (new)**

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.5.17 | GET | `/dependants` | List people the user books for | Authenticated | Should |
| 3.5.18 | POST | `/dependants` | Add a dependant (name, relation, birth date) | Authenticated | Should |
| 3.5.19 | PUT | `/dependants/{id}` | Edit a dependant | Authenticated | Should |
| 3.5.20 | DELETE | `/dependants/{id}` | Remove a dependant | Authenticated | Should |

`POST /appointments` takes an optional `dependantId`.

**Example: `POST /appointments`**

```json
{
  "doctorId": 12,
  "slotId": 345,
  "sessionType": "VIRTUAL",
  "confirmed": true,
  "assessmentId": 77,
  "shareSummaryWithDoctor": true
}
```

### 3.6 Voice Assistant Booking (FR-04)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.6.1 | POST | `/voice-assistant/appointments` | Text or audio request, returns a **proposal** (doctor, time, session type) | Authenticated | Should |
| 3.6.2 | GET | `/voice-assistant/appointments/{proposalId}` | View a proposal | Authenticated | Should |
| 3.6.3 | PUT | `/voice-assistant/appointments/{proposalId}` | Edit the proposal (doctor, time or type) | Authenticated | Should |
| 3.6.4 | POST | `/voice-assistant/appointments/{proposalId}/confirm` | Confirm and create the appointment | Authenticated | Should |
| 3.6.5 | DELETE | `/voice-assistant/appointments/{proposalId}` | Discard | Authenticated | Should |

### 3.7 Admin (doctor verification)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 3.7.1 | GET | `/admin/doctors?status=PENDING` | Doctors awaiting verification | ADMIN | Must |
| 3.7.2 | PATCH | `/admin/doctors/{id}/verify` | Approve a doctor account | ADMIN | Must |
| 3.7.3 | PATCH | `/admin/doctors/{id}/reject` | Reject with reason | ADMIN | Must |
| 3.7.4 | PATCH | `/admin/users/{id}/status` | Enable or disable a user | ADMIN | Should |
| 3.7.5 | POST | `/admin/specialties` | Add a specialty | ADMIN | Should |
| 3.7.6 | PUT | `/admin/specialties/{id}` | Edit a specialty | ADMIN | Should |

**Sprint 3 exit check:** a patient can book a virtual and an in-person appointment with confirmation, a doctor can manage slots and see bookings, and family contacts get only the notifications the patient consented to.

---

## Sprint 4: Testing, Bug Fixing and Deployment (Week 4)

**Output:** the final demo version, test report and documentation, plus the trial AI assessment and specialist referral.

### 4.1 AI Initial Assessment and Referral (FR-05, NFR-03)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 4.1.1 | POST | `/assessments` | Submit a problem description as text, returns the assessment | Authenticated | Should |
| 4.1.2 | POST | `/assessments/voice` | Submit audio, speech-to-text, then assessment | Authenticated | Should |
| 4.1.3 | GET | `/assessments` | History of the user's assessments | Authenticated | Should |
| 4.1.4 | GET | `/assessments/{id}` | Assessment result | Authenticated | Should |
| 4.1.5 | POST | `/assessments/{id}/book` | Turn the suggested specialty into a booking proposal (leads to the voice booking flow) | Authenticated | Should |
| 4.1.6 | POST | `/assessments/{id}/feedback` | Rate the usefulness of the suggestion (supports the 70% accuracy KPI) | Authenticated | Should |
| 4.1.7 | DELETE | `/assessments/{id}` | Delete stored health information | Authenticated | Should |

**Example response: `POST /assessments`**

```json
{
  "assessmentId": 77,
  "suggestedSpecialties": [
    { "specialtyId": 4, "name": "قلب و عروق", "confidence": 0.72 }
  ],
  "emergencyWarning": false,
  "emergencyMessage": null,
  "disclaimer": "این ارزیابی صرفاً راهنمایی اولیه است و جایگزین تشخیص پزشک نیست.",
  "nextStepSuggestion": "BOOK_APPOINTMENT"
}
```

When warning signs are detected, `emergencyWarning` is `true` and the message directs the user to emergency services (115) or a doctor. The disclaimer is always returned.

### 4.2 Testing and Admin Support

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 4.2.1 | GET | `/admin/assessment-scenarios` | Test scenarios for assessment accuracy checks | ADMIN | Must |

### 4.3 Privacy and Trust Extras (new, optional)

| # | Method | Endpoint | Description | Access | Priority |
|---|---|---|---|---|---|
| 4.3.1 | GET | `/users/me/data-export` | Export the user's data (NFR-02) | Authenticated | Could |
| 4.3.2 | GET | `/audit-logs/me` | Who accessed my health data (doctor, family) | Authenticated | Could |
| 4.3.3 | POST | `/appointments/{id}/review` | Rate and comment after a completed appointment | PATIENT, ELDERLY | Could |
| 4.3.4 | GET | `/doctors/{id}/reviews` | List reviews | Authenticated | Could |
| 4.3.5 | DELETE | `/reviews/{id}` | Delete own review | Authenticated | Could |
| 4.3.6 | POST | `/doctors/{id}/report` | Report a doctor (no-show, fake profile, misconduct) | Authenticated | Could |
| 4.3.7 | GET | `/admin/reports` | List reports | ADMIN | Could |
| 4.3.8 | PATCH | `/admin/reports/{id}` | Resolve a report | ADMIN | Could |
| 4.3.9 | POST | `/favorites/doctors/{doctorId}` | Add a doctor to favorites | Authenticated | Could |
| 4.3.10 | GET | `/favorites/doctors` | List favorite doctors | Authenticated | Could |
| 4.3.11 | DELETE | `/favorites/doctors/{doctorId}` | Remove a favorite | Authenticated | Could |

If time is short, drop section 4.3 first. It does not affect the success criteria.

### 4.4 Sprint 4 Non-endpoint Tasks

- [ ] Unit tests with at least 70% coverage on the reminders service
- [ ] API tests: 95% of main API calls under 1 second
- [ ] Permission checks: every `{id}` endpoint rejects other users' data
- [ ] Booking scenarios: virtual and in-person, change, cancel, double-booking attempt
- [ ] Assessment test set reviewed by a medical expert (at least 70% correct specialty)
- [ ] Voice and text booking test set (at least 80% correct)
- [ ] Usability test with at least 5 pilot users
- [ ] Run guide, test report and presentation

---

## Later or Commercial Phase (not in the 4 sprints)

The proposal treats the prototype as free, so these are deferred.

| Method | Endpoint | Description |
|---|---|---|
| POST | `/appointments/{id}/payment` | Start a payment through a gateway |
| GET | `/payments` | Payment history |
| POST | `/appointments/{id}/refund` | Request a refund (define the policy first) |
| GET | `/doctors/{id}/fees` | Visit fee by session type |
| GET | `/centers`, `/centers/{id}` | Clinics and hospitals |
| POST | `/support/tickets` | Send a support request |
| GET | `/support/tickets` | List own tickets |
| GET | `/doctors/{id}/gallery` | Office photos |
| POST | `/doctors/me/gallery` | Doctor uploads office photos |
| GET | `/doctors/me/stats` | Appointment counts by status and session type |
| PUT | `/doctors/me/visit-settings` | Visit duration, buffer time, cancellation deadline |

---

## Design Notes

- Every confirmable AI output is its own resource (`draft`, `proposal`, `assessment`), which enforces the rule that nothing is auto-executed.
- Prevent double booking with a unique constraint on `slot_id` for active appointments, or optimistic locking.
- Return the video link only to the two parties and only near the start time (NFR-04).
- If the LLM or speech-to-text API is unavailable, fall back to rule-based parsing, as the proposal allows.
- SMS or push on booking, before the visit and on reschedule or cancel are server-side events triggered by the existing endpoints, so they need no new endpoints.
