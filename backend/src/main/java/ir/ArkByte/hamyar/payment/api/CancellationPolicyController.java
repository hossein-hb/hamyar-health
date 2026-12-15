package ir.ArkByte.hamyar.payment.api;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.payment.api.dto.CancellationPolicyRequest;
import ir.ArkByte.hamyar.payment.api.dto.CancellationPolicyResponse;
import ir.ArkByte.hamyar.payment.service.CancellationPolicyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "Financial Policies & Administration", description = "ADMIN-managed immutable commission and cancellation policy versions.")
@io.swagger.v3.oas.annotations.security.SecurityRequirements({
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "cookieAuth")
})
@RestController
@RequestMapping("/financial/admin/cancellation-policy")
public class CancellationPolicyController {

    private final CancellationPolicyService policies;

    public CancellationPolicyController(CancellationPolicyService policies) {
        this.policies = policies;
    }

    @Operation(summary = "Read active cancellation policy", description = "ADMIN only. Returns the active immutable policy version, actor-specific minute thresholds, and penalty percentages. If no policy is active, a policy-dependent cancellation decision cannot use an invented penalty.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active policy with immutable version and actor-specific time rules."),
            @ApiResponse(responseCode = "404", description = "No active cancellation policy is configured.")
    })
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public CancellationPolicyResponse current(@AuthenticationPrincipal HamyarPrincipal principal) {
        return policies.current(principal.id());
    }

    @Operation(summary = "Create and activate cancellation policy", description = "ADMIN only. Creates a new immutable version for future cancellation decisions; prior decisions retain their policy version. Both actor rule lists must be non-empty, have unique thresholds and include a zero-minute fallback. The Hamyar and doctor penalty-share percentages must total 100; when both are omitted they default to 30.00 and 70.00 respectively.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "New policy version is active."),
            @ApiResponse(responseCode = "422", description = "Invalid policy percentages or rules, including missing zero-minute fallbacks or shares that do not total 100.")
    })
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CancellationPolicyResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @Valid @RequestBody CancellationPolicyRequest request) {
        return policies.createAndActivate(principal.id(), request);
    }
}
