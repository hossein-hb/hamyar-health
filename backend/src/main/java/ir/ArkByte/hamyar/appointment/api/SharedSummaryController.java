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

/** The assessment summary a patient shared with the doctor of one appointment (Sprint 3: 3.4.15). */
@RestController
@RequestMapping("/doctors/me/appointments")
public class SharedSummaryController {

    private final SharedSummaryService sharedSummaryService;

    public SharedSummaryController(SharedSummaryService sharedSummaryService) {
        this.sharedSummaryService = sharedSummaryService;
    }

    /** 3.4.15 (S3) - 403 AUTH-011 when the patient did not share the summary. */
    @GetMapping("/{id}/patient-summary")
    @PreAuthorize("hasRole('DOCTOR')")
    public SharedSummaryResponse patientSummary(@AuthenticationPrincipal HamyarPrincipal principal,
                                                @PathVariable Long id) {
        return sharedSummaryService.patientSummary(principal.id(), id);
    }
}
