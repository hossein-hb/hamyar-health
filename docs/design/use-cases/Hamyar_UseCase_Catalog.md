# Hamyar Use Case Catalog (B1-06)

Companion to `Hamyar_UseCase_Diagram.png` / `.svg`. Sprint 1, Team ArcByte.

## Actors

| Actor | Type | Role in the system |
|---|---|---|
| Patient | Primary | Manages reminders, assesses a problem, books and manages appointments |
| Elderly User | Primary (specialization of Patient) | Inherits every Patient use case; uses the simplified UI (larger text and buttons, shorter paths, voice booking) |
| Family Member / Caregiver | Primary | Receives consent-based notifications and sees permitted reminders of a linked patient |
| Doctor | Primary | Manages availability and session types, views appointments, joins virtual sessions |
| Admin | Primary | Verifies doctor accounts |
| AI Service | External system | Language model and speech-to-text for drafts, assessment and voice booking |
| Notification Service | External system | Delivers family and caregiver notifications |
| Video Meeting Service | External system | Hosts virtual sessions (e.g. Jitsi) |

## Use Cases

| ID | Use case | Actors | Related requirements | Sprint |
|---|---|---|---|---|
| UC-01 | Register / Log in | All | NFR-02, FR-03 (verified doctor login) | 2 |
| UC-02 | Manage profile and accessibility settings | All | NFR-01 | 2 |
| UC-03 | Manage reminders (create, edit, repeat, complete, delete) | Patient, Elderly User | FR-01 | 2 |
| UC-04 | View today's schedule | Patient, Elderly User | FR-01 | 2 |
| UC-05 | Create reminder from text / voice request (draft, then confirm) | Patient, Elderly User, AI Service | FR-02 | 3 |
| UC-06 | Manage family contacts and consent | Patient, Elderly User | NFR-02 | 3 |
| UC-07 | Notify family member or caregiver | Family / Caregiver, Notification Service | NFR-02 | 3 |
| UC-08 | View linked patient's permitted reminders | Family / Caregiver | NFR-02 | 3 |
| UC-09 | Describe problem for AI initial assessment | Patient, Elderly User, AI Service | FR-05, NFR-03 | 4 |
| UC-10 | Search doctors and view available slots | Patient, Elderly User | FR-03, FR-06 | 3 |
| UC-11 | Book appointment (text / voice) | Patient, Elderly User, AI Service | FR-04 | 3 |
| UC-12 | Select session type (virtual / in-person) | Patient, Elderly User | FR-06 | 3 |
| UC-13 | Confirm appointment summary | Patient, Elderly User | FR-04, FR-06 | 3 |
| UC-14 | Reschedule or cancel appointment | Patient, Elderly User, Doctor | FR-07 | 3 |
| UC-15 | Join virtual session | Patient, Elderly User, Doctor, Video Meeting Service | FR-07, NFR-04 | 3 |
| UC-16 | Manage availability slots and session types | Doctor | FR-03 | 3 |
| UC-17 | View appointments | Doctor | FR-03 | 3 |
| UC-18 | View patient problem summary (with consent) | Doctor | NFR-03 | 3 |
| UC-19 | Verify doctor accounts | Admin | FR-03 (risk mitigation) | 3 |

## Relationships

| Type | From | To | Meaning |
|---|---|---|---|
| Generalization | Elderly User | Patient | Elderly User can do everything a Patient can |
| «include» | UC-11 Book appointment | UC-12 Select session type | Choosing virtual or in-person is a mandatory step |
| «include» | UC-11 Book appointment | UC-13 Confirm appointment summary | Nothing is booked without confirmation |
| «extend» | UC-09 AI initial assessment | UC-11 Book appointment | After an assessment, the user can optionally book the suggested specialist |
| «extend» | UC-05 Create reminder from request | UC-03 Manage reminders | Optional way to create a reminder |
| «extend» | UC-07 Notify family member | UC-03 Manage reminders | Optional, only with the user's consent |
| «extend» | UC-18 View patient problem summary | UC-17 View appointments | Optional, only if the patient shared the summary |

## Assumptions

- UC-01 and UC-02 are used by every actor, so their associations are omitted in the diagram and noted inside it.
- Appointment reminders (FR-07) are created automatically when a booking is confirmed, so they are not a separate use case.
- UC-19 follows the proposal's risk mitigation ("doctor account verification by the system administrator"). Specialty management by the admin is not drawn, because the proposal does not require it.
- Sprint numbers follow the proposal's feature list. UC-01 and UC-02 are Sprint 2 (basic account), and UC-09 is Sprint 4.
- The AI initial assessment is guidance only. It gives no diagnosis and always shows a non-diagnostic warning.
