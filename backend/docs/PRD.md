# PRD — Multi-Provider Video Calling System
## Hamyar Health

**Product:** Hamyar Health  
**Feature:** Multi-Provider Virtual Appointment & Video Calling  
**Document Type:** Product Requirements Document  
**Priority:** High  
**Status:** Proposed

---

# 1. Overview

## 1.1. Objective

The objective is to develop a reliable, extensible, and fault-tolerant video calling system for Hamyar Health that supports multiple video communication providers.

The system must allow doctors and patients to attend virtual appointments through a unified interface, regardless of the underlying video communication provider.

The system must support three providers:

1. Jitsi as a Service (JaaS)
2. Shared Fallback Link
3. Self-hosted Jitsi Meet (Open Source)

The final architecture must automatically select the most appropriate available provider according to a predefined priority.

## 1.2. Development Philosophy

Development must follow an incremental approach.

The existing JaaS implementation and Shared Fallback Link infrastructure must be inspected and completed before introducing Self-hosted Jitsi.

The project must preserve existing functionality and avoid unnecessary rewrites.

---

# 2. Business Goals

The system must achieve the following goals:

- Provide reliable video consultations between doctors and patients.
- Reduce dependency on a single video communication provider.
- Maintain access to virtual appointments when a provider becomes unavailable.
- Support local development and testing without requiring a production server.
- Provide a consistent user experience across all providers.
- Ensure secure access to virtual appointment rooms.
- Allow future video providers to be integrated without modifying the core appointment workflow.

---

# 3. Provider Architecture

The final provider priority must be:

| Priority | Provider | Description |
|---|---|---|
| 1 | Self-hosted Jitsi | Open-source Jitsi infrastructure managed by Hamyar Health |
| 2 | JaaS | Jitsi as a Service |
| 3 | Shared Fallback Link | Alternative shared meeting URL |

## 3.1. Provider Selection

The backend must be responsible for selecting the provider.

The frontend must not independently determine provider availability or choose a fallback provider.

The backend must:

1. Check provider availability.
2. Select the highest-priority eligible provider.
3. Create or retrieve the corresponding virtual session.
4. Provide authorized connection information to the doctor and patient.
5. Record the selected provider and its relevant metadata.

## 3.2. Provider Consistency

Both participants of the same appointment must use the same provider and meeting room.

The system must prevent the doctor and patient from receiving different provider assignments for the same active virtual session.

Provider selection must be concurrency-safe.

The selected provider must remain stable during an active session unless a failover operation is explicitly initiated.

---

# 4. Development Phases

The implementation must be divided into four major phases.

# Phase 1 — JaaS Completion

## Objective

Audit, complete, and stabilize the existing JaaS integration before introducing other providers.

JaaS has already been substantially implemented in the backend. Therefore, this phase must focus on identifying and completing missing functionality rather than rewriting existing components.

## Functional Requirements

### 4.1. Room Management

- Create or retrieve a JaaS room for an authorized virtual appointment.
- Ensure that the doctor and patient join the same room.
- Prevent unauthorized room access.
- Associate every room with the correct appointment and virtual session.
- Handle duplicate room creation requests safely.

### 4.2. Authentication and Authorization

- Generate valid JaaS JWT tokens.
- Verify participant identity and role.
- Restrict room access to authorized appointment participants.
- Apply appropriate token expiration.
- Prevent unauthorized users from joining existing rooms.

### 4.3. Webhook Processing

- Process JaaS webhook events reliably.
- Handle participant join and leave events.
- Update virtual session states.
- Prevent duplicate webhook processing.
- Handle out-of-order webhook events safely.
- Validate webhook authenticity.

### 4.4. Frontend Integration

- Integrate the existing backend JaaS endpoints.
- Allow doctors and patients to join virtual appointments.
- Handle loading, connection, and failure states.
- Display appropriate error messages.
- Handle leaving and rejoining a meeting.

### 4.5. Testing

The following scenarios must be tested:

- Doctor successfully joins a meeting.
- Patient successfully joins the same meeting.
- Both participants can communicate.
- Unauthorized users cannot join.
- Expired JWT tokens are rejected.
- Duplicate requests do not create inconsistent rooms.
- Webhook events update the session correctly.
- Participant disconnection is handled correctly.

