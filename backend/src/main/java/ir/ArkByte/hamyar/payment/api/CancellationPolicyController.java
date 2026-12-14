package ir.ArkByte.hamyar.payment.api;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.payment.api.dto.CancellationPolicyRequest;
import ir.ArkByte.hamyar.payment.api.dto.CancellationPolicyResponse;
import ir.ArkByte.hamyar.payment.service.CancellationPolicyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Cancellation Policies", description = "ADMIN-managed versioned time-window cancellation penalties; all rates are configurable percentages.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/financial/admin/cancellation-policy")
public class CancellationPolicyController {

    private final CancellationPolicyService policies;

    public CancellationPolicyController(CancellationPolicyService policies) {
        this.policies = policies;
    }

    @Operation(summary = "Read active cancellation policy", description = "ADMIN only. If no policy is active, paid patient/doctor cancellation is disabled rather than using an invented penalty.")
    @ApiResponse(responseCode = "200", description = "Active policy with immutable version and actor-specific time rules.")
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public CancellationPolicyResponse current(@AuthenticationPrincipal HamyarPrincipal principal) {
        return policies.current(principal.id());
    }

    @Operation(summary = "Create and activate cancellation policy", description = "ADMIN only. New version affects future cancellation decisions. Rules require unique minute thresholds and a zero-minute fallback. The patient penalty distribution defaults to 30% Hamyar / 70% doctor and can be explicitly configured.")
    @ApiResponse(responseCode = "201", description = "New policy version is active.")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CancellationPolicyResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @Valid @RequestBody CancellationPolicyRequest request) {
        return policies.createAndActivate(principal.id(), request);
    }
}
