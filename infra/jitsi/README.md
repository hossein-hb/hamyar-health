# Jitsi Meet — self-hosted video for Hamyar Health

Infrastructure only. This directory prepares the Jitsi stack that
[Phase 2](../../docs/) designed; it does not change, wrap or start any Hamyar
application service, and it is not part of `compose.yaml` at the repository
root.

| | |
|---|---|
| Upstream | <https://github.com/jitsi/docker-jitsi-meet> |
| Pinned release | `stable-11509-2` (published 2026-12-03) |
| Images | `ghcr.io/jitsi/{web,prosody,jicofo,jvb}:stable-11509-2` |
| Compose project | `hamyar-jitsi` (isolated from `hamyar-hibernate`) |
| Public hostname | `meet.<your-domain>` (placeholder `meet.example.com`) |
| Status | prepared, **not started** |

---

## 1. Services

`docker-compose.yaml` is the upstream file for the pinned tag, unmodified except
for the port binding of `web` (see §2). All four services are required; there is
no optional component in a consultation-only deployment.

| Service | Image | Role | Reachable from |
|---|---|---|---|
| `web` | `jitsi/web` | Serves the Jitsi web app, the `/config.js` runtime config, and proxies XMPP-over-WebSocket and Colibri-WS to the other containers. | `127.0.0.1:8000` (HTTP), behind the edge proxy |
| `prosody` | `jitsi/prosody` | XMPP server. Authenticates every participant with the JWT issued by the Hamyar backend and enforces `moderator`. | internal `meet.jitsi` network only |
| `jicofo` | `jitsi/jicofo` | Conference focus: creates rooms, picks a bridge, manages moderator rights. | internal network; REST `127.0.0.1:8888` (loopback) |
| `jvb` | `jitsi/jvb` | Video bridge: terminates WebRTC media and forwards RTP between participants. | internal network; **UDP 10000 public**; Colibri `127.0.0.1:8080` (loopback) |

Deliberately absent: `jibri` (recording), `jigasi` (SIP), `etherpad`,
`whiteboard`, `coturn`. None is needed for doctor–patient consultations, and
each adds services, ports and attack surface. `ENABLE_RECORDING=0` is set
explicitly in `.env.example`.

## 2. Isolation from the Hamyar stack

- Separate Compose project (`name: hamyar-jitsi`), separate file, separate
  network (`meet.jitsi`, created by this file), separate `CONFIG` directory.
- **No edit to the root `compose.yaml`.** The backend only needs environment
  variables in a later phase; the two stacks do not talk to each other over
  Docker at all (see §9).
- Published ports:
  - `127.0.0.1:8000` / `127.0.0.1:8443` — the only local change to the upstream
    file. Upstream publishes these on all interfaces; binding them to loopback
    means the only public entry point is the edge reverse proxy on 443.
  - `10000/udp` — media, must be public (§7).
  - `127.0.0.1:8888` (jicofo REST) and `127.0.0.1:8080` (jvb Colibri) — loopback
    in the upstream file already; no management port is exposed.
- `read_only: true` + `tmpfs` on every container (upstream default).

## 3. Persistent configuration and storage

Everything generated at first start lives under `CONFIG`, i.e. `infra/jitsi/config`
because `CONFIG=./config` is resolved against this directory. It is git-ignored
by `infra/jitsi/.gitignore`.

```
infra/jitsi/
├── docker-compose.yaml     upstream compose (pinned tag)
├── .env.example            template, tracked
├── .env                    real secrets, git-ignored, created by you
├── gen-passwords.sh        fills the empty secrets in .env
└── config/                 created by the containers, git-ignored
    ├── web/                nginx site config, config.js, TLS material
    ├── storage/web/        uploads/avatars volume
    ├── storage/transcripts/
    ├── tmp/web-load-test/
    ├── prosody/config/     virtual hosts, JWT module config
    ├── prosody/prosody-plugins-custom/
    ├── storage/prosody/    accounts (focus, jvb) and MUC state
    ├── jicofo/             jicofo.conf
    └── jvb/                jvb.conf, sip-communicator.properties
```

Backup scope: `config/` **and** `.env` (losing `.env` loses the shared JWT
secret and the internal XMPP passwords, and `config/` then disagrees with it).
`config/storage/web` holds only throw-away uploads; it can be excluded to keep
backups small.

Ownership: the containers run with fixed UIDs and write into `config/` as root.
Create the tree before the first start so nothing ends up root-owned inside a
checkout that a normal user later cannot clean up:

