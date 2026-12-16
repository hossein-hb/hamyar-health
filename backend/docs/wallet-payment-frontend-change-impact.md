# Wallet & Payment Frontend Change Impact Audit

> **Historical note:** This report records the pre-Stage-7/8 audit state. The patient wallet, appointment detail, booking/payment, and notification screens now exist; see `docs/features/patient-booking-payment.md` for the current verified frontend contract and `backend/docs/wallet-payment-frontend-integration.md` for the current API guide. Statements below such as "No typed client or UI found" describe the earlier snapshot, not the current tree.

**Audit mode:** read-only source inspection. The only file created for this task is this report.

## 1. Executive summary

The OpenAPI implementation does not change the Wallet/Payment endpoint paths or methods, and the reviewed API DTO component shapes remain represented by their existing Java records. The clearly identified runtime changes are additive CORS support for `Idempotency-Key`, a proper `400 VAL-001` response for missing required headers, and `405 VAL-001` instead of a generic `500` for an unsupported method. The frontend's shared error client can parse the new `400` contract and has status handling for `405`.

The repository frontend has **no dedicated Wallet, Payment, Refund, Doctor Financial, Withdrawal, Platform Financial, or Policy service/page** in the inspected source tree. Consequently, compatibility of those not-yet-implemented workflows with an existing feature cannot be asserted. It does contain a generic live Swagger API Explorer. That explorer loads `/v3/api-docs` through the frontend API proxy and uses the cookie/CSRF-aware request client, but it only renders path/query parameters and request bodies; it does not render or send header parameters. Therefore the API Explorer cannot complete a doctor withdrawal request because `Idempotency-Key` is required.

Other verified frontend/backend mismatches are present outside the Swagger change itself: the frontend reschedule helper sends `newSlotId` and `reason`, while the backend requires `slotId` and optionally accepts `sessionType`; the frontend page type calls the current-page property `number` while the backend returns `page`; and the frontend role union includes `ELDERLY`, while the backend enum contains only `PATIENT`, `DOCTOR`, and `ADMIN`. The deployed Nginx config rewrites the refresh-cookie path for its `/api` proxy, but the Vite development proxy does not; because the refresh cookie is scoped to `/auth`, it will not be sent to a dev request at `/api/auth/refresh` after a page reload.

**Assessment: READY WITH FRONTEND CHANGES.** Frontend feature work can begin using the OpenAPI document and integration guide, but the API Explorer needs header support if it is expected to execute withdrawals, and the existing reschedule/pagination/role contracts and dev refresh-cookie behavior should be reconciled. No existing financial workflow appears to be broken by the Swagger documentation-only changes; the repository has not implemented those workflows yet.

## 2. Frontend architecture and integration overview

- `frontend/src/services/apiClient.ts:3-4` uses `VITE_API_BASE_URL`, defaulting to `/api`.
- `frontend/vite.config.js:7-16` proxies `/api` to `http://localhost:8080` and strips the prefix.
- `frontend/nginx.conf:7-18,21-30` proxies `/api` to the backend and rewrites cookie path `/auth` to `/api/auth`.
- `frontend/src/services/apiClient.ts:28-89,97-107` obtains `GET /auth/csrf` when needed, reads `XSRF-TOKEN`, sends `X-XSRF-TOKEN` on state-changing requests, and uses `credentials: 'include'`.
- `frontend/src/services/apiClient.ts:162-177` passes through caller-provided headers, so a dedicated future withdrawal service can send `Idempotency-Key`. It does not add an `Authorization` Bearer header itself.
- `frontend/src/services/authService.ts:116-153` restores the session through the HttpOnly cookie and `POST /auth/refresh`. `frontend/src/services/authHttpIntegration.test.ts:214-237` covers restoration without access/refresh tokens in local storage.
- Existing service modules include `appointmentService.ts` and `adminService.ts`; neither defines financial operations. Patient, Doctor, and Admin pages inspected are appointment/administration screens, not wallet/payment screens.
- `frontend/src/features/api/ApiExplorerPage.tsx:121-131` loads the live `/v3/api-docs` document. Lines 238-280 render path parameters, query parameters, and request bodies. Lines 171-217 execute via `apiRequest` but do not construct custom operation-header values. Thus CSRF is supplied by the shared client, but `Idempotency-Key` is not.

## 3. Backend API changes and current route inventory

