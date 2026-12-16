# Wallet & Payment Frontend Integration

This guide describes the existing Hamyar API contract. The generated OpenAPI document is the source for exact schemas and deployed host details.

## Base URL and API documentation

Configure the backend base URL per environment; do not hard-code a development host in the frontend. API paths are relative to that base URL.

- Swagger UI: `/swagger-ui/index.html`
- OpenAPI JSON: `/v3/api-docs`
- OpenAPI YAML: `/v3/api-docs.yaml`

All financial amounts are decimal Toman values (currency code `IRT`) unless a field is explicitly a percentage. For example, `50000.00` means 50,000 Toman. Appointment commission and cancellation policy rates are percentages, not currency amounts.

## Authentication and CSRF

Protected endpoints accept either:

- `Authorization: Bearer <access_token>`, or
- the `hamyar_access_token` HttpOnly cookie.

The access token is not returned in a JSON body. Browser clients using the cookie should send credentialed requests to the configured backend origin.

All state-changing requests require CSRF protection, including requests authenticated with Bearer tokens:

1. Call `GET /auth/csrf`.
2. Preserve the response `XSRF-TOKEN` cookie.
3. Send the response body's `token` value in `X-XSRF-TOKEN` for each state-changing request.

The public Mock Gateway callback is `GET /payments/callback`; it does not require JWT or CSRF. `POST /webhooks/jaas` is an unrelated signed webhook and is the only POST CSRF exemption.

Roles are `PATIENT`, `DOCTOR`, and `ADMIN`. Patient wallet endpoints are PATIENT-only; withdrawals and doctor financial endpoints are DOCTOR-only; platform and policy endpoints are ADMIN-only. Payment reads enforce ownership, with the documented ADMIN exceptions.

## Patient wallet and top-up

1. `GET /wallet` returns the authenticated patient's wallet and creates a zero-balance wallet on first access.
2. `GET /wallet/transactions?page=0&size=20&sort=createdAt,desc` returns wallet history in the shared page envelope.
3. Start a top-up with either `POST /wallet/topup` or `POST /payments/initiate`, sending `PaymentInitiateRequest`:

   ```json
   { "amount": 50000.00, "description": "Wallet top-up" }
   ```

   The response is `201` and contains `paymentId`, `status`, `amount`, `currency`, and `gatewayUrl`. The initial status is `PENDING`. Follow the returned Mock Gateway URL. Hamyar does not request card number, CVV, OTP, or banking credentials for a patient top-up.

4. The Mock Gateway is a simulation with no external network call. Its callback URL is `GET /payments/callback`. Callback parameters include `paymentId`, `success`, and `authority`; only the stored unpredictable authority is verified. The callback's generic `accepted` acknowledgement is not proof that payment succeeded.
5. Fetch `GET /payments/{id}` or refresh `GET /payments` to read persisted payment state. Wallet credit is applied only after verified successful capture.

`PaymentStatus` values are `PENDING`, `APPROVED`, `REJECTED`, `CANCELED`, `EXPIRED`, `PARTIALLY_REFUNDED`, and `REFUNDED`. A payment purpose is `WALLET_TOP_UP` or `APPOINTMENT`; funding source, when present, is `GATEWAY` or `WALLET`.

## Appointment payment

The complete booking flow is:

`POST /appointments` (201, `status=PENDING_PAYMENT`, `paymentExpiresAt`, `priceAmount`) ->
pay from wallet or Mock Gateway before `paymentExpiresAt` -> appointment becomes `CONFIRMED`
-> `GET /appointments/{id}` returns `CONFIRMED`, `reminderIds` and `paymentExpiresAt = null`;
for a virtual visit the session row is opened and `GET /appointments/{id}/session` returns its
attendance details inside the join window.

The appointment payment amount and commission are determined by the immutable price captured
when the appointment was booked and the active commission policy. The client must not send an
amount or commission.

- Patient wallet: `POST /payments/appointments/{appointmentId}/wallet` has no request body and
  returns `200` with `PaymentResponse`. The patient must own the appointment and have sufficient
  wallet balance. In one transaction the appointment row is locked, the wallet is debited with an
  idempotent `APPOINTMENT_PAYMENT` reference, the payment is approved, allocations and doctor /
  platform ledgers are posted, and for a `PENDING_PAYMENT` appointment the status becomes
  `CONFIRMED` followed by finalization (virtual session, appointment reminder and
  `APPOINTMENT_BOOKED` notifications for both patient and doctor). `PaymentResponse` carries
  `appointmentId` and `appointmentStatus` (`CONFIRMED` after this flow).
- Mock Gateway: `POST /payments/appointments/{appointmentId}/initiate` returns `201` and a
  simulated `gatewayUrl`; then follow the URL and read the resulting state from the payment API.
  `GET /payments/callback` verifies the stored authority. A verified callback for a
  `PENDING_PAYMENT` appointment with an open window approves the payment, posts allocations and
  confirms and finalizes the appointment in the same transaction.