```bash
sudo mkdir -p /srv/hamyar-jitsi && sudo chown "$USER" /srv/hamyar-jitsi
# then point CONFIG at it, e.g. CONFIG=/srv/hamyar-jitsi/config
```

`CONFIG=./config` is convenient for a first look; `/srv/hamyar-jitsi/config`
is the recommended value for a real server, so a redeploy of the checkout does
not touch state.

## 4. Environment variables

`cp .env.example .env && ./gen-passwords.sh`, then edit the three values marked
**edit** below.

| Variable | Required | Purpose |
|---|---|---|
| `CONFIG` | yes | State/config root (§3). |
| `TZ` | yes | `Asia/Tehran` — Hamyar's business time zone. |
| `HTTP_PORT` / `HTTPS_PORT` | yes | Host ports for `web`, loopback-bound. |
| `PUBLIC_URL` | yes | `https://meet.<domain>`, no trailing slash. Drives `config.js`, the room URLs and the WebSocket endpoints. |
| `DISABLE_HTTPS` | yes | `1` — TLS is terminated by the edge proxy (§6). |
| `ENABLE_HTTP_REDIRECT` | yes | `0` — the container must not redirect to a port it does not serve. |
| `ENABLE_XMPP_WEBSOCKET` | yes | `1` — signalling over WebSocket; required behind a proxy. |
| `JVB_PORT` | yes | `10000` — the single media UDP port. |
| `JVB_ADVERTISE_IPS` | **edit** | Public IPv4 of the server. Wrong value = calls connect then fail with no media. |
| `ENABLE_AUTH` | yes | `1`. |
| `AUTH_TYPE` | yes | `jwt` — no local user database in Jitsi. |
| `ENABLE_GUESTS` | yes | `0` — an anonymous visitor cannot create or enter a room. |
| `ENABLE_LOBBY` | choice | `0` participant joins at once; `1` waits for the doctor (see §10). |
| `JWT_APP_ID` | yes | Shared with the backend `HAMYAR_JITSI_APP_ID` (`hamyar`). |
| `JWT_APP_SECRET` | **generated** | Shared with `HAMYAR_JITSI_APP_SECRET`. 32 bytes hex. |
| `JWT_ACCEPTED_ISSUERS` | yes | `hamyar` — must equal the backend's `iss`. |
| `JWT_ACCEPTED_AUDIENCES` | yes | `jitsi` — must equal the backend's `aud`. |
| `JWT_ALLOW_EMPTY` | yes | `0` — unsigned/empty tokens refused. |
| `JICOFO_AUTH_PASSWORD`, `JVB_AUTH_PASSWORD`, `JICOFO_COMPONENT_SECRET` | **generated** | Internal XMPP credentials. Never leave the Docker network, never reused across services. |
| `JITSI_IMAGE_REPO` / `JITSI_IMAGE_VERSION` | yes | Pinned image coordinates; do not float. |

The backend side of this contract (`HAMYAR_JITSI_DOMAIN`, `HAMYAR_JITSI_APP_ID`,
`HAMYAR_JITSI_APP_SECRET`, `HAMYAR_JITSI_TOKEN_TTL`, `HAMYAR_JITSI_ENABLED`) is
Phase 4 work and is **not** added to the root `compose.yaml` yet.

## 5. Meeting domain

- One dedicated hostname, `meet.<your-domain>`, A/AAAA record to this server.
- It must be a **separate subdomain from the Hamyar app**, not a path prefix:
  Jitsi expects to be served from the root of its host, and this keeps the
  certificate, CSP and firewall rules independent of the SPA.
- The hostname must equal `PUBLIC_URL` and the `sub` claim the backend signs;
  prosody rejects a token whose `sub` is not this domain.
- No wildcard certificate is required — one SAN entry is enough.

## 6. HTTPS requirements

1. **The SPA and Jitsi must both be HTTPS.** `getUserMedia` (camera and
   microphone) only works in a secure context, so `http://…:13000` cannot be
   used for a real consultation.
2. **TLS terminates at the edge proxy**, not in the container: with
   `DISABLE_HTTPS=1` the `web` service speaks plain HTTP on `127.0.0.1:8000`.
   Use `infra/nginx/meet.conf.example` as the server block; it also carries the
   WebSocket upgrade for `/xmpp-websocket` and `/colibri-ws/`.
3. Certificate: any ACME client on the host. Port **80/tcp** must stay open for
   the HTTP-01 challenge (or use DNS-01 and skip 80).
4. Headers the proxy must set: `Host`, `X-Forwarded-Proto: https`,
   `X-Forwarded-For`. Without `X-Forwarded-Proto` Jitsi generates `http://`
   asset URLs and the room page loads blank.