### 3.1 Change summary

| Change | Classification | Compatibility impact |
|---|---|---|
| OpenAPI operation summaries, descriptions, tags, parameter/schema annotations, and shared error documentation | **SAFE** | Documentation metadata; no endpoint path/method or financial service behavior change identified. |
| Bearer and cookie schemes plus CSRF header documentation | **SAFE** | Matches current `SecurityConfig`; does not alter authentication. |
| `Idempotency-Key` added to CORS allowed headers | **ADDITIVE** | Permits browser preflight for a required withdrawal header; it does not add origins. |
| Missing required request header maps to `400 VAL-001` | **SAFE** for the shared error client; **ADDITIVE** behavior for clients that previously saw a server error | `GlobalExceptionHandler.handleMissingHeader` now returns the standard envelope and empty `fieldErrors`. The frontend parses `status`, `code`, `message`, and array `fieldErrors`. |
| Unsupported HTTP method maps to `405 VAL-001` and `Allow` | **POTENTIAL BREAKING CHANGE** | Backend source documents that this used to fall through as `500 SRV-001`. The frontend has a `405` fallback; any consumer explicitly relying on the old 500 would need adjustment. |
| DTO Java record component names/types and route mappings | **SAFE** based on current source and implementation scope | No request/response record field change or path/method change was identified in the reviewed implementation. A historical source snapshot was not available for a byte-for-byte before/after comparison. |

### 3.2 Wallet and payment routes

| Method and path | Access and current behavior | Frontend status |
|---|---|---|
| `GET /wallet` | `PATIENT`; current patient's wallet, lazily created at zero balance. | No typed client or UI found. |
| `GET /wallet/transactions` | `PATIENT`; paginated wallet transactions. | No typed client or UI found. |
| `POST /wallet/topup` | `PATIENT`; `PaymentInitiateRequest`; `201`, pending simulated gateway payment. | No typed client or UI found. |
| `POST /payments/initiate` | `PATIENT`; wallet top-up via Mock Gateway; `201`. | No typed client or UI found. |
| `POST /payments/appointments/{appointmentId}/initiate` | `PATIENT` and appointment owner; no body; `201`; server uses booking price/policy. | No typed client or UI found. |
| `POST /payments/appointments/{appointmentId}/wallet` | `PATIENT` and appointment owner; no body; `200`; performs wallet payment/allocation. | No typed client or UI found. |
| `GET /payments` | Authenticated caller's own payments; pageable. | No typed client or UI found. |
| `GET /payments/{id}` | Authenticated payment owner or `ADMIN`. | No typed client or UI found. |
| `GET /payments/callback` | Public simulated gateway callback; no JWT/CSRF; generic acknowledgement only. | No callback handler found in frontend. |
| `GET /payments/{id}/refunds` | `PATIENT` owner or `ADMIN`; paginated patient-safe refund response. | No typed client or UI found. |
| `GET /admin/payments` | `ADMIN`; optional payment-status filter and pageable results. | `adminService.ts` has no financial call. |
| `GET /admin/payments/{id}/logs` | `ADMIN`; paginated payment logs. | No typed client or UI found. |
| `POST /payments/{id}/approve` | `ADMIN`; currently always conflicts for both supported purposes (`409 BIZ-004`). | Must not be presented as a functional frontend approval path. |
| `POST /payments/{id}/reject` | `ADMIN`; pending payment only; requires nonblank reason, max 500 characters. | No typed client or UI found. |

Source: `WalletController.java:32-83`; `PaymentController.java:41-230`; `AdminPaymentController.java:26-65`.

### 3.3 Financial, withdrawal, policy, and appointment routes

