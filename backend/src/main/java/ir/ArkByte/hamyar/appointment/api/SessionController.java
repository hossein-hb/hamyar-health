package ir.ArkByte.hamyar.appointment.api;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.appointment.api.dto.SessionInfoResponse;
import ir.ArkByte.hamyar.appointment.api.dto.SessionLinkRequest;
import ir.ArkByte.hamyar.appointment.service.SessionService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Attendance details and the video link (Sprint 3: 3.5.9-3.5.10; NFR-04). */
@Tag(name = "Appointment Sessions", description = "How a booked visit is attended: the clinic "
        + "address or the video link, released only to the two parties inside the time window.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/appointments")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    /** 3.5.9 (S3) - the join link only inside the window, to the two parties. */
    @Operation(operationId = "getSessionInfo", summary = "Read the attendance details",
            description = """
                    The only endpoint that releases the meeting data of a visit, and only to the
                    patient and the doctor of that appointment:

                    * `IN_PERSON` - `sessionType`, `locationAddress`, `startAt`, `endAt`, `status`;
                    * `VIRTUAL` - the same plus `joinUrl`, which is `null` outside the window.

                    The window opens 15 minutes before `startAt` and closes at `endAt`; asking
                    earlier or later answers `403 AUTH-012` with the moment the link becomes
                    available. The first read inside the window marks the virtual session
                    `IN_PROGRESS`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The attendance details."),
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
                                       @PathVariable Long id) {
        return sessionService.session(principal.id(), id);
    }

    /** 3.5.10 (S3) - the doctor replaces the slot's video link. */
    @Operation(operationId = "updateSessionLink", summary = "Replace the video link of a visit",
            description = """
                    The doctor replaces the video link of an active virtual appointment. The URL is
                    written on the slot, because the slot owns the room; it must be an `https://`
                    URL of at most 500 characters. An in-person appointment has no link to replace.

                    Requires `ROLE_DOCTOR` and ownership of the appointment.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The attendance details with the new "
                    + "link."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or does not belong to this doctor."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the appointment is not "
                    + "active."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the appointment is an "
                    + "in-person visit and has no video link.")
    })
    @PutMapping("/{id}/session/link")
    @PreAuthorize("hasRole('DOCTOR')")
    public SessionInfoResponse updateLink(@AuthenticationPrincipal HamyarPrincipal principal,
                                          @Parameter(description = "Appointment id.", example = "501")
                                          @PathVariable Long id,
                                          @Valid @RequestBody SessionLinkRequest request) {
        return sessionService.updateLink(principal.id(), id, request);
    }
}
