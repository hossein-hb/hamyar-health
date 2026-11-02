# B1-15 — PostgreSQL development environment with Docker Compose

**Scope:** initial, reproducible local PostgreSQL for Hamyar. The frontend and backend do not exist yet; the Compose file only contains a disabled-by-default `backend` profile for later (section 3.1). This is a development setup, **not production-hardened** (dev credentials, one instance, no TLS, no backups).

**What was actually executed** (Docker 29.6.2, Compose v5.3.1, Windows, Docker Desktop): `docker compose config` (with and without `.env`), `up -d`, `ps` (status *healthy*), `logs`, `exec … psql`, `down`, `up -d --wait` and a data-persistence probe (see §8). **Not executed:** connecting from DBeaver/pgAdmin or from a Spring Boot app, running on macOS/Linux. A port conflict and `git check-ignore` were tested (see §7).

---

## 1. Why Docker and Docker Compose here

- **Docker** runs PostgreSQL 16 in an isolated container, so every team member has the *same* database version without installing PostgreSQL on Windows.
- **Docker Compose** describes that container (image, credentials, port, volume, health check) in one versioned file, so `docker compose up -d` reproduces the environment.
- Data lives in a **named volume**, so it survives container removal.

Minimum files: `compose.yaml`, `.env.example` (committed), `.env` (local, ignored), `.gitignore`. Optional: `db/init/*.sql` (schema from B1-07, mounted read-only).

## 2. File structure

```text
cs/                         (repository root)
├── compose.yaml            PostgreSQL service            [created, validated]
├── .env.example            documented placeholders       [created]
├── .env                    local secrets, NOT committed  [created locally, git-ignored]
├── .gitignore                                            [created]
├── db/
│   ├── init/
│   │   ├── 001_schema.sql          B1-07 DDL (runs on first start only)
│   │   └── 002_reference_data.sql  roles, session types, specialties
│   └── verify/
│       ├── 001_constraints_check.sql      rolled-back constraint self-test (DB-001…DB-099)
│       ├── 002_concurrency_fixture.sql    COMMITTED fixtures for the concurrency check (hamyar_test only)
│       └── 002_concurrency_session.sql    one booking attempt held open for 3 s (hamyar_test only)
│       └── 003_catalog_check.sql          catalog self-test (CAT-001…CAT-007, 20 tables, 28 FKs, 8 triggers)
├── docs/                   B1-07, B1-15, B1-16, cross-task docs
├── backend/                (future) Spring Boot project  — not created
└── frontend/               (future) React + TypeScript   — not created
```

## 3. `compose.yaml`  (file exists at the repo root; the PostgreSQL service below is the verified part)

```yaml
name: hamyar

services:
  postgres:
    image: postgres:16-alpine
    container_name: hamyar-postgres
    restart: unless-stopped
    environment:
      POSTGRES_DB: ${POSTGRES_DB:-hamyar}
      POSTGRES_USER: ${POSTGRES_USER:-hamyar_user}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?Set POSTGRES_PASSWORD in .env (copy .env.example)}
      TZ: UTC
      PGTZ: UTC
    ports:
      - "127.0.0.1:${POSTGRES_PORT:-5432}:5432"
    volumes:
      - hamyar_pgdata:/var/lib/postgresql/data
      - ./db/init:/docker-entrypoint-initdb.d:ro
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U $${POSTGRES_USER} -d $${POSTGRES_DB}"]
      interval: 10s
      timeout: 5s
      retries: 5
      start_period: 15s

volumes:
  hamyar_pgdata:
```

Design notes:
- `postgres:16-alpine` is an official image on a major-version tag (minor patches arrive on pull; the verified run used 16.14). For stricter reproducibility pin a full tag such as `16.14-alpine`.
- `POSTGRES_PASSWORD` has **no default** and fails with a clear message if missing (verified).
- `127.0.0.1:` prefix: published only on the loopback interface, so other machines on the Wi-Fi/LAN cannot reach the database.
- `$$` in the health check makes Compose pass `$POSTGRES_USER` to the container shell instead of interpolating it on the host. `pg_isready` is a valid PostgreSQL client utility.
- `restart: unless-stopped`: restarts after crashes/Docker restarts, but not after you stop it manually.
- Compose names the volume `hamyar_hamyar_pgdata` (project name + volume key); this is the volume to delete when resetting.
- `db/init` scripts run **only when the data directory is empty**. Changing the schema later does not alter an existing volume — reset the dev volume (§4.10) or use migrations (Flyway/Liquibase, recommended once the backend exists).