| Method and path | Access and current behavior | Frontend status |
|---|---|---|
| `GET /financial/doctor/me/summary` | `DOCTOR`; authenticated doctor's account summary. | No typed client or UI found. |
| `GET /financial/doctor/me/ledger` | `DOCTOR`; paginated ledger. | No typed client or UI found. |
| `POST /doctors/me/withdrawals` | `DOCTOR`; required `Idempotency-Key`; simulated synchronous completion; `201`. | No typed client/UI. Generic API Explorer cannot send the required header. |
| `GET /doctors/me/withdrawals` | `DOCTOR`; own paginated history. | No typed client or UI found. |
| `GET /doctors/me/withdrawals/{withdrawalId}` | `DOCTOR`; own record only; foreign record hidden as not found. | No typed client or UI found. |
| `GET /financial/admin/platform/summary` | `ADMIN`; platform account summary. | No typed client or UI found. |
| `GET /financial/admin/platform/ledger` | `ADMIN`; paginated platform ledger. | No typed client or UI found. |
| `GET`, `POST /financial/admin/commission-policy` | `ADMIN`; read/create-activate immutable policy version. | No typed client or UI found. |
| `GET`, `POST /financial/admin/cancellation-policy` | `ADMIN`; read/create-activate immutable policy version. | No typed client or UI found. |
| `PATCH /appointments/{id}/cancel` | `PATIENT` or `DOCTOR` party; optional body; appointment state response, no refund calculation. | Existing `appointmentService.cancelAppointment` calls this path. |
| `PATCH /appointments/admin/{id}/cancel` | `ADMIN`; optional reason body; appointment state response. | No corresponding financial-specific admin UI found. |
| `PATCH /appointments/admin/{id}/emergency-exemption` | `ADMIN`; required nonblank reason up to 255 characters. | No corresponding UI found. |
| `PATCH /appointments/{id}/reschedule` | Appointment party; required `slotId`, optional `sessionType`; response is the new appointment. | Existing helper's body does not match. |

Source: `FinancialController.java:30-107`; `CancellationPolicyController.java:23-60`; `DoctorWithdrawalController.java:30-87`; `AppointmentController.java:172-264`.

## 4. Frontend compatibility matrix

