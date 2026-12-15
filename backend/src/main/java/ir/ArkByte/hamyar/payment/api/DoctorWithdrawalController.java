package ir.ArkByte.hamyar.payment.api;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalRequest;
import ir.ArkByte.hamyar.payment.api.dto.DoctorWithdrawalResponse;
import ir.ArkByte.hamyar.payment.service.DoctorWithdrawalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Doctor Financials & Withdrawals", description = "Doctor-owned internal financial summaries, ledger, and simulated withdrawals. No external bank transfer occurs.")
@RestController
@RequestMapping("/doctors/me/withdrawals")
@io.swagger.v3.oas.annotations.security.SecurityRequirements({
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "cookieAuth")
})
@PreAuthorize("hasRole('DOCTOR')")
public class DoctorWithdrawalController {

    private final DoctorWithdrawalService withdrawals;

    public DoctorWithdrawalController(DoctorWithdrawalService withdrawals) {
        this.withdrawals = withdrawals;
    }

    @Operation(summary = "Create a simulated doctor withdrawal", description = "DOCTOR only; always acts on the authenticated doctor's own account. Requires an Idempotency-Key of 1–80 characters after trimming. Amount is a positive Toman (IRT) value with at most two decimal places, and cannot exceed max(available balance − outstanding debt, 0). Card number and Iranian IBAN are format/checksum validated only; ownership is not verified. Only masked values are persisted and returned. The withdrawal completes synchronously in SIMULATED mode; no bank transfer or settlement occurs. Reusing the same key with the same request payload returns the original result without another debit. Reusing it with a different amount or bank details returns HTTP 409.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Simulated withdrawal completed; bank details are masked."),
            @ApiResponse(responseCode = "400", description = "Required Idempotency-Key header is missing (`VAL-001`)."),
            @ApiResponse(responseCode = "409", description = "The key was already used with a different request (`BIZ-004`)."),
            @ApiResponse(responseCode = "422", description = "Invalid key length, amount, available balance, card number, or Iranian IBAN."),
            @ApiResponse(responseCode = "404", description = "Authenticated user has no doctor profile.")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DoctorWithdrawalResponse create(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Required request idempotency key. Trimmed before use; accepted length is 1–80 characters. Same doctor and same key/payload returns the original withdrawal; same key with changed payload conflicts.", required = true, example = "withdrawal-request-2026-01")
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody DoctorWithdrawalRequest request) {
        return withdrawals.create(principal.id(), idempotencyKey, request);
    }

    @Operation(summary = "List own simulated withdrawals", description = "DOCTOR only. Returns a page of withdrawals belonging only to the authenticated doctor, newest first by default. Supports page, size, and sort parameters.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of masked withdrawal records."),
            @ApiResponse(responseCode = "404", description = "Authenticated user has no doctor profile.")
    })
    @GetMapping
    public PageResponse<DoctorWithdrawalResponse> history(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return withdrawals.history(principal.id(), pageable);
    }

    @Operation(summary = "Get one own simulated withdrawal", description = "DOCTOR only. A withdrawal belonging to another doctor is not visible and returns the same not-found behavior as an unknown id.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Withdrawal details with masked bank values and post-withdrawal account snapshots."),
            @ApiResponse(responseCode = "404", description = "Withdrawal does not exist or is not owned by the authenticated doctor.")
    })
    @GetMapping("/{withdrawalId}")
    public DoctorWithdrawalResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @Parameter(description = "Withdrawal id owned by the authenticated doctor.", example = "31")
                                        @PathVariable Long withdrawalId) {
        return withdrawals.get(principal.id(), withdrawalId);
    }
}