## Acceptance Criteria

- Existing JaaS functionality works end-to-end.
- Doctor and patient can successfully complete a virtual appointment.
- Backend authorization is enforced.
- Webhook processing is reliable and idempotent.
- Relevant backend and frontend regression tests pass.
- Existing appointment and payment functionality remains unaffected.

---

# Phase 2 — Shared Fallback Link

## Objective

Complete the existing backend infrastructure for providing a shared alternative meeting link when JaaS is unavailable.

The shared link must be provided to both the doctor and patient for the same appointment.

Important: A shared URL is only a meeting entry point. The underlying destination must provide an actual communication service.

## Functional Requirements

### 4.6. Shared Link Management

- Inspect the existing fallback-link implementation.
- Complete the existing implementation wherever possible.
- Generate or retrieve a shared meeting link for the appointment.
- Ensure both participants receive exactly the same meeting URL.
- Associate the fallback link with the correct virtual session.
- Prevent unauthorized users from obtaining the link.
- Support link expiration and session lifecycle management.

### 4.7. Security

- Only authorized appointment participants may obtain the link.
- Links must not expose sensitive patient information.
- The system must prevent unauthorized reuse.
- Link expiration must be configurable.
- The backend must validate appointment eligibility before returning the link.

### 4.8. Frontend Integration

- Display the fallback meeting link to both participants.
- Provide a clear action to open the meeting.
- Display an appropriate message when the primary provider is unavailable.
- Handle expired or invalid links.

## Acceptance Criteria

- Doctor and patient receive the same fallback link.
- Unauthorized users cannot retrieve the link.
- Link expiration is enforced.
- The fallback flow works independently of JaaS.
- Existing JaaS functionality remains unchanged.
- Relevant regression tests pass.

---

# Phase 3 — Self-hosted Jitsi Meet Integration

## Objective

Introduce an independently managed, open-source Jitsi Meet deployment as the highest-priority video communication provider.

The initial implementation must support local development and testing without requiring a production VPS.

## 4.9. Infrastructure Requirements

Use the official Jitsi Docker deployment:

https://github.com/jitsi/docker-jitsi-meet

Required components:

- Jitsi Web
- Prosody
- Jicofo
- Jitsi Videobridge (JVB)

The infrastructure must:

- Run locally using Docker Compose.
- Use configurable environment variables.
- Support persistent configuration and required volumes.
- Provide health checks where supported.
- Support JWT-based authentication.
- Avoid conflicts with existing Hamyar Health Docker services.
- Keep secrets outside version control.

The Jitsi deployment must initially be independent of the existing Hamyar Health Docker Compose stack.

Production deployment must be configurable separately.

## 4.10. Backend Integration

Introduce Self-hosted Jitsi as an additional video provider.

Requirements:

- Implement a dedicated provider integration.
- Generate and validate appropriate Jitsi JWT tokens.
- Create or retrieve appointment-specific rooms.
- Authorize doctor and patient access.
- Provide connection information to the frontend.
- Handle room and session lifecycle.
- Support provider-specific configuration without exposing infrastructure details to the frontend.

Existing JaaS implementation must remain functional.

## 4.11. Frontend Integration

The frontend must support Self-hosted Jitsi using the official Jitsi IFrame API or an appropriate React integration.

Requirements:

- Join the assigned room.
- Authenticate using backend-issued credentials.
- Support audio and video.
- Support screen sharing.
- Handle connection errors.
- Handle leaving and rejoining.
- Provide a consistent experience with JaaS.

## 4.12. Local Testing

The system must support the following local test setup:

- Hamyar Health Backend running locally.
- Hamyar Health Frontend running locally.
- Self-hosted Jitsi running through Docker Compose.
- Two separate browser sessions.
- One doctor account.
- One patient account.

Both participants must be able to join the same appointment room and communicate successfully.

JaaS may remain a cloud-based dependency during local testing.

## Acceptance Criteria