- A `PENDING_PAYMENT` appointment whose deadline has passed is first moved to `EXPIRED` and then
  rejected with `409 BIZ-004` and the message `مهلت پرداخت این نوبت تمام شده است`; no money is
  debited. `EXPIRED` returns the same error; `CANCELLED` and `COMPLETED` return their own
  `409 BIZ-004` messages. A legacy `CONFIRMED` appointment without payment history is still
  payable without changing status or re-running finalization.
- A duplicate payment attempt (double click or retry after success) returns `409 BIZ-004`
  (`برای این نوبت قبلاً تلاش پرداخت ثبت شده است`) and never debits the wallet twice.
- Insufficient wallet balance returns the existing `422 BIZ-010` error
  (`موجودی کیف پول برای این برداشت کافی نیست`); the transaction rolls back and the appointment
  stays `PENDING_PAYMENT` with its original deadline, so the patient can top up and retry.
- Late gateway callback: if the appointment is already `EXPIRED` or `CANCELLED` (or its deadline
  passes before the callback is processed), the capture is approved and the full amount is
  queued as a simulated refund through `refundLateCollection`; no allocation, confirmation,
  reminder, session or `APPOINTMENT_BOOKED` notification is created. Repeated callbacks are
  idempotent. An admin `POST /payments/{id}/approve` still answers `409 BIZ-004`.

A verified gateway capture or wallet-funded appointment payment records internal payment
allocation, doctor earnings/debt recovery, and the platform share according to the stored policy
snapshot. Patient wallet, doctor financial account, and platform financial account remain
distinct. No real transfer or settlement occurs.

Answering `GET /payments/{id}` after a wallet appointment payment contains `appointmentId` and
`appointmentStatus`; the same fields exist on `GET /payments` rows. Cancellation of a paid
`CONFIRMED` appointment keeps using `CancellationFinancialService` and the active cancellation
policy. Rescheduling a collected appointment is still rejected (`409 BIZ-004`); the supported
change path is cancel and book again.

## Payment history and administration

- `GET /payments` lists only the authenticated user's payment records.
- `GET /payments/{id}` is visible to the payment owner or ADMIN.
- `GET /admin/payments?status=PENDING` lists payments for ADMIN; the optional status is one `PaymentStatus` value.
- `GET /admin/payments/{id}/logs` returns the ADMIN payment event log. Treat log metadata as administrative data, not a patient-facing contract.
- `POST /payments/{id}/reject` is ADMIN-only for a pending payment and requires `PaymentRejectRequest.reason` (non-blank, up to 500 characters).
- `POST /payments/{id}/approve` remains present for compatibility but currently returns `409 BIZ-004` for both supported purposes (`WALLET_TOP_UP` and `APPOINTMENT`). Do not use it as a frontend workflow; both require gateway verification.

## Cancellation and refund lookup

Cancellation responses contain the appointment projection only; they do not contain the financial refund calculation.

- Patient or doctor party: `PATCH /appointments/{id}/cancel` with an optional body such as `{ "reason": "..." }`.
- Administrator: `PATCH /appointments/admin/{id}/cancel`, also with an optional reason body.
- Administrator emergency exemption: `PATCH /appointments/admin/{id}/emergency-exemption` with required non-blank `reason` (maximum 255 characters).
- Patient or doctor party reschedule: `PATCH /appointments/{id}/reschedule` with the new `slotId` and optional `sessionType`. A collected (`APPROVED`/refunded) appointment cannot be rescheduled (`409 BIZ-004`); cancel it and book again.

After cancellation, inspect the returned appointment state. The patient who owns the payment can locate it through `GET /payments` and match `appointmentId`; ADMIN can locate it through `GET /admin/payments`. Then a PATIENT who owns the payment or an ADMIN can request `GET /payments/{paymentId}/refunds?page=0&size=20&sort=createdAt,desc`. DOCTOR callers cannot read patient refund history.

The patient-safe refund response exposes `id`, `paymentId`, `amount`, `currency`, public `status`, `publicFailureCode`, `statusMessage`, and timestamps. Public states are `PENDING`, `PROCESSING`, `SUCCEEDED`, `FAILED`, and `EXHAUSTED`. Retry timing, internal attempts, provider references, claim tokens, and internal failure details are not part of the API contract. `SUCCEEDED` describes simulated processing, not a bank settlement. Wallet-funded refunds are synchronous; gateway refund retries are internal.

## Doctor financial summary, ledger, and withdrawal

- `GET /financial/doctor/me/summary` returns the authenticated doctor's internal `availableBalance`, `outstandingDebt`, `currency`, and `executionMode`.
- `GET /financial/doctor/me/ledger?page=0&size=20&sort=createdAt,desc` returns the doctor's simulated ledger.
- `POST /doctors/me/withdrawals` synchronously completes a simulated withdrawal. Send the required `Idempotency-Key` header (1–80 characters after trimming) and a `DoctorWithdrawalRequest` body with positive `amount` (up to two decimal places), `cardNumber`, and Iranian `iban`.