| Finding | Classification | Backend evidence | Frontend evidence and impact | Required action |
|---|---|---|---|---|
| Existing typed Wallet/Payment financial features are absent | **UNKNOWN** for compatibility of a feature not present; **FRONTEND CHANGE REQUIRED** to implement the requested workflows | Routes are exposed by the controllers above. | Inspected `frontend/src/services` has no wallet/payment/financial service; patient, doctor, and admin pages inspected do not invoke those APIs. | Build dedicated typed services/pages using the generated spec and handoff guide. Do not claim compatibility of nonexistent screens. |
| Swagger-backed API Explorer cannot send withdrawal idempotency header | **FRONTEND CHANGE REQUIRED** if this in-app explorer is expected to operate withdrawals | `DoctorWithdrawalController.java:54-61` requires `Idempotency-Key`; `SecurityConfig.java:241` permits it through CORS. | `ApiExplorerPage.tsx:238-280` renders only path/query/body inputs; `:171-217` invokes `apiRequest` without operation header parameters. The shared client adds CSRF but no idempotency key. Request reaches backend without the key and returns 400. | Add an operation-header control and pass its value through `apiRequest`'s `headers`, or use Swagger UI for this operation. |
| Withdrawal header is now allowed by CORS | **ADDITIVE** | `SecurityConfig.java:237-246` keeps configured exact allowed origins and adds only `Idempotency-Key` to allowed headers. `SecurityCorsTest.java:63-75` tests it; `:86-91` rejects a foreign origin. | Vite uses a same-origin `/api` proxy (`vite.config.js:7-16`); production Nginx also proxies same-origin (`nginx.conf:7-18`). Existing browser calls are not denied by the added header. | No action for existing requests. New withdrawal client must send the required key. |
| Missing `Idempotency-Key` returns 400 `VAL-001` | **SAFE** for existing error parsing | `GlobalExceptionHandler.java:111-116`; the endpoint requires the header at `DoctorWithdrawalController.java:56-60`. `WalletPaymentSecurityTest.java:82-95` asserts 400, `VAL-001`, and array `fieldErrors`. | `apiClient.ts:152-159,212-234` handles 400, reads code/message/fieldErrors; `errorUtils.ts:49-66` converts field errors. | No shared handler change required. Withdrawal UI should show missing-key/client validation errors and avoid retry loops. |
| CSRF remains required on mutations even with Bearer authentication | **SAFE**; existing frontend matches it | `SecurityConfig.java:175-182` globally enables cookie CSRF except the exact JaaS POST; payment callback is GET and public at `:222-225`. | `apiClient.ts:28-107` bootstraps and sends CSRF for every non-safe method; `authHttpIntegration.test.ts:33-58,157-212` covers header propagation and 403 handling. Requests use credentials at `apiClient.ts:171-177`. | No change to the current client behavior. New finance mutations must use this client or equivalent CSRF handling. |
| Frontend uses cookie auth, not Bearer injection | **SAFE** against current cookie-capable backend; Swagger correctly documents both schemes | `OpenApiConfig.java:83-98`; `AuthCookieService.java:30-37,67-82`; `SecurityConfig.java:160-164`. | `apiClient.ts:162-177` sends credentials but does not add `Authorization`; `authService.ts:116-153` restores session through cookie. | Continue using cookies, or implement Bearer explicitly only if a future client requires it. Swagger advertising Bearer does not imply the current frontend uses it. |
| Missing refresh-cookie path rewrite in Vite development proxy | **POTENTIAL BREAKING CHANGE** for session restoration in Vite dev; not introduced by OpenAPI changes | `AuthCookieService.java:35-37` scopes refresh cookie to `/auth`. | `vite.config.js:10-15` strips `/api` but does not rewrite `Set-Cookie` path. Browser calls `/api/auth/refresh`, which does not path-match a cookie scoped to `/auth`. In contrast `nginx.conf:7-9,21-23` rewrites `/auth` to `/api/auth`. Access cookie uses `/` and CSRF cookie uses `/`, so this finding is specifically the refresh cookie. | Confirm/fix the dev proxy cookie-path behavior before relying on refresh after reload in the local Vite workflow. This is outside the Swagger implementation scope. |
| Appointment reschedule request field mismatch | **FRONTEND CHANGE REQUIRED** if helper is used | `RescheduleAppointmentRequest.java:7-16` requires `slotId`; optional enum field is `sessionType`. `AppointmentController.java:195-199` binds this DTO. | `appointmentService.ts:172-176` sends `{ newSlotId, reason? }`. Backend will not receive required `slotId`; `reason` is not the DTO field. The inspected page code did not establish a call site for this helper, so current user impact is unverified. | Align the helper payload to the backend DTO before using reschedule. This mismatch predates the OpenAPI documentation. |
| Pagination current-page field mismatch | **POTENTIAL BREAKING CHANGE** for UI code using the page index | `PageResponse.java:7-14` serializes `content`, `page`, `size`, `totalElements`, `totalPages`. | `appointmentService.ts:81-87` types `number` instead of `page`. Existing inspected screens mostly read `content`, so those paths are not shown to fail, but pagination controls based on `number` would see `undefined`. | Update the shared frontend type/usages when implementing pagination controls. The integration guide/OpenAPI correctly use `page`. |
| Frontend role union includes unsupported `ELDERLY` | **FRONTEND CHANGE REQUIRED** for role contract consistency; current financial-role UI impact is not present | `RoleName.java:6-10` contains only `PATIENT`, `DOCTOR`, `ADMIN`; financial endpoints enforce these roles in controller `@PreAuthorize` declarations. | `frontend/src/types/auth.ts:1,73-80` includes `ELDERLY` in `UserRole` and registration type. `authService.ts:431-454` forwards non-doctor role values in registration payload. | Remove/avoid `ELDERLY` from live role flows and model only supported roles. This is pre-existing and not caused by OpenAPI documentation. |
| New 405 instead of generic 500 for unsupported method | **POTENTIAL BREAKING CHANGE**, practically corrective | `GlobalExceptionHandler.java:153-170` explicitly maps to 405 + `VAL-001` + `Allow`; source comment states prior 500 behavior. | `apiClient.ts:152-159` has a 405 fallback and parses the standard envelope. No frontend code was found relying on 500 for method errors. | No change appears necessary; clients should treat 405 as a non-retryable method/contract error. |
| Error envelope now accurately documents non-null `fieldErrors` | **SAFE** | `ErrorResponse.java:10-29`; handlers construct empty `List.of()` for non-field failures (`GlobalExceptionHandler.java:43-46,97-116,208-212`); custom schema requires `fieldErrors` (`ApiErrorResponsesCustomizer.java:183-206`). | `ApiErrorResponse.fieldErrors` and `ApiError.fieldErrors` are optional, while parser accepts only arrays (`auth.ts:37-43`, `apiClient.ts:212-234`). Optional frontend typing is permissive and does not reject the always-present array. | No required change; frontend can strengthen the type if desired. |

## 5. Breaking and potentially breaking changes

### Changes introduced by the Swagger implementation

