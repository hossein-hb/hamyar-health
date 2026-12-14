package ir.ArkByte.hamyar.payment.api;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyRequest;
import ir.ArkByte.hamyar.payment.api.dto.CommissionPolicyResponse;
import ir.ArkByte.hamyar.payment.api.dto.DoctorFinancialSummaryResponse;
import ir.ArkByte.hamyar.payment.api.dto.FinancialLedgerEntryResponse;
import ir.ArkByte.hamyar.payment.api.dto.PlatformFinancialSummaryResponse;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.payment.service.FinancialQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Financial Accounts", description = "Read-only simulated doctor and Hamyar accounting records. All amounts are Toman (IRT); none imply a bank transfer or settlement.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/financial")
public class FinancialController {

    private final CommissionPolicyService commissionPolicies;
    private final FinancialQueryService financialQueries;

    public FinancialController(CommissionPolicyService commissionPolicies,
                               FinancialQueryService financialQueries) {
        this.commissionPolicies = commissionPolicies;
        this.financialQueries = financialQueries;
    }

    @Operation(summary = "Read the active appointment commission policy", description = "ADMIN only. A missing policy means appointment payments remain disabled.")
    @ApiResponse(responseCode = "200", description = "Current immutable policy version.")
    @GetMapping("/admin/commission-policy")
    @PreAuthorize("hasRole('ADMIN')")
    public CommissionPolicyResponse currentCommissionPolicy(@AuthenticationPrincipal HamyarPrincipal principal) {
        return commissionPolicies.current(principal.id());
    }

    @Operation(summary = "Create and activate a commission policy", description = "ADMIN only. Creates a new version; prior payments retain their stored snapshots. Rate is a percentage from 0.00 to less than 100.00.")
    @ApiResponse(responseCode = "201", description = "New policy version activated.")
    @PostMapping("/admin/commission-policy")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CommissionPolicyResponse createCommissionPolicy(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @RequestBody CommissionPolicyRequest request) {
        return commissionPolicies.createAndActivate(principal.id(), request);
    }

    @Operation(summary = "Read own doctor financial summary", description = "DOCTOR only. Shows internal simulated available earnings and tracked debt, not an actual bank balance.")
    @GetMapping("/doctor/me/summary")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorFinancialSummaryResponse doctorSummary(@AuthenticationPrincipal HamyarPrincipal principal) {
        return financialQueries.doctorSummary(principal.id());
    }

    @Operation(summary = "Read own doctor financial ledger", description = "DOCTOR only. Paginated immutable simulated entries in Toman (IRT). Supports standard page, size, and sort parameters.")
    @GetMapping("/doctor/me/ledger")
    @PreAuthorize("hasRole('DOCTOR')")
    public PageResponse<FinancialLedgerEntryResponse> doctorLedger(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return financialQueries.doctorLedger(principal.id(), pageable);
    }

    @Operation(summary = "Read Hamyar platform financial summary", description = "ADMIN only. This dedicated simulated accounting balance is not an ordinary admin wallet or a bank balance.")
    @GetMapping("/admin/platform/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public PlatformFinancialSummaryResponse platformSummary(@AuthenticationPrincipal HamyarPrincipal principal) {
        return financialQueries.platformSummary(principal.id());
    }

    @Operation(summary = "Read Hamyar platform ledger", description = "ADMIN only. Paginated immutable simulated ledger entries in Toman (IRT). Supports standard page, size, and sort parameters.")
    @GetMapping("/admin/platform/ledger")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<FinancialLedgerEntryResponse> platformLedger(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return financialQueries.platformLedger(principal.id(), pageable);
    }
}