The amount must be no greater than `max(availableBalance - outstandingDebt, 0)`. Card numbers are structurally/checksum validated (16 digits beginning with 6 after accepted separators are removed; request field length is at most 32 characters); Iranian IBANs are checked for `IR` plus 24 digits and the MOD-97 checksum (request field length is at most 40 characters). This does not verify bank-account ownership. Submit details for that request only: full values are not included in responses and only masked values are stored. No reusable payout profile, bank transfer, or settlement is provided.

A successful request returns `201` with status `COMPLETED`, execution mode `SIMULATED`, masked card/IBAN, and post-withdrawal balance/debt snapshots. Retry with the same doctor's key and same request values to receive the original withdrawal without another debit (the amount is normalized to two decimals, while the submitted card/IBAN strings are included in the request fingerprint). A different valid amount or bank-detail payload with that key returns `409`; malformed changed values can fail validation with `422` before idempotency comparison. Key uniqueness is doctor-scoped. A missing key returns `400 VAL-001`; invalid values or insufficient withdrawable balance return `422`.

- `GET /doctors/me/withdrawals?page=0&size=20&sort=createdAt,desc` lists only the authenticated doctor's withdrawals.
- `GET /doctors/me/withdrawals/{withdrawalId}` returns only an owned withdrawal; another doctor's id is reported as not found.

## Platform financials and policy administration

ADMIN-only platform endpoints:

- `GET /financial/admin/platform/summary`
- `GET /financial/admin/platform/ledger?page=0&size=20&sort=createdAt,desc`

The platform account is separate from Patient Wallet and Doctor Financial Account and is an internal simulated ledger, not a bank balance.

ADMIN-only policy endpoints:

- `GET` / `POST /financial/admin/commission-policy`
- `GET` / `POST /financial/admin/cancellation-policy`

Commission rate is a percentage from 0.00 inclusive to less than 100.00. Cancellation rules are actor-specific, require non-empty lists with unique minute thresholds and a zero-minute fallback, and use percentages. Hamyar and doctor penalty share rates must total 100.00; if both are omitted, the configured default pair is 30.00/70.00. New policies create immutable versions; existing financial decisions retain their policy snapshots.

## Pagination and errors

Page requests use zero-based `page`, `size`, and `sort=field,direction`; the default size is generally 20, with the payment-log endpoint defaulting to 50. Responses use:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

Failures use the common envelope:

```json
{
  "timestamp": "2026-12-15T10:00:00Z",
  "status": 422,
  "code": "VAL-010",
  "message": "...",
  "fieldErrors": []
}
```

`fieldErrors` is always an array (empty when no field-specific details apply). Common statuses include `400` malformed/missing required request data, `401` unauthenticated, `403` wrong role/ownership or CSRF rejection, `404` unavailable resource, `409` domain conflict/idempotency conflict, `422` validation/business rule failure, and `503` simulated integration unavailable where documented. Use the stable `code` for client behavior; display the localized `message` as appropriate.

## Frontend integration notes and Mock Gateway limitations

- The patient wallet page starts top-up with `POST /wallet/topup`, follows the returned `gatewayUrl` only after validating that it is an HTTP(S) URL without credentials on the current host or configured API origin, and then reads `GET /payments/{paymentId}`. It shows success only when the persisted payment is `APPROVED` with purpose `WALLET_TOP_UP`, and then reloads `GET /wallet` and `GET /wallet/transactions`. A callback acknowledgement alone is never treated as success.
- A wallet top-up only credits the wallet after verified capture. It does not confirm an appointment; appointment confirmation still requires `POST /payments/appointments/{appointmentId}/wallet` (or the backend gateway callback flow, which is not exposed in the patient UI).
- The current Mock Gateway is a development/test simulation with no external network call and no real money movement. It is not production-ready. A real provider requires a server-side adapter for initiate/verify/refund, signed callback/webhook verification, idempotency and retry handling, late-refund handling, PCI/compliance controls, and a defined redirect/return and CORS contract. Do not collect card, CVV, OTP, or banking credentials in Hamyar.
- The Mock Gateway simulates outcomes; it is not a real payment provider.
- A successful callback acknowledgement is not a payment-state result. Re-read the payment.
- Never ask a patient for card details, CVV, OTP, or banking credentials for wallet top-up.
- Do not combine Patient Wallet, Doctor Financial Account, and Platform Financial Account balances.
- Available doctor balance is not itself withdrawable balance; outstanding debt constrains withdrawal.
- A withdrawal is synchronous and simulated, not an external bank transfer. Never retain full withdrawal bank details in the frontend beyond the request lifecycle.
- Do not expose admin payment logs or policy screens to patient/doctor roles.
- Do not rely on manual payment approval or any client-controlled refund retry operation; no such supported frontend workflow exists.