1. **Missing header status change:** a request missing `Idempotency-Key` now returns 400 with `VAL-001` rather than falling into an unexpected server error. This is the desired client contract and is compatible with `apiClient.ts` parsing. The controller test asserts this behavior (`WalletPaymentSecurityTest.java:82-95`).
2. **Unsupported method status change:** the exception handler now returns 405 instead of the prior generic 500, documented in its own comment (`GlobalExceptionHandler.java:153-158`). The shared frontend has a 405 fallback (`apiClient.ts:152-159`). This is a potential compatibility change only for clients that depended on the old incorrect status.
3. **CORS addition:** `Idempotency-Key` is newly allowed. No allowed origin is added by the change shown in `SecurityConfig.java:237-246`; tests assert configured loopback origins and reject an unrelated origin (`SecurityCorsTest.java:52-91`).
4. **No financial route or business behavior change identified:** OpenAPI annotations describe existing routes. Manual approval is documented as unavailable rather than made functional.

### Existing frontend/backend mismatches not caused by this change

- Reschedule body mismatch (`newSlotId`/`reason` versus `slotId`/`sessionType`).
- Page envelope property mismatch (`number` versus `page`).
- Frontend `ELDERLY` role value versus backend's three-role enum.
- Refresh cookie path incompatibility in the Vite proxy, unlike the Nginx deployment proxy.

No historical source snapshot was available during this no-Git audit. The above “new” classification uses current implementation source and explicit current source comments/tests; it is not a repository diff.

## 6. Required frontend modifications

### Required to implement the Wallet & Payment frontend

- Add typed services/models for wallet, payment initiation/status/history, refunds, doctor financial summary/ledger/withdrawals, and admin payment/policy APIs.
- For `POST /doctors/me/withdrawals`, send a unique doctor-scoped `Idempotency-Key` on every logical request and reuse it only when retrying the same payload. `apiRequest` accepts custom `headers` (`apiClient.ts:162-177`). Do not persist or log full card/IBAN values. Do not implement a real bank transfer.
- Use the existing shared request path or preserve its CSRF and `credentials: include` behavior for state-changing calls.
- Handle generic Mock Gateway callback acknowledgement as non-authoritative and refetch payment state; do not interpret `accepted` as success.
- Do not implement manual approve as a supported payment workflow; the backend always conflicts for the two supported purposes.
- For cancellation/refund, inspect appointment state, find payment via the payment API, then read patient-safe refund history. Cancellation response itself has no refund calculation.

### Required to make the existing generic API Explorer fully usable for this contract

- Render `in: header` OpenAPI parameters and forward them to `apiRequest`. At minimum this is necessary for `Idempotency-Key`; CSRF is already added by the shared client and should not be manually overridden with a stale value.

### Recommended contract reconciliation before adjacent work

- Fix the reschedule helper payload shape if the helper is used.
- Align `PageResponse<T>` with backend `page` (or explicitly map it) before implementing page controls.
- Remove unsupported `ELDERLY` from live role types/registration flows.
- Make the Vite dev refresh-cookie path line up with `/api/auth/refresh`, or otherwise proxy the refresh path consistently.

## 7. Backend/frontend contract discrepancies

| Contract item | Backend source of truth | Frontend source | Assessment |
|---|---|---|---|
| Reschedule request | `slotId` required; `sessionType` optional (`RescheduleAppointmentRequest.java:9-16`) | `newSlotId` and `reason?` (`appointmentService.ts:172-176`) | Confirmed shape mismatch; helper use not established in inspected UI. |
| Page response | `page` (`PageResponse.java:9-14`) | `number` (`appointmentService.ts:81-87`) | Confirmed type mismatch; content-only consumers remain compatible. |
| Supported roles | `PATIENT`, `DOCTOR`, `ADMIN` (`RoleName.java:6-10`) | Adds `ELDERLY` (`auth.ts:1`) | Confirmed mismatch. |
| Financial features | APIs exist in backend controllers | No dedicated finance services/pages found; API Explorer is generic | Financial frontend feature implementation remains outstanding. |
| Withdrawal custom header | Required by controller (`DoctorWithdrawalController.java:56-60`) | API Explorer does not render header parameters (`ApiExplorerPage.tsx:238-280`) | Confirmed execution limitation in existing explorer. |
| Error field details | `fieldErrors` always serialized as a list (`ErrorResponse.java:26-29`) | Frontend types allow omission, parser accepts array (`auth.ts:37-43`, `apiClient.ts:212-234`) | Compatible; frontend type is looser, not contradictory at runtime. |

