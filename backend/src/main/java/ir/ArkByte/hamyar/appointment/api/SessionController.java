package ir.ArkByte.hamyar.appointment.api;

import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.appointment.api.dto.AttendanceReportResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest;
import ir.ArkByte.hamyar.appointment.service.AttendanceReportService;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/** Attendance details and the video link (Sprint 3: 3.5.9-3.5.10; NFR-04). */
@Tag(name = "Appointment Sessions", description = "How a booked visit is attended: the clinic "
        + "address or the video link, released only to the two parties inside the time window.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/appointments")
public class SessionController {

    private final SessionService sessionService;
    private final AttendanceReportService attendanceReportService;

    public SessionController(SessionService sessionService,
                             AttendanceReportService attendanceReportService) {
        this.sessionService = sessionService;
        this.attendanceReportService = attendanceReportService;
    }

    /** 3.5.9 (S3) - the join link only inside the window, to the two parties. */
    @Operation(operationId = "getSessionInfo", summary = "Read the attendance details",
            description = """
                    The only endpoint that releases the meeting data of a visit, and only to the
                    patient and the doctor of that appointment:

                    * `IN_PERSON` - `sessionType`, `locationAddress`, `startAt`, `endAt`, `status`;
                    * `VIRTUAL` - the same plus `joinUrl` when JaaS is enabled, which is `null`
                    outside the window or when JaaS is disabled.

                    The window opens 15 minutes before `startAt` and closes at `endAt`; asking
                    earlier or later answers `403 AUTH-012` with the moment the link becomes
                    available. The first read inside the window marks the virtual session
                    `IN_PROGRESS`, whether JaaS is enabled or disabled.

                    For a `VIRTUAL` visit when JaaS is enabled the response also carries
                    `meeting`: the host, the App ID, the `room`, one short-lived signed token and
                    its expiry. The token is bound to that one room and to this caller (the
                    doctor is the moderator, the patient is not), so it cannot be reused for
                    another visit. The client never sends a room, a user id or a role.

                    When JaaS is disabled the response keeps the persisted session data with
                    `joinUrl=null` and `meeting=null`; a stored link is never released as a
                    joinable route.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The attendance details; "
                    + "`joinUrl` and `meeting` are null when JaaS is disabled."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the caller is not one of "
                    + "the two parties, or `AUTH-012` the request is outside the availability "
                    + "window."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the appointment is "
                    + "cancelled or already completed.")
    })
    @GetMapping("/{id}/session")
    public SessionInfoResponse session(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @Parameter(description = "Appointment id.", example = "501")
                                       @PathVariable Long id,
                                       HttpServletResponse response) {
        forbidCaching(response);
        return sessionService.session(principal.id(), id);
    }

    /** 3.5.10 (S3) - the doctor replaces the slot's video link. */
    @Operation(operationId = "updateSessionLink", summary = "Replace the video link of a visit",
            description = """
                    The doctor replaces the video link of an active virtual appointment. The URL is
                    written on the slot, because the slot owns the room; it must be an `https://`
                    URL of at most 500 characters. An in-person appointment has no link to replace.

                    JaaS is the only meeting provider. When JaaS is enabled the room is managed by
                    the server: a client-chosen room would not match the signed `room` claim, and
                    the request answers `422 BIZ-010` without changing the stored link. When JaaS
                    is disabled the supplied link is saved on the slot, and the response carries
                    the persisted session data with `joinUrl=null` and `meeting=null`, so the
                    stored link is never exposed as a joinable meeting.

                    Requires `ROLE_DOCTOR` and ownership of the appointment.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The attendance details; "
                    + "`joinUrl` and `meeting` are null when JaaS is disabled."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or does not belong to this doctor."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the appointment is not "
                    + "active."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the appointment is an "
                    + "in-person visit, or JaaS is enabled and the managed room cannot be "
                    + "replaced.")
    })
    @PutMapping("/{id}/session/link")
    @PreAuthorize("hasRole('DOCTOR')")
    public SessionInfoResponse updateLink(@AuthenticationPrincipal HamyarPrincipal principal,
                                          @Parameter(description = "Appointment id.", example = "501")
                                          @PathVariable Long id,
                                          @Valid @RequestBody SessionLinkRequest request,
                                          HttpServletResponse response) {
        forbidCaching(response);
        return sessionService.updateLink(principal.id(), id, request);
    }

    /** P2-08 - the attendance report of the visit, for its two parties only. */
    @Operation(operationId = "getAttendanceReport", summary = "Read the attendance report",
            description = """
                    Attendance of the doctor and the patient of one virtual appointment, derived
                    from the stored JaaS events; nothing is persisted and no percentage is capped.

                    Only the patient and the doctor of that appointment may read it; anyone else
                    receives `404 RES-001`, exactly like a read of a foreign appointment. An
                    `IN_PERSON` appointment has no video attendance and answers `422 BIZ-010`.

                    Duplicate deliveries, open connections, connections without a join time and
                    invalid intervals are all visible in the counts. An open connection is never
                    extended to the current time. When the scheduled duration is not usable the
                    percentages are `null` and the status is `NOT_CALCULABLE`.

                    `webhookProcessing` counts the webhook events of this visit by state. While an
                    event is queued, in progress, waiting for a retry or failed for good, the report
                    stays `INCOMPLETE`: the stored connections are then a lower bound. Events of
                    other visits, other App IDs and rotated or ambiguous rooms are never counted.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The attendance report."),
            @ApiResponse(responseCode = "401", description = "`AUTH-002` no valid access token."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or does not belong to this caller."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the appointment is an "
                    + "in-person visit and has no video attendance.")
    })
    @GetMapping("/{id}/attendance-report")
    public AttendanceReportResponse attendanceReport(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Appointment id.", example = "501") @PathVariable Long id) {
        return attendanceReportService.report(principal.id(), id);
    }

    /**
     * The body can carry a signed token, so no cache and no revalidation by a proxy may keep it.
     */
    private static void forbidCaching(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
    }
}