5. Framing on **this** host: `frame-ancestors https://app.<your-domain>` so only
   the Hamyar SPA may embed it. On the Hamyar side, the SPA's CSP must allow
   `frame-src https://meet.<your-domain>` and `Permissions-Policy` must grant
   `camera`/`microphone` to it — a missing `frame-src` shows an empty iframe
   with no server-side error.
6. The backend's own `frame-ancestors 'none'` / `X-Frame-Options: DENY`
   (`SecurityConfig`) is unrelated and must stay as it is: it applies to JSON
   API responses only.

## 7. Firewall — required TCP and UDP ports

| Port | Proto | Source | Required | Why |
|---|---|---|---|---|
| 443 | TCP | anywhere | **yes** | Web app + signalling (`/xmpp-websocket`, `/colibri-ws`) through the edge proxy. |
| 80 | TCP | anywhere | yes (ACME) | Certificate issuance/renewal and HTTP→HTTPS redirect. |
| 10000 | **UDP** | anywhere | **yes** | All RTP media (§8). |
| 22 | TCP | admin IPs only | operational | SSH. |
| 8000, 8443 | TCP | — | no | Loopback only; never open them. |
| 8888, 8080 | TCP | — | no | jicofo REST / jvb Colibri, loopback only. |
| 5222, 5269, 5280, 5347 | TCP | — | no | Internal XMPP; not published by the compose file. |
| 3478/udp, 5349/tcp | — | — | no | TURN is not deployed; see the note in §8. |

Example (ufw):

```bash
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw allow 10000/udp
sudo ufw reload
```

On a cloud provider, the same three rules must exist in the **provider's**
security group / firewall as well — a host firewall that allows 10000/udp while
the cloud firewall drops it produces exactly the symptom described in §8.

## 8. UDP 10000 — the port that decides whether calls work

Jitsi separates **signalling** from **media**:

- Signalling (join, mute, moderator, screen-share negotiation) travels over
  TCP 443 as WebSocket. It works even when media does not, which is why the
  room can look "connected" with black tiles.
- Media travels **directly** from each browser to `jvb` on **UDP 10000**. It is
  a *single multiplexed port*: every participant of every conference shares it,
  so the rule is one line, not a range. No port range is needed (the old
  `10000-20000/udp` advice belongs to non-Docker installs).
- The container's `10000` is published 1:1 (`'${JVB_PORT}:${JVB_PORT}/udp'`), so
  host and container port must stay equal. Changing `JVB_PORT` in `.env`
  changes both.