## 8. Security, authentication, CSRF, and CORS findings

- `SecurityConfig.java:175-182` enables CSRF globally and excludes only the exact JaaS webhook matcher. The Mock Gateway callback is a public `GET` at `SecurityConfig.java:222-225`, so it is safe from CSRF by method and needs no JWT.
- Financial controllers declare Bearer and cookie schemes; endpoint role rules remain method security. Examples: Wallet `WalletController.java:32-40`, payment `PaymentController.java:61-67`, withdrawal `DoctorWithdrawalController.java:30-38`, financial routes `FinancialController.java:30-37`.
- `OpenApiConfig.java:83-98` declares `bearerAuth` and `cookieAuth`; `:43-54` explains that the browser must still use CSRF for state changes.
- The frontend uses cookie credentials and CSRF, not a Bearer header, through `apiClient.ts:97-107,162-177`. It reads the XSRF cookie at send time and fetches `GET /auth/csrf` when absent (`:41-89`).
- `ApiErrorResponsesCustomizer.java:82-98` adds `X-XSRF-TOKEN` to state-changing operation docs except exact `POST /webhooks/jaas`; the callback GET is not a state-changing operation. It documents CSRF as required even when operation security is represented by Bearer.
- CORS allowed origins remain configured by explicit values (`SecurityConfig.java:99-127,237-245`); allowed request headers include `Authorization`, `Content-Type`, `X-XSRF-TOKEN`, and `Idempotency-Key` (`:241`). Existing tests assert localhost and 127.0.0.1 acceptance and foreign-origin rejection (`SecurityCorsTest.java:52-91`).
- The in-app API Explorer is same-origin through `/api` in dev and deployment. Its request helper automatically supplies CSRF but not arbitrary required headers, so it cannot issue the required withdrawal request until header controls are added.
- **Development refresh-cookie risk:** backend refresh cookie path is `/auth` (`AuthCookieService.java:35-37`). Nginx rewrites that path (`frontend/nginx.conf:7-9,21-23`); Vite only rewrites the URL prefix and has no cookie path rewrite (`frontend/vite.config.js:10-15`). This may break cookie refresh on `/api/auth/refresh` in the local Vite proxy setup. This is existing integration/configuration behavior and requires a browser/runtime check to confirm for the exact local setup.

## 9. Financial workflow compatibility findings

No typed frontend endpoint sequence currently exists for the following workflows; these are implementation requirements, not compatibility claims:

- Patient balance/history/top-up: `GET /wallet`, `GET /wallet/transactions`, then `POST /wallet/topup` or `/payments/initiate`; use callback and payment read APIs to confirm capture.
- Appointment payment: book/identify an appointment, then `POST /payments/appointments/{appointmentId}/wallet` or `/initiate`; the client does not set amount/commission.
- Callback: public `GET /payments/callback` responds with `PaymentCallbackResponse(accepted, message)` only; refetch `GET /payments/{id}` or `GET /payments` to determine state.
- Refund: cancel through the applicable appointment route; then locate the payment and call `GET /payments/{id}/refunds`. Public refund fields/statuses are defined by `PatientRefundResponse.java:9-21`; no retry timing/claim details should be used in UI logic.
- Doctor finances: `GET /financial/doctor/me/summary`, `GET /financial/doctor/me/ledger`; withdrawal is `POST /doctors/me/withdrawals` with idempotency header, followed by history/detail routes.
- Admin: `GET /admin/payments`, logs and reject routes; platform summary/ledger and the policy GET/POST routes. Approval is not usable and always returns `409 BIZ-004` as described by `PaymentController.java:143-158`.

Existing cancellation UI calls `PATCH /appointments/{id}/cancel` through `appointmentService.cancelAppointment` (`appointmentService.ts:137-141`). That sends an optional `{reason}` object or `{}`; this matches the backend optional body and `CancelAppointmentRequest.reason` (`AppointmentController.java:223-228`; DTO `CancelAppointmentRequest.java:6-14`). It does not yet follow up with financial refund lookup in the inspected page code.

## 10. OpenAPI completeness findings

