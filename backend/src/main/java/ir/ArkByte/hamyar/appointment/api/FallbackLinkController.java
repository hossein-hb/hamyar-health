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

import ir.ArkByte.hamyar.appointment.api.dto.FallbackLinkRequest;
import ir.ArkByte.hamyar.appointment.api.dto.FallbackLinkResponse;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.video.service.FallbackLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

/**
 * Shared fallback link (Google Meet) of a virtual appointment.
 *
 * <p>The doctor of the appointment submits the link; the doctor and the patient read the same
 * persisted URL and expiration. The endpoint is independent of JaaS.</p>
 */
@Tag(name = "Appointment Fallback Link", description = "Doctor-entered Google Meet link shared "
        + "by the two parties of a virtual appointment until it expires.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/appointments")
public class FallbackLinkController {

    private final FallbackLinkService fallbackLinkService;

    public FallbackLinkController(FallbackLinkService fallbackLinkService) {
        this.fallbackLinkService = fallbackLinkService;
    }

    @Operation(operationId = "getFallbackLink", summary = "Read the shared fallback link",
            description = """
                    Returns the persisted Google Meet link and its expiration to the doctor or
                    patient of a virtual appointment. The link may be read before the start time
                    and after the appointment is completed, while it has not expired. A cancelled,
                    payment-pending or expired appointment is rejected. An in-person appointment
                    answers `422 BIZ-010`; an expired link answers `422 BIZ-010`; a missing link
                    answers `404 RES-001`. The response is never cached.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The persisted link and expiration."),
            @ApiResponse(responseCode = "401", description = "`AUTH-002` no valid access token."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist, does not belong to this caller, or has no stored link."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the appointment is "
                    + "cancelled or otherwise not eligible."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the appointment is an "
                    + "in-person visit or the link has expired.")
    })
    @GetMapping("/{id}/session/fallback-link")
    public FallbackLinkResponse getFallbackLink(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Appointment id.", example = "501") @PathVariable Long id,
            HttpServletResponse response) {
        forbidCaching(response);
        return fallbackLinkService.getFallbackLink(id, principal.id());
    }

    @Operation(operationId = "submitFallbackLink", summary = "Submit the shared fallback link",
            description = """
                    The doctor of a virtual appointment submits a Google Meet URL of the form
                    `https://meet.google.com/abc-defg-hij`. The link expires at the appointment end
                    plus the configured margin.

                    While a stored link is valid, submitting the exact same URL returns the stored
                    values unchanged, and a different URL answers `409 BIZ-004`. After the link has
                    expired a new URL may be stored with a recalculated expiration. Submission and
                    replacement are allowed only before the appointment end; at or after the end
                    time the request answers `422 BIZ-010`. Completed or cancelled appointments
                    reject submission. A missing virtual session is not created automatically.
                    The response is never cached.

                    Requires `ROLE_DOCTOR` and ownership of the appointment.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The stored link and expiration."),
            @ApiResponse(responseCode = "401", description = "`AUTH-002` no valid access token."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the caller is not a "
                    + "doctor."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist, does not belong to this doctor, or has no virtual session."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the appointment is not "
                    + "active or a valid different link already exists."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` the URL is invalid, or "
                    + "`BIZ-010` the appointment is an in-person visit or its end time has "
                    + "passed.")
    })
    @PutMapping("/{id}/session/fallback-link")
    @PreAuthorize("hasRole('DOCTOR')")
    public FallbackLinkResponse submitFallbackLink(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Appointment id.", example = "501") @PathVariable Long id,
            @Valid @RequestBody FallbackLinkRequest request,
            HttpServletResponse response) {
        forbidCaching(response);
        return fallbackLinkService.submitFallbackLink(id, principal.id(), request.url());
    }

    /** The body carries a meeting link, so no cache and no proxy revalidation may keep it. */
    private static void forbidCaching(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
    }
}