- `JVB_ADVERTISE_IPS` must contain the public IPv4. JVB advertises the address
  the browser will send media to; with a private address (or a forgotten value
  on a NAT'd host) ICE fails and participants see "something went wrong" or a
  frozen call.

Diagnostics, in order:

```bash
# 1. is the port bound and published?
docker compose -f infra/jitsi/docker-compose.yaml ps
ss -lunp | grep 10000

# 2. is it reachable from outside? (run on another machine)
nc -u -v meet.<your-domain> 10000

# 3. does JVB itself think it has connectivity?
docker compose -f infra/jitsi/docker-compose.yaml logs jvb | grep -i -E 'harvest|advertis|candidate'
```

**No TURN server is part of this deployment.** If a meaningful share of users
sit behind UDP-blocking corporate networks, calls will fail for them
specifically; the fix is a `coturn` service (3478/udp, 5349/tcp) plus
`TURN_HOST`/`TURN_SECRET` in `.env`, which is a later, separate decision.

## 9. How Jitsi's services talk to each other

```
browser ──443/TLS──▶ edge proxy ──http──▶ web:8000
                                            │  /xmpp-websocket  (WS)
                                            ▼
                                        prosody:5280  ◀── 5222 ── jicofo
                                            ▲                     │
                                            └──── 5222 ──── jvb ◀─┘ colibri (8080, internal)
browser ◀────────────── UDP 10000 (SRTP) ────────────────────────▶ jvb
```

| Path | Protocol | Notes |
|---|---|---|
| browser → edge → `web` | HTTPS → HTTP | TLS ends at the proxy; `X-Forwarded-Proto: https`. |
| browser → `web` | WebSocket `/xmpp-websocket` | Signalling; proxied by `web` to `prosody:5280`. |
| browser → `web` → `jvb` | WebSocket `/colibri-ws/` | Data channels (screen share, stats); `web` proxies to `jvb:8080`. |
| `jicofo` → `prosody` | XMPP 5222 as user `focus` | `JICOFO_AUTH_PASSWORD`; own virtual host `auth.meet.jitsi`. |
| `jvb` → `prosody` | XMPP 5222 as user `jvb` | `JVB_AUTH_PASSWORD`; joins the brewery MUC. |
| `jicofo` ↔ `jvb` | XMPP brewery + Colibri | Bridge selection happens over XMPP; media setup over Colibri. |
| browser ↔ `jvb` | **UDP 10000**, SRTP/DTLS | The only media path. |
| Hamyar backend → Jitsi | **none** | The backend only *signs* a JWT; it never calls Jitsi. Jitsi verifies the signature with the shared secret. |

All container-to-container traffic stays on the private `meet.jitsi` network.
`web` reaches `prosody` under the alias `xmpp.meet.jitsi`. Startup order is
`prosody` → `jicofo`/`jvb` → `web` (upstream `depends_on`); a `jvb` that is not
yet registered simply makes the first room wait.

## 10. Resource requirements

Target: a single small clinic / pilot, **up to 5 concurrent rooms of 2
participants** (the expected Hamyar load — one doctor and one patient per
consultation).

| Component | CPU | RAM | Disk |
|---|---|---|---|
| `web` + `prosody` | 0.5 vCPU | 512 MB | ~200 MB |
| `jicofo` | 0.5 vCPU | 1 GB heap (`JICOFO_MAX_MEMORY=1024m`) | ~100 MB |
| `jvb` (5 rooms × 2, 720p) | 2 vCPU | 2–3 GB heap (`VIDEOBRIDGE_MAX_MEMORY=3072m`) | ~100 MB |
| images + `config/` | — | — | ~3 GB |
| **Server total (recommended)** | **4 vCPU** | **8 GB** | **40 GB SSD** |

Bandwidth is the usual real constraint, not CPU: budget **~1.5–2.5 Mbit/s per
participant in each direction** at 720p (each participant's stream is relayed by
JVB), i.e. ~25 Mbit/s symmetric for a 2-person call and ~100 Mbit/s for five.
Scale the `jvb` (more bridges) rather than the other containers.

JVB is single-threaded per conference for forwarding; the numbers above assume
2–3 simultaneous conferences per vCPU. Do not run this stack on a 2 GB VPS.

## 11. Prepare, validate, and (later) start

Preparation is safe and offline except where noted. **Nothing here starts a
service**; step 5 is the only one that does, and it is not run yet.

```bash
# 1. environment + secrets (local only, no network)
cd infra/jitsi
cp .env.example .env
./gen-passwords.sh

# 2. edit the two host-specific values
#    PUBLIC_URL=https://meet.<your-domain>
#    JVB_ADVERTISE_IPS=<public IPv4>

# 3. validate the rendered configuration — no containers, no network
docker compose -f docker-compose.yaml config >/dev/null && echo "compose OK"

# 4. confirm nothing secret is tracked
git check-ignore -v infra/jitsi/.env infra/jitsi/config

# 5. NOT YET — needs authorization, DNS, certificate and firewall rules:
#    docker compose -f docker-compose.yaml pull
#    docker compose -f docker-compose.yaml up -d
```

After starting (later phase), verify in this order: `ps` shows four healthy
containers → `curl -I https://meet.<domain>` returns 200 → `/config.js`
contains the right `hosts` and no `anonymousdomain` → opening a room without a
token is **refused** → a doctor token has the moderator star and a patient token
does not.

## 12. Manual server configuration (not doable from this repository)

1. **DNS**: `meet.<your-domain>` A/AAAA → this server.
2. **Firewall**: open 80/tcp, 443/tcp, 10000/udp on the host *and* at the cloud
   provider (§7).
3. **TLS certificate** for `meet.<your-domain>` and its renewal timer.
4. **Edge proxy**: install `infra/nginx/meet.conf.example` as a server block,
   replace both hostnames and the certificate paths, `nginx -t`, reload.
5. **Docker Engine + Compose plugin** (the host needs only these; no Jitsi
   package is installed on the host itself).
6. **State directory** if `CONFIG` is moved to `/srv/hamyar-jitsi/config` (§3).
7. **Secret handover**: copy `JWT_APP_SECRET` and `JWT_APP_ID` into the Hamyar
   backend environment as `HAMYAR_JITSI_APP_SECRET` / `HAMYAR_JITSI_APP_ID`
   (Phase 4). Never paste them into a tracked file.
8. **Monitoring** (recommended): alert on `docker compose ps` not showing four
   running containers, and on UDP 10000 reachability from outside.