- OpenAPI configuration identifies the Swagger UI and JSON/YAML paths and the two authentication schemes: `OpenApiConfig.java:16-22,83-101`.
- Existing `WalletPaymentOpenApiTest.java:67-137` builds `/v3/api-docs` in a Spring MVC test context and checks the presence of the requested path set, withdrawal tags/description/security/headers/error schema, callback's lack of operation security, wallet/refund tags, and unsupported approval description. Lines 139-155 check path-aware CSRF documentation for an ordinary POST versus exact JaaS webhook.
- That test checks every expected path but does not enumerate every HTTP verb for every path, compare every DTO field against frontend types, or prove all possible runtime error statuses. Controller mappings and annotations supply those static definitions.
- `ApiErrorResponsesCustomizer.java:100-145` supplies shared error statuses/schema and preserves explicitly declared operation responses. It does not automatically add a shared 503 response; payment operations that can report simulated-gateway unavailability declare 503 on their controllers, e.g. `WalletController.java:70-76` and `PaymentController.java:54-60,73-82,118-123`.
- The shared error schema requires `timestamp`, `status`, `code`, `message`, and `fieldErrors` (`ApiErrorResponsesCustomizer.java:183-206`). Error construction uses empty lists for non-field errors (`GlobalExceptionHandler.java:43-46,97-116,208-212`).
- The customizer's generic 422 text says field failures are listed in `fieldErrors` (`ApiErrorResponsesCustomizer.java:102-105`), while service-level business-rule exceptions can return 422 with an empty array (`GlobalExceptionHandler.java:43-46`). Operation-specific 422 descriptions should be read as business outcomes where explicitly declared; the generic shared wording is potentially over-specific for service-level 422s.
- No generated OpenAPI JSON/YAML file was present in the inspected isolated `backend/wallet-payment-openapi-validation/target` (it was empty). This audit did not start the application or execute the OpenAPI test. The existing test source provides static test coverage; runtime output was not independently regenerated during this audit.

## 11. Manual verification checklist

Before declaring the frontend integration ready in a running environment:

1. Open `/v3/api-docs` and `/swagger-ui/index.html`; verify the browser can reach them through the chosen frontend/backend topology.
2. With Vite dev proxy, sign in, reload, and confirm `POST /api/auth/refresh` receives the refresh cookie; compare with the Nginx deployment proxy behavior.
3. Verify a state-changing request without CSRF receives `403 AUTH-011`; verify the shared client bootstraps and sends both the cookie and header.
4. From an allowed browser origin, send withdrawal preflight requesting `Idempotency-Key`; confirm it is allowed. Confirm a foreign origin remains rejected.
5. In the API Explorer, verify the withdrawal operation currently fails without the required header; after frontend header support is added, verify a unique key is transmitted.
6. Verify same-key/same-payload withdrawal retries do not create another debit and changed payload conflicts; do not test by sending real bank details to production.
7. Validate page controls against `page`, not `number`, and verify reschedule sends `slotId` and optional `sessionType`.
8. Validate role-specific menus against only `PATIENT`, `DOCTOR`, and `ADMIN`.
9. Confirm gateway callback acknowledgement is followed by a payment status fetch.
10. Verify cancellation/refund UI treats cancellation response as appointment state only and queries patient-safe refund history separately.

## 12. Final readiness assessment

### Outcome: **READY WITH FRONTEND CHANGES**

The reviewed Swagger additions do not reveal a breaking change to existing financial UI integrations because no dedicated financial UI/client exists in the inspected frontend. The additive CORS change and the new missing-header client error are compatible with the existing shared error and cookie/CSRF client. The backend contract is sufficient to begin independent financial frontend implementation.

Required before the relevant frontend paths are considered complete:

- Implement the Wallet & Payment workflows from the generated contract.
- Add header-parameter support to the generic API Explorer if it is expected to execute doctor withdrawals.
- Reconcile the existing reschedule and pagination type mismatches before relying on those parts of the appointment client.
- Reconcile unsupported `ELDERLY` role typing and verify the Vite refresh-cookie path behavior.

**Evidence limits:** no Git/history comparison was performed or permitted; no full browser/runtime or backend execution was performed in this audit; the API Explorer's header limitation and route/type discrepancies are established from static source. The Vite refresh-cookie issue is a path-based inference that requires browser verification. No claims are made that frontend financial workflows currently exist or have been tested.
