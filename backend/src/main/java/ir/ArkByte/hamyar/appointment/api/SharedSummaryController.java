package ir.ArkByte.hamyar.appointment.api;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.appointment.api.dto.SharedSummaryResponse;
import ir.ArkByte.hamyar.appointment.service.SharedSummaryService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** The assessment summary a patient shared with the doctor of one appointment (Sprint 3: 3.4.15). */
@Tag(name = "Shared Summaries", description = "The assessment summary a patient chose to share "
        + "with the doctor of one appointment (NFR-03).")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/doctors/me/appointments")
public class SharedSummaryController {

    private final SharedSummaryService sharedSummaryService;

    public SharedSummaryController(SharedSummaryService sharedSummaryService) {
        this.sharedSummaryService = sharedSummaryService;
    }

    /** 3.4.15 (S3) - 403 AUTH-011 when the patient did not share the summary. */
    @Operation(operationId = "getPatientSummary", summary = "Read a patient's shared summary",
            description = """
                    The assessment summary the patient consented to share for this appointment.
                    Consent is required on both counts: the appointment must reference an
                    assessment and `shareSummaryWithDoctor` must be `true`; otherwise the doctor
                    receives `403 AUTH-011`. The patient can change this through
                    `PUT /appointments/{id}/share-summary`.

                    Requires `ROLE_DOCTOR` and ownership of the appointment.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The shared summary."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the patient did not share "
                    + "a summary for this appointment."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the appointment does not "
                    + "exist or does not belong to this doctor.")
    })
    @GetMapping("/{id}/patient-summary")
    @PreAuthorize("hasRole('DOCTOR')")
    public SharedSummaryResponse patientSummary(@AuthenticationPrincipal HamyarPrincipal principal,
                                                @Parameter(description = "Appointment id.",
                                                        example = "501")
                                                @PathVariable Long id) {
        return sharedSummaryService.patientSummary(principal.id(), id);
    }
}
