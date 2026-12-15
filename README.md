# Hamyar (همیار) — Smart Health Assistant

Hamyar is a simple, Persian-language digital assistant that helps patients, including elderly users, manage daily health tasks and book medical appointments more easily.

> **Medical disclaimer:** Hamyar is a guidance and scheduling tool only. It does **not** provide medical diagnosis, treatment, or medication advice, and it does not replace a doctor or emergency services. In an emergency, contact your local emergency number.

**Team:** Arc Byte | **University:** K. N. Toosi University of Technology | **Status:** Sprint 1 — database design, Docker environment, and test plan complete (schema v2)

---

## Features

**Core (MVP)**
- Create, edit, delete, repeat, and complete reminders (appointments, medication, daily tasks)
- Accessible home page with today's schedule, large buttons, and readable text
- Secure login with role-based access (patient, elderly user, family contact, doctor, admin)
- Doctor module: approved doctor accounts, specialties, availability slots, and booked appointments
- Appointment booking with a choice of **virtual** or **in-person** sessions
- Session management: reschedule, cancel, automatic reminders, and a private virtual-session link

**Extended (if capacity allows, each with a simple fallback)**
- Text request converted into a reminder draft that the user confirms
- Text/voice appointment booking assistant
- Opt-in notifications to a family member or caregiver
- Simplified mode for elderly users
- AI initial assessment that suggests a medical specialty, always with a non-diagnostic warning and emergency redirect

Every AI-generated action (reminder draft, booking, assessment) requires explicit user confirmation.

## Tech Stack

| Layer | Technology |
|---|---|
| Frontend | React + TypeScript |
| Backend | Java + Spring Boot, Spring Security, REST API |
| Database | PostgreSQL |
| Testing | JUnit, API testing tools |
| Deployment | Docker, Docker Compose |
| AI / Voice | Language model API, speech-to-text service (replaceable by a rule-based fallback) |
| Virtual sessions | WebRTC or a video service such as Jitsi, or a doctor-supplied link |
| Collaboration | Git, GitHub, Trello or GitHub Projects |

## Project Structure

```
hamyar-health/
├── compose.yaml # PostgreSQL + optional backend (Docker Compose)
├── .env.example # documented placeholders
├── .gitignore
├── db/
│ ├── init/
│ │ ├── 001_schema.sql # PostgreSQL schema v2 (20 tables)
│ │ └── 002_reference_data.sql
│ └── verify/
│ ├── 001_constraints_check.sql # DB-001…DB-099
│ ├── 002_concurrency_fixture.sql
│ ├── 002_concurrency_session.sql
│ └── 003_catalog_check.sql # CAT-001…CAT-007
├── docs/
│ ├── B1-07-ERD.md
│ ├── B1-15-docker-setup.md
│ ├── B1-16-test-plan.md
│ ├── cross-task-review.md
│ ├── proposal/
│ │ ├── Proposal_Hamyar_Persian.pdf
│ │ └── Proposal_Hamyar_EN.pdf
│ ├── backlog/
│ │ ├── Hamyar_Full_Project_Backlog.pdf
│ │ └── sprints/
│ │ └── Sprint1_Backlog_Hamyar.docx
│ └── Hamyar_MVP_Scope.docx
├── frontend/ # React + TypeScript app (planned)
├── backend/ # Spring Boot API (planned)
└── README.md
```

## Support Tickets (تیکت‌های پشتیبانی)

Patients and doctors can open support tickets about wallet transactions, appointments/sessions or other problems. The ticket can link to the caller's own wallet transaction (patient), financial transaction (doctor) or appointment, and the backend validates ownership and the role/category/issue matrix.