### 3.1 Optional Spring Boot backend service (Compose profile `backend`)

`compose.yaml` also contains a `backend` service, because the team assignment mentions PostgreSQL **and** the Spring Boot backend. It is assigned to the profile `backend`, so it is **ignored by default** and `docker compose up -d` starts PostgreSQL only (checked with `docker compose config --services`, which lists only `postgres`; with `--profile backend` it lists `postgres` and `backend`). Reason: there is no `backend/` project yet, so an always-on backend service would make `docker compose up` fail.

```yaml
  backend:
    profiles: ["backend"]
    build:
      context: ./backend
    container_name: hamyar-backend
    restart: unless-stopped
    depends_on:
      postgres:
        condition: service_healthy
    environment:
      DB_HOST: postgres          # service name, NOT localhost
      DB_PORT: 5432
      POSTGRES_DB: ${POSTGRES_DB:-hamyar}
      POSTGRES_USER: ${POSTGRES_USER:-hamyar_user}
      POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?Set POSTGRES_PASSWORD in .env (copy .env.example)}
      SPRING_PROFILES_ACTIVE: dev
    ports:
      - "127.0.0.1:${BACKEND_PORT:-8080}:8080"
```

- `depends_on ... service_healthy` makes the backend wait for the PostgreSQL health check.
- Enable it only after `backend/Dockerfile` exists: `docker compose --profile backend up -d --build`.
- Tests must never run against the `hamyar` database (see B1-16 section 1).

## 4. `.env.example`, `.gitignore`, and commands

`.env.example` (committed — placeholders only):

```dotenv
POSTGRES_DB=hamyar
POSTGRES_USER=hamyar_user
POSTGRES_PASSWORD=CHANGE_ME_local_dev_password
POSTGRES_PORT=5432
# Only used when the optional `backend` Compose profile is enabled (no backend exists yet)
BACKEND_PORT=8080
```

Create the local file: PowerShell `Copy-Item .env.example .env`, Git Bash `cp .env.example .env`; then edit `POSTGRES_PASSWORD`.

`.gitignore` relevant entries (full file exists):

```gitignore
.env
.env.*
!.env.example
```

Commands (run in the folder containing `compose.yaml`):

| # | Goal | Command |
|---|---|---|
| 1 | Docker installed / running | `docker --version`, `docker compose version`, `docker info` (fails with "cannot connect to the docker API" if Docker Desktop is not started) |
| 2 | Validate config | `docker compose config` (use `--quiet` for a silent check) |
| 3 | Start detached | `docker compose up -d` (or `up -d --wait` to block until healthy) |
| 4 | Status / health | `docker compose ps` → `Up … (healthy)`; details: `docker inspect --format "{{.State.Health.Status}}" hamyar-postgres` |
| 5 | Logs | `docker compose logs postgres` · follow: `docker compose logs -f postgres` |
| 6 | Connect with psql | `docker compose exec postgres psql -U hamyar_user -d hamyar` (psql is inside the container; no host install needed). Useful: `\dt`, `\d appointments`, `\q` |
| 7 | Stop (keeps container + data) | `docker compose stop` |
| 8 | Restart | `docker compose start` or `docker compose up -d` — data preserved |
| 9 | Remove container (keeps data) | `docker compose down` — **never add `-v`** |
| 10 | Intentional reset (**deletes all DB data**) | `docker compose down -v`, then `docker compose up -d` (init scripts run again) |