- All required Jitsi services start successfully.
- Health checks correctly identify service availability.
- Doctor and patient can join the same room.
- JWT authentication works.
- Unauthorized room access is rejected.
- Audio and video communication work.
- Existing JaaS functionality is preserved.
- Local development does not require a production server.

---

# Phase 4 — Automatic Provider Selection and Failover

## Objective

Introduce centralized provider selection and automatic failover across all supported providers.

This phase must integrate the three providers into a unified architecture.

## 4.13. Provider Priority

The provider selection algorithm must follow this priority:

1. Self-hosted Jitsi
2. JaaS
3. Shared Fallback Link

The backend must select the first eligible provider.

## 4.14. Health Monitoring

The system must monitor provider availability.

For Self-hosted Jitsi, monitoring should consider:

- Jitsi Web availability.
- Prosody health.
- Jicofo health.
- JVB availability.
- Relevant signaling and media connectivity checks.

For JaaS, monitoring should consider:

- Service connectivity.
- Authentication failures.
- Room creation failures.
- Provider errors and timeouts.

The system must distinguish between:

- Provider unavailable.
- Provider temporarily degraded.
- Authentication or configuration failure.
- Individual participant connection failure.

A single participant connection problem must not automatically be interpreted as a global provider outage.

## 4.15. Automatic Failover

The system must implement the following behavior:

| Self-hosted Jitsi | JaaS | Selected Provider |
|---|---|---|
| Available | Available | Self-hosted Jitsi |
| Unavailable | Available | JaaS |
| Available | Unavailable | Self-hosted Jitsi |
| Unavailable | Unavailable | Shared Fallback Link |

The provider must be selected and persisted for each virtual session.

## 4.16. Active Session Failure

If a provider fails after a meeting has already started:

- Detect the failure.
- Record the failure reason.
- Select the next eligible provider.
- Create or retrieve a replacement meeting.
- Provide new connection information to both participants.
- Notify both participants that reconnection is required.
- Preserve the original appointment association.
- Record the failover operation.

The system must not claim that an active media session can transparently migrate between providers.

Both participants may need to leave the previous room and join the replacement room.

## 4.17. Concurrency and Reliability

- Provider selection must be concurrency-safe.
- Duplicate failover operations must be prevented.
- Room creation must be idempotent where possible.
- A session must not receive conflicting provider assignments.
- Failed provider attempts must be logged.
- Provider recovery must not automatically switch active sessions back to a higher-priority provider.
- Failover attempts must be bounded and protected against infinite retry loops.

## Acceptance Criteria

- Self-hosted Jitsi is selected when available.
- JaaS is selected when Self-hosted Jitsi is unavailable.
- Shared Fallback Link is selected when both primary providers are unavailable.
- Both participants receive the same provider and room.
- Active-session failure is handled through controlled reconnection.
- Provider recovery does not unexpectedly interrupt active meetings.
- Concurrent requests cannot create inconsistent sessions.

---

# 5. Data Model Requirements

The implementation must first inspect the existing VirtualSession and appointment-related entities.

Do not create duplicate entities or unnecessary migrations.

If the current schema does not support the required functionality, extend it using appropriate Flyway migrations.

Potential provider metadata:

| Field | Description |
|---|---|
| provider | Selected provider |
| room_name | Provider-specific room identifier |
| meeting_url | Meeting entry URL |
| provider_status | Provider/session status |
| fallback_reason | Reason for fallback |
| failover_count | Number of failover operations |
| started_at | Actual meeting start time |
| ended_at | Actual meeting end time |

Suggested provider enum:

- SELF_HOSTED_JITSI
- JAAS
- FALLBACK_LINK

Suggested provider status:

- AVAILABLE
- DEGRADED
- UNAVAILABLE
- UNKNOWN

Actual session status must remain consistent with the existing Hamyar Health domain model.

---

# 6. API Requirements

Inspect existing API contracts before introducing new endpoints.

Avoid breaking changes.

Potential API capabilities:

| Capability | Description |
|---|---|
| Get virtual session | Retrieve appointment meeting information |
| Join virtual session | Authorize participant and provide connection credentials |
| Provider status | Retrieve relevant provider/session availability |
| End virtual session | Complete the virtual meeting |
| Reconnect | Obtain replacement connection information |
| Failover event | Record provider transition |