- **Allowed roles:** `PATIENT` and `DOCTOR` open and read only their own tickets (`/tickets`, `/tickets/new`, `/tickets/:id`). `ADMIN` reviews, filters, assigns, replies to, prioritizes and resolves/rejects tickets (`/admin/tickets`, `/admin/tickets/:id`). `SUPPORT` is only a message sender side, not a user role.
- **Categories and issues:** `WALLET_TRANSACTION`, `APPOINTMENT_SESSION` and `OTHER`. `GET /tickets/meta` returns the Persian labels and issue types allowed for the caller role; the admin console uses static Persian labels.
- **Flow:** the user creates a ticket (initial status `OPEN`), the admin moves it to `IN_REVIEW`, replies, optionally changes priority, and ends it as `RESOLVED` or `REJECTED` with a required note. Closed tickets cannot be changed or replied to.
- **Statuses:** `OPEN`, `IN_REVIEW`, `RESOLVED`, `REJECTED`. Allowed transitions are `OPEN → IN_REVIEW`, `OPEN → REJECTED`, `IN_REVIEW → RESOLVED` and `IN_REVIEW → REJECTED`. `resolvedAt` is set when the ticket becomes closed.
- **Replies and notifications:** users read admin replies on the ticket page and see `resolvedAt`. In-app notifications of type `TICKET_UPDATED` open the ticket; admin identity is never exposed in user responses.
- **Limitations:** users cannot reply to a ticket yet; the ticket selector loads related wallet/doctor transactions and appointments with server-side pagination (20 per page). Quick "گزارش مشکل" buttons exist on the patient and doctor appointment lists; wallet and doctor financial pages do not exist in the frontend yet.
- **API specification:** see [docs/api/openapi.yaml](docs/api/openapi.yaml) (`Tickets` and `Admin Tickets`).
- **Full Persian guide:** see [docs/features/tickets.md](docs/features/tickets.md).

## Documentation

- [Project proposal (English)](docs/proposal/Proposal_Hamyar_EN.pdf)
- [Project proposal (Persian)](docs/proposal/Proposal_Hamyar_Persian.pdf)
- [MVP scope](docs/Hamyar_MVP_Scope.docx)
- [Full project backlog](docs/backlog/Hamyar_Full_Project_Backlog.pdf)
- [Sprint 1 backlog](docs/backlog/sprints/Sprint1_Backlog_Hamyar.docx)

## Roadmap

| Sprint | Focus |
|---|---|
| 1 | Requirements analysis and initial design |
| 2 | Core product: reminders, backend, and database |
| 3 | Authentication, doctor module, booking, and virtual/in-person sessions |
| 4 | AI assessment, testing, bug fixing, and deployment |

## Getting Started

The code is not yet in the repository. Setup instructions will be added as the backend and frontend are created. The planned workflow is:

```bash
# Clone the repository
git clone <repository-url>
cd hamyar-health

# Start the full stack (planned)
docker compose up --build
```

**Database (ready now):**

```bash
cp .env.example .env            # set POSTGRES_PASSWORD
docker compose up -d --wait     # start PostgreSQL only (backend profile is opt-in)
docker compose ps               # check health
```
## Contributing

See docs/B1-15-docker-setup.md for full instructions, including connection settings and troubleshooting.

- Create a branch for each task, named after its backlog ID (for example `feat/B2-04-reminder-api` or `docs/B1-01-mvp-scope`).
- Open a Pull Request and ask at least one other team member to review it.
- Follow our [commit conventions](docs/COMMIT_CONVENTIONS.md). Every commit uses the form `type(scope): description (TASK-ID) ([#N](issue-url))`, for example `docs: add MVP scope document (B1-01) ([#1](https://github.com/hossein-hb/hamyar-health/issues/1))`.
- Never commit secrets such as API keys. Use environment variables and keep `.env` files in `.gitignore`.

## Team

| Name | Role |
|---|---|
| Hosein Habibi | Project manager, backend developer |
| Mohammad Abdolalizadeh | Frontend developer, UI designer |
| Mohammadhossein Chinavi | AI engineer, voice assistant |
| Armin Sehatzadeh | Database, testing, and deployment |

**Supervisor:** Dr. Asna Ashari

## License

To be decided by the team and supervisor.