Stop vs. remove vs. delete volume:
- **Stop** — process halted; container and data remain.
- **Remove (`down`)** — container and network deleted; the named volume with the data remains, so the next `up` reuses it.
- **Delete volume (`down -v` / `docker volume rm hamyar_hamyar_pgdata`)** — the data is gone permanently.

GUI clients (pgAdmin/DBeaver): host `localhost`, port `5432`, database `hamyar`, user `hamyar_user`, password from `.env`. (Not tested by me.)

## 5. Connection settings

| Parameter | From the host machine (IDE, DBeaver, Spring Boot run locally) | From another container on the Compose network |
|---|---|---|
| Host | `localhost` (or `127.0.0.1`) | `postgres` (the **service name**) |
| Port | `5432` (`POSTGRES_PORT`) | `5432` (always the container port) |
| Database | `hamyar` | `hamyar` |
| Username | `hamyar_user` | `hamyar_user` |
| Password | value of `POSTGRES_PASSWORD` in local `.env` | same |
| JDBC URL | `jdbc:postgresql://localhost:5432/hamyar` | `jdbc:postgresql://postgres:5432/hamyar` |

Inside a container, `localhost` means *that container itself*, not your PC and not the database container — a backend container using `localhost:5432` will fail. If you change `POSTGRES_PORT` (e.g. to 5433) only the host-side port changes.

## 6. Optional Spring Boot integration (example — no backend exists yet)

Dependency (Maven): `org.postgresql:postgresql` (runtime) and `spring-boot-starter-data-jpa`. Example `backend/src/main/resources/application.yml` — **to be added to the future project**:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${POSTGRES_DB:hamyar}
    username: ${POSTGRES_USER:hamyar_user}
    password: ${POSTGRES_PASSWORD}      # no default on purpose
  jpa:
    hibernate:
      ddl-auto: validate                # schema comes from SQL, Hibernate only checks it
    open-in-view: false
```

**About `SPRING_PROFILES_ACTIVE: dev` (documentation only; no backend files are created by this note).** In `compose.yaml` this variable activates a Spring profile named `dev` for the optional `backend` service. That profile is expected to hold development-only overrides, for example verbose logging, `spring.jpa.show-sql: true`, relaxed CORS for `localhost`, and, if a developer wants it, the JDBC URL of the `hamyar_test` database. The base `application.yml` should contain the production-safe defaults, and `application-dev.yml` is **not created yet**: it will be added once the backend project exists. It is noted here so that the Compose file and the backend configuration do not diverge silently.

Spring Boot does **not** read `.env` by itself: set the variables in the IDE run configuration, export them in the shell, or (later) pass them via `environment:`/`env_file:` of a Compose backend service with `DB_HOST=postgres`. Never commit real passwords to `application.yml`.

Example `backend/Dockerfile` for the future project (**example only, not built or tested**: it assumes a Maven project with the Maven wrapper and Java 21; adjust to the real project):

```dockerfile
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
RUN ./mvnw -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

With the `application.yml` above, the container receives `DB_HOST=postgres` from Compose, so the JDBC URL becomes `jdbc:postgresql://postgres:5432/hamyar`. When the backend runs on the host (IDE), `DB_HOST` is unset and the default `localhost` is used.

## 7. Security and reliability review

| Check | Status |
|---|---|
| `.env` ignored, `.env.example` tracked | **Verified** after `git init`: `git check-ignore -v .env` matches rule `.gitignore:2`, `.env.example` is un-ignored (`.gitignore:4`), and `git status --short -uall` does not list `.env`. |
| Placeholders only in `.env.example` | Yes |
| Compose has no hardcoded password | Yes; missing password → error (verified) |
| Persistence | Named volume `hamyar_hamyar_pgdata`; verified by probe row surviving `down` + `up` |
| Health check valid | `pg_isready`; container reported `healthy` |
| Not exposed to the network | Bound to `127.0.0.1`; verified in `docker compose ps` output (`127.0.0.1:5432->5432/tcp`) |
| Production? | **No.** Needs secrets management, TLS, backups, non-published port, resource limits, pinned image digest. Listed as future work. |