The frontend must not receive provider secrets, signing keys, or internal infrastructure credentials.

---

# 7. Security Requirements

- All meeting access must be authorized by the backend.
- Only the assigned doctor and patient may join an appointment.
- JWT signing secrets must remain server-side.
- Meeting tokens must have appropriate expiration.
- Provider-specific authentication must be enforced.
- Fallback links must be protected against unauthorized access.
- Webhook signatures must be validated.
- Sensitive information must not be written to logs.
- Meeting access must respect appointment ownership and eligibility.
- Provider switching must not bypass existing authorization checks.

---

# 8. Observability and Logging

The system must provide enough information to diagnose provider failures.

Important events:

- Provider health status changes.
- Provider selection.
- Room creation.
- Participant authorization.
- Meeting join and leave.
- Webhook processing.
- Provider failure.
- Failover initiation and completion.
- Reconnection.

Logs must include relevant session and appointment identifiers without exposing JWTs or sensitive meeting credentials.

---

# 9. Testing Strategy

Testing must cover unit, integration, and end-to-end scenarios.

Required scenarios:

1. All providers available.
2. Self-hosted Jitsi unavailable.
3. JaaS unavailable.
4. Both primary providers unavailable.
5. Room creation failure.
6. Invalid JWT.
7. Unauthorized participant.
8. Doctor joins before patient.
9. Patient joins before doctor.
10. Simultaneous join requests.
11. Provider failure before meeting start.
12. Provider failure during an active meeting.
13. Provider recovery.
14. Reconnection after failover.
15. Expired fallback link.
16. Duplicate webhook events.
17. Out-of-order webhook events.

Existing regression tests must be rerun after each relevant phase.

---

# 10. Non-Functional Requirements

- Maintainability: Provider integrations must be isolated.
- Extensibility: Additional providers must be addable without rewriting the appointment workflow.
- Reliability: Provider failure must not corrupt virtual session state.
- Security: Meeting access must be centrally authorized.
- Performance: Health checks must not delay user-facing join requests unnecessarily.
- Testability: Providers and health checks must support controlled failure simulation.
- Local Development: Self-hosted Jitsi must be testable locally.
- Compatibility: Existing appointment, payment, authentication, and notification behavior must remain intact.

---

# 11. Constraints and Out of Scope

The following are outside the initial scope unless required by the existing implementation:

- Recording consultations.
- Transcribing meetings.
- AI analysis of medical conversations.
- Replacing the existing appointment lifecycle.
- Replacing the existing payment system.
- Implementing a custom WebRTC media server.
- Transparent live migration of active media streams between providers.

---

# 12. Final Definition of Done

The feature is complete when:

1. JaaS works reliably.
2. Shared Fallback Link works reliably.
3. Self-hosted Jitsi works locally and can be configured for production.
4. The backend centrally manages provider selection.
5. Provider priority is respected.
6. Automatic failover works.
7. Doctor and patient consistently receive the same meeting information.
8. Active meeting failures are handled through controlled reconnection.
9. Security and authorization tests pass.
10. Existing backend and frontend regression suites pass.
11. No existing appointment or payment behavior is unintentionally changed.
12. Technical documentation and deployment instructions are updated.

---

# 13. Implementation Governance

Development must follow the four phases in their specified order.

Before each phase:

- Inspect the current repository state.
- Review relevant branches, diffs, and commit history.
- Identify the correct base branch.
- Inspect existing implementations and tests.
- Identify reusable components.
- Define the exact scope of the phase.

After each phase:

- Run relevant unit tests.
- Run integration tests.
- Run applicable existing regression tests, including tests previously executed in earlier phases.
- Review the complete diff.
- Report migrations, configuration changes, and API changes.
- Document unresolved issues.
- Do not push or merge changes unless explicitly authorized.

Do not start the next phase until the current phase has been reviewed and its final report has been provided.

All changes must preserve existing Hamyar Health functionality unless explicitly required by this PRD.

---

**End of PRD**
