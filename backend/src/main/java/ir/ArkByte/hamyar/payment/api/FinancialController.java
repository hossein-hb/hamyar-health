package ir.ArkByte.hamyar.payment.api;

import java.time.Instant;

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
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Doctor Financials & Withdrawals", description = "Doctor's own simulated financial summary and ledger. Amounts are Toman (IRT); no bank transfer or settlement is implied.")
@io.swagger.v3.oas.annotations.security.SecurityRequirements({
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "cookieAuth")
})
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

    @Operation(tags = {"Financial Policies & Administration"}, summary = "Read the active appointment commission policy", description = "ADMIN only. Returns the active immutable version. A missing policy means appointment payments remain disabled; the rate is a percentage, not a currency amount.")
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current immutable policy version."),
            @ApiResponse(responseCode = "404", description = "No active commission policy is configured.")
    })
    @GetMapping("/admin/commission-policy")
    @PreAuthorize("hasRole('ADMIN')")
    public CommissionPolicyResponse currentCommissionPolicy(@AuthenticationPrincipal HamyarPrincipal principal) {
        return commissionPolicies.current(principal.id());
    }

    @Operation(tags = {"Financial Policies & Administration"}, summary = "Create and activate a commission policy", description = "ADMIN only. Creates a new immutable version; prior payments retain their stored snapshots. Rate is a percentage from 0.00 to less than 100.00, not a currency amount.")
    @io.swagger.v3.oas.annotations.responses.ApiResponses({
            @ApiResponse(responseCode = "201", description = "New policy version activated."),
            @ApiResponse(responseCode = "422", description = "Rate must be from 0.00 inclusive to less than 100.00, with at most two decimals.")
    })
    @PostMapping("/admin/commission-policy")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public CommissionPolicyResponse createCommissionPolicy(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @RequestBody CommissionPolicyRequest request) {
        return commissionPolicies.createAndActivate(principal.id(), request);
    }

    @Operation(tags = {"Doctor Financials & Withdrawals"}, summary = "Read own doctor financial summary", description = "DOCTOR only; the account is selected from the authenticated doctor and cannot be queried for another doctor. Shows internal simulated available earnings and outstanding debt, not an actual bank balance or withdrawable balance.")
    @ApiResponse(responseCode = "200", description = "Doctor's own account summary.")
    @GetMapping("/doctor/me/summary")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorFinancialSummaryResponse doctorSummary(@AuthenticationPrincipal HamyarPrincipal principal) {
        return financialQueries.doctorSummary(principal.id());
    }

    @Operation(tags = {"Doctor Financials & Withdrawals"}, summary = "Read own doctor financial ledger", description = "DOCTOR only; returns only the authenticated doctor's paginated immutable simulated entries in Toman (IRT). Supports page, size, and sort parameters; default is 20 newest entries.")
    @ApiResponse(responseCode = "200", description = "Page of the doctor's own ledger entries.")
    @GetMapping("/doctor/me/ledger")
    @PreAuthorize("hasRole('DOCTOR')")
    public PageResponse<FinancialLedgerEntryResponse> doctorLedger(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return financialQueries.doctorLedger(principal.id(), pageable);
    }

    @Operation(tags = {"Platform Financials"}, summary = "Read Hamyar platform financial summary", description = "ADMIN only. Returns the current simulated platform account balance plus period indicators: successful captured appointment payments, completed refunds, and signed net platform ledger revenue. Optional `from` and `to` ISO-8601 instants bound the period [from, to). The balance is from the account row, not a bank balance.")
    @GetMapping("/admin/platform/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public PlatformFinancialSummaryResponse platformSummary(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return financialQueries.platformSummary(principal.id(), from, to);
    }

    @Operation(tags = {"Platform Financials"}, summary = "Read Hamyar platform ledger", description = "ADMIN only. Returns paginated immutable simulated ledger entries in Toman (IRT), newest first by default. Optional `from` and `to` ISO-8601 instants bound the ledger [from, to). Supports page, size, and sort parameters.")
    @GetMapping("/admin/platform/ledger")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<FinancialLedgerEntryResponse> platformLedger(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return financialQueries.platformLedger(principal.id(), from, to, pageable);
    }
}
