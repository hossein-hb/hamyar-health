package ir.ArkByte.hamyar.appointment.api;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.EmergencyExemptionRequest;
import ir.ArkByte.hamyar.appointment.api.dto.RescheduleAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ShareSummaryRequest;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Appointment lifecycle (Sprint 3: 3.5.1-3.5.8, 3.5.11). */
@Tag(name = "Appointments", description = "Appointment lifecycle operations. Financial cancellation and rescheduling operations are grouped under Refunds & Cancellations.")
@io.swagger.v3.oas.annotations.security.SecurityRequirements({
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "cookieAuth")
})
@RestController
@RequestMapping("/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;

    public AppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    /** 3.5.1 (S3) - side-effect-free booking summary. */
    @Operation(operationId = "previewAppointment", summary = "Preview a booking",
            description = """
                    Validates the slot and the delivery mode without writing anything and returns
                    what the confirmation screen shows: doctor, time, session type, how the patient
                    attends (`VIDEO` with the instant the join link becomes available, or
                    `IN_PERSON` with the clinic address), whether an assessment summary is shared,
                    the reminder lead time that will be used and `paymentTimeoutMinutes`, the
                    number of minutes the patient has to pay after booking.

                    Any authenticated role. Booking rules are those of `POST /appointments`.
                    A due `PENDING_PAYMENT` hold does not count as occupying the slot.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The booking summary."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the slot does not exist."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the slot belongs to another "
                    + "doctor, is closed or past, or the session type does not fit the slot.")
    })
    @PostMapping("/preview")
    public AppointmentPreviewResponse preview(@AuthenticationPrincipal HamyarPrincipal principal,
                                              @Valid @RequestBody AppointmentPreviewRequest request) {
        return appointmentService.preview(principal.id(), request);
    }

    /** 3.5.2 (S3) - final booking; 201 with a Location header. */
    @Operation(operationId = "bookAppointment", summary = "Book an appointment",
            description = """
                    Books the slot in one transaction as `PENDING_PAYMENT`: the slot must be open,
                    belong to the given doctor, start in the future and hold no active
                    appointment; `sessionType` is required on a `BOTH` slot and must match a typed
                    slot. The appointment stores a price snapshot and `paymentExpiresAt` = now +
                    `hamyar.appointment.payment-timeout-minutes` (15 minutes by default).
                    `reminderIds` is empty; the virtual session, appointment reminders and
                    `APPOINTMENT_BOOKED` notifications are deferred until payment confirmation,
                    whose payment flow is still being implemented. The slot is held while the
                    appointment is `PENDING_PAYMENT`. A due `PENDING_PAYMENT` hold on the slot or
                    the patient is expired lazily to `EXPIRED` before the checks, releasing its
                    slot even without a scheduler; an open hold still answers `409 BIZ-002`.

                    Any authenticated role. `assessmentId` must be the caller's own; sharing a
                    summary without an assessment is rejected. An optional `reason` up to 500
                    characters is trimmed, stored as null when blank, and preserved on reschedule.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The slot was booked as "
                    + "`PENDING_PAYMENT`; its URL is returned in the `Location` header.",
                    headers = @Header(name = "Location",
                            description = "URL of the new appointment, `/appointments/{id}`.")),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the doctor is not VERIFIED "
                    + "or the caller is not allowed to book."),
            @ApiResponse(responseCode = "409", description = "`BIZ-002` the slot is already booked, "
                    + "or `BIZ-003` the caller already holds an active appointment in that window."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the slot is closed, past, "
                    + "belongs to another doctor, or the session type does not fit; also used for a "
                    + "foreign `assessmentId`.")
    })
    @PostMapping
    public ResponseEntity<BookAppointmentResponse> book(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @RequestBody BookAppointmentRequest request) {
        BookAppointmentResponse booked = appointmentService.book(principal.id(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(booked.id()).toUri();
        return ResponseEntity.created(location).body(booked);
    }

    /** 3.5.3 (S3) - own appointments with the documented filter recipes. */
    @Operation(operationId = "listOwnAppointments", summary = "List the own appointments",
            description = """
                    The caller's appointments, newest reservation first by default
                    (`createdAt` descending, then `id` descending). `status` may be
                    repeated to filter on several states at once. Due `PENDING_PAYMENT` holds of
                    the caller are lazily expired to `EXPIRED` before the page is read. The
                    documented recipes are `?status=CONFIRMED&from=<now>` for upcoming visits
                    and `?status=COMPLETED&status=CANCELLED&to=<now>` for the history.

                    Any authenticated role; a doctor sees the appointments they hold.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "One page of the matching appointments."))
    @GetMapping
    public PageResponse<AppointmentSummaryResponse> listOwn(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Repeatable lifecycle filter.", example = "CONFIRMED")
            @RequestParam(required = false) List<AppointmentStatus> status,
            @Parameter(description = "Only appointments starting at or after this instant "
                    + "(ISO-8601).", example = "2026-11-09T00:00:00Z")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(description = "Only appointments starting before this instant (ISO-8601).",
                    example = "2026-12-09T00:00:00Z")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = {"createdAt", "id"},
                    direction = Sort.Direction.DESC) Pageable pageable) {
        return appointmentService.listOwn(principal.id(), status, from, to, pageable);
    }

    /** 3.5.4 (S3) - details for one of the two parties. */
    @Operation(operationId = "getAppointment", summary = "Read one appointment",
            description = """
                    The details of one appointment for its patient or its doctor. The clinic
                    address and the join URL are deliberately absent here: they come only from
                    `GET /appointments/{id}/session`, inside the availability window. A due
                    `PENDING_PAYMENT` hold is lazily expired to `EXPIRED` before the response.
                    The response includes `updatedAt` and a nullable privacy-safe `payment`
                    summary; no gateway, funding, commission or moderation fields are exposed.

                    A patient or doctor who is not part of the appointment receives `404 RES-001`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The appointment."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or the caller is not one of its parties.")
    })
    @GetMapping("/{id}")
    public AppointmentResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @Parameter(description = "Appointment id.", example = "501")
                                   @PathVariable Long id) {
        return appointmentService.get(principal.id(), id);
    }

    /** 3.5.5 (S3) - reschedule to a new slot. */
    @Operation(operationId = "rescheduleAppointment", tags = {"Refunds & Cancellations"}, summary = "Move an appointment",
            description = """
                    Moves the appointment to another slot: the old row becomes `CANCELLED` with the
                    reason `RESCHEDULED` and a new appointment is created with `rescheduledFromId`
                    pointing at it, the assessment link and flags inherited, and appointment
                    reminders re-created for the new time. A `PENDING_PAYMENT` appointment cannot be
                    rescheduled: cancel it and book again. A due `PENDING_PAYMENT` hold is first
                    moved to `EXPIRED` and then rejected with `409 BIZ-004` and the message
                    `مهلت پرداخت این نوبت تمام شده است`; an `EXPIRED` appointment is rejected
                    with `409 BIZ-004` too. The replacement appointment is created
                    `CONFIRMED` and keeps the existing reschedule session/reminder behavior. The
                    response is the new appointment and does not contain a financial refund
                    calculation. If financial history is needed, inspect the related payment with
                    the existing payment APIs and its refunds at `GET /payments/{paymentId}/refunds`.

                    Patient or doctor of the appointment; the same slot rules as booking apply.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The new appointment."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment or the new "
                    + "slot does not exist."),
            @ApiResponse(responseCode = "409", description = "`BIZ-002` the new slot is taken, "
                    + "`BIZ-003` an overlapping appointment exists, or `BIZ-004` the appointment is "
                    + "`PENDING_PAYMENT`, cancelled or already started."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the slot is closed, past or "
                    + "of an incompatible session type.")
    })
    @PatchMapping("/{id}/reschedule")
    public AppointmentResponse reschedule(@AuthenticationPrincipal HamyarPrincipal principal,
                                          @PathVariable Long id,
                                          @Valid @RequestBody RescheduleAppointmentRequest request) {
        return appointmentService.reschedule(principal.id(), id, request);
    }

    /** 3.5.6 (S3) - cancel while active and before the start. */
    @Operation(operationId = "cancelAppointment", tags = {"Refunds & Cancellations"}, summary = "Cancel an appointment",
            description = """
                    Cancels an appointment that is still `PENDING`, `CONFIRMED` or
                    `PENDING_PAYMENT` and starts in the future: it records `cancelledAt`, the
                    canceller and the optional reason. Cancelling an unpaid `PENDING_PAYMENT`
                    hold is free of any penalty and creates no cancellation, refund or ledger
                    record, sends no `APPOINTMENT_CANCELLED` notification and releases its slot.
                    If its payment deadline passed, the hold is first moved to `EXPIRED` and the
                    call fails with `409 BIZ-004` and the message
                    `مهلت پرداخت این نوبت تمام شده است`. For other cancellable states it cancels
                    the appointment's reminders and its virtual session and notifies both
                    parties. The body is optional. The response contains appointment state only; it
                    does not include a financial refund calculation. After cancellation, read the
                    appointment state, locate its payment through the existing payment API (for
                    example `GET /payments` and the `appointmentId` field), then fetch patient-safe
                    refund history using `GET /payments/{paymentId}/refunds`.

                    Patient or doctor of the appointment.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The cancelled appointment."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or the caller is not a party."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the appointment is not in "
                    + "a cancellable state.")
    })
    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR')")
    public AppointmentResponse cancel(@AuthenticationPrincipal HamyarPrincipal principal,
                                      @PathVariable Long id,
                                      @Valid @RequestBody(required = false) CancelAppointmentRequest request) {
        return appointmentService.cancel(principal.id(), id, request);
    }

    @Operation(operationId = "adminApproveEmergencyCancellationExemption", tags = {"Refunds & Cancellations"},
            summary = "Approve an emergency doctor cancellation exemption",
            description = "ADMIN only. The doctor is derived from the appointment; the approval waives only the doctor cancellation penalty and is recorded with the administrator, reason, and timestamp. Returns appointment state only, not a financial calculation. Any patient refund remains independent; inspect the related payment and its refund history through the existing payment APIs.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated appointment state."),
            @ApiResponse(responseCode = "404", description = "Appointment does not exist."),
            @ApiResponse(responseCode = "409", description = "Appointment is not eligible for an emergency exemption."),
            @ApiResponse(responseCode = "422", description = "Reason is blank or exceeds 255 characters.")
    })
    @PatchMapping("/admin/{id}/emergency-exemption")
    @PreAuthorize("hasRole('ADMIN')")
    public AppointmentResponse emergencyExemption(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody EmergencyExemptionRequest request) {
        return appointmentService.cancelWithEmergencyExemption(principal.id(), id, request.reason());
    }

    @Operation(operationId = "adminCancelAppointment", tags = {"Refunds & Cancellations"}, summary = "Cancel an appointment as Hamyar",
            description = "ADMIN only. Records a platform cancellation with no patient or doctor penalty; any collected appointment payment is queued for a full simulated refund. The response contains appointment state only, not the refund calculation. Inspect the related payment using the existing payment API, then retrieve patient-safe refund status with `GET /payments/{paymentId}/refunds`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The cancelled appointment."),
            @ApiResponse(responseCode = "403", description = "ADMIN role required."),
            @ApiResponse(responseCode = "409", description = "The appointment is not cancellable.")
    })
    @PatchMapping("/admin/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public AppointmentResponse cancelByAdmin(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @PathVariable Long id,
                                             @Valid @RequestBody(required = false)
                                             CancelAppointmentRequest request) {
        return appointmentService.cancelByAdmin(principal.id(), id,
                request == null ? null : request.reason());
    }

    /** 3.5.7 (S3) - the doctor marks the visit completed. */
    @Operation(operationId = "completeAppointment", summary = "Mark a visit as completed",
            description = """
                    The doctor ends the visit: only a `CONFIRMED` appointment can be completed, only
                    once it has started, and a virtual session is ended with it. Both parties are
                    notified.

                    Requires `ROLE_DOCTOR` and ownership of the appointment.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The completed appointment."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or does not belong to this doctor."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the appointment is not "
                    + "`CONFIRMED`."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the visit has not started "
                    + "yet.")
    })
    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasRole('DOCTOR')")
    public AppointmentResponse complete(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @PathVariable Long id) {
        return appointmentService.complete(principal.id(), id);
    }

    /** 3.5.8 (S3) - patient-side assessment sharing. */
    @Operation(operationId = "shareAssessmentSummary", summary = "Share or withdraw an assessment summary",
            description = """
                    Lets the patient of the appointment decide whether the doctor may read one of
                    their assessments: `shareSummaryWithDoctor = true` with an `assessmentId` links
                    it, `false` (or a `null` id) clears the link. The doctor reads the summary
                    through `GET /doctors/me/appointments/{id}/patient-summary`.

                    Requires `ROLE_PATIENT` and ownership of the appointment. The assessment must
                    belong to the caller.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The appointment with the new sharing "
                    + "state."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment or the "
                    + "assessment does not exist."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` sharing was requested "
                    + "without an assessment or with an assessment of another user.")
    })
    @PutMapping("/{id}/share-summary")
    @PreAuthorize("hasRole('PATIENT')")
    public AppointmentResponse shareSummary(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @PathVariable Long id,
                                            @Valid @RequestBody ShareSummaryRequest request) {
        return appointmentService.shareSummary(principal.id(), id, request);
    }
}
