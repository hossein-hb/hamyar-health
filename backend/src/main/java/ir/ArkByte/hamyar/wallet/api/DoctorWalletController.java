package ir.ArkByte.hamyar.wallet.api;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.wallet.api.dto.DoctorWalletResponse;
import ir.ArkByte.hamyar.wallet.api.dto.DoctorWalletTransactionResponse;
import ir.ArkByte.hamyar.wallet.service.DoctorWalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Doctor Wallet", description = "Read-only dedicated wallet balance and immutable transaction history for the authenticated doctor. Amounts are Toman (IRT).")
@io.swagger.v3.oas.annotations.security.SecurityRequirements({
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "cookieAuth")
})
@RestController
@RequestMapping("/wallet/doctor")
@PreAuthorize("hasRole('DOCTOR')")
public class DoctorWalletController {

    private final DoctorWalletService doctorWalletService;

    public DoctorWalletController(DoctorWalletService doctorWalletService) {
        this.doctorWalletService = doctorWalletService;
    }

    @Operation(operationId = "getDoctorWallet", summary = "Get the authenticated doctor's wallet",
            description = "DOCTOR only. Returns only the authenticated doctor's wallet. A zero-balance wallet is created on first access. The wallet reuses the existing doctor financial account; clients cannot set or change the balance.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Doctor wallet balance in Toman (IRT)."),
            @ApiResponse(responseCode = "403", description = "Caller is not a doctor."),
            @ApiResponse(responseCode = "404", description = "Authenticated user has no doctor profile.")
    })
    @GetMapping
    public DoctorWalletResponse getWallet(@AuthenticationPrincipal HamyarPrincipal principal) {
        return doctorWalletService.getWallet(principal.id());
    }

    @Operation(operationId = "getDoctorWalletTransactions", summary = "List the authenticated doctor's wallet transactions",
            description = "DOCTOR only. Returns only the authenticated doctor's immutable ledger history, newest first by default. Entries are posted with status COMPLETED and retain the existing doctor financial transaction types. No endpoint accepts a client-supplied balance or transaction amount.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A page of the doctor's own wallet ledger entries."),
            @ApiResponse(responseCode = "403", description = "Caller is not a doctor."),
            @ApiResponse(responseCode = "404", description = "Authenticated user has no doctor profile.")
    })
    @GetMapping("/transactions")
    public PageResponse<DoctorWalletTransactionResponse> transactions(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Page, size and sort; supported sort fields include id and createdAt.")
            @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC)
            Pageable pageable) {
        return doctorWalletService.getTransactions(principal.id(), pageable);
    }
}