Troubleshooting:
- *`cannot connect to the docker API`* → start Docker Desktop, wait for "Engine running".
- *`Bind for 127.0.0.1:5432 failed: port is already allocated`* (this exact message was reproduced with a second container on the same port) → another PostgreSQL or container uses the port. Find it with `docker ps` or PowerShell `Get-NetTCPConnection -LocalPort 5432`. Set `POSTGRES_PORT=5433` in `.env`, run `docker compose up -d`, and use port 5433 on the host.
- *`required variable POSTGRES_PASSWORD is missing`* → `.env` missing; copy `.env.example`.
- *Container `unhealthy`/restarting* → `docker compose logs postgres`. A frequent cause is a failing script in `db/init` (the error is printed with the file name).
- *Changed password in `.env` but login with new password fails* → the password is only applied when the volume is first initialised; reset the dev volume or `ALTER USER`.
- *Schema edits not applied* → init scripts run only on an empty volume.

## 8. Verification checklist and observed results

| Step | Command | Expected | Observed on my machine |
|---|---|---|---|
| 1 | `docker compose config` | prints resolved config, exit 0 | OK (volume `hamyar_hamyar_pgdata`, port bound to 127.0.0.1) |
| 1b | same without `.env` | error about `POSTGRES_PASSWORD` | OK, error shown |
| 2 | `docker compose up -d` | network, volume, container created | OK |
| 3 | `docker compose ps` | `Up … (healthy)` | `Up 14 seconds (healthy)`, `127.0.0.1:5432->5432/tcp` |
| 4 | `docker compose logs postgres` | init scripts run, "database system is ready to accept connections" | OK; 12 tables created, 4 + 2 + 10 reference rows inserted, PostgreSQL 16.14 |
| 5 | `docker compose exec postgres psql … -c "SELECT …"` | query works | OK (`roles` returns 4 rows, 12 tables in `public`) |
| 6 | Create probe table → `docker compose down` → `up -d --wait` → select | probe row still present | OK: row `survives recreation` returned; probe table dropped afterwards |
| 7 | Constraint self-test | 35 PASS | 35/35 PASS (see B1-07) |
| 8 | `docker compose down -v` reset | volume removed, fresh init on next `up` | OK: volume removed; after up -d --wait the container was healthy with 12 tables and 0 users, and the 35 constraint checks passed again on the fresh database |

The first `docker pull` attempt failed because Docker Desktop was not running; it was started with `docker desktop start` and the steps above were then run.

### 8.1 Connecting from DBeaver or pgAdmin (**not yet executed**)

I did not run a GUI client. Procedure to execute and tick off:

1. Start the database: `docker compose up -d --wait` (expected: container `Healthy`).
2. Create a new PostgreSQL connection with: **Host** `localhost` · **Port** `5432` (or your `POSTGRES_PORT`) · **Database** `hamyar` · **Username** `hamyar_user` · **Password** the value of `POSTGRES_PASSWORD` in your local `.env`.
3. Press *Test Connection*. Expected: success (the driver may offer to download the PostgreSQL JDBC driver on first use).
4. Open the `public` schema. Expected: 12 tables (`roles`, `users`, `specialties`, `doctors`, `session_types`, `availability_slots`, `appointments`, `reminders`, `family_contacts`, `notification_settings`, `notification_deliveries`, `ai_assessments`); `roles` has 4 rows.
5. Equivalent command-line check that **was** executed: `docker compose exec postgres psql -U hamyar_user -d hamyar -c "\dt"`.

Status: `Not Run` (GUI). If the connection fails, check that the container is healthy, that the port matches `.env`, and that no local PostgreSQL service occupies 5432.

### 8.2 Known limitations

- No backend or frontend exists yet; the `backend` Compose profile is unverified beyond `docker compose config`.
- No DBeaver/pgAdmin connection has been tested.
- Tested only on Windows with Docker Desktop (not macOS or Linux).
- The Mermaid diagram was parser-checked with the `mermaid` library but not viewed in a browser/editor renderer.
- The application-level concurrency test (APT-009) is planned but not run; only the database-level concurrency check was executed.
- Development setup only: not production-hardened.
