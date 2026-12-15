package ir.ArkByte.hamyar.wallet.api;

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

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentInitiateRequest;
import ir.ArkByte.hamyar.payment.api.dto.PaymentInitiateResponse;
import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.wallet.api.dto.WalletResponse;
import ir.ArkByte.hamyar.wallet.api.dto.WalletTransactionResponse;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "Patient Wallet", description = "Patient wallet balance, top-up, and immutable transaction history. Amounts are Toman (IRT).")
@io.swagger.v3.oas.annotations.security.SecurityRequirements({
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "cookieAuth")
})
@RestController
@RequestMapping("/wallet")
@PreAuthorize("hasRole('PATIENT')")
public class WalletController {

    private final WalletService walletService;
    private final PaymentService paymentService;

    public WalletController(WalletService walletService, PaymentService paymentService) {
        this.walletService = walletService;
        this.paymentService = paymentService;
    }

    @Operation(operationId = "getCurrentWallet", summary = "Get the current user's wallet",
            description = "PATIENT only; returns only the authenticated patient's wallet. Creates a wallet with a zero Toman balance on first access. Balance is Toman (IRT); the wallet is separate from doctor and platform financial accounts.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Wallet balance in Toman (IRT)."))
    @GetMapping
    public WalletResponse getWallet(@AuthenticationPrincipal HamyarPrincipal principal) {
        return walletService.getWalletForCurrentUser(principal.id());
    }

    @Operation(operationId = "getWalletTransactions", summary = "List wallet ledger entries",
            description = "Returns this patient's wallet history, newest first. PATIENT only; monetary values are in Toman (IRT).")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "A page of wallet ledger entries."))
    @GetMapping("/transactions")
    public PageResponse<WalletTransactionResponse> transactions(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Page, size and sort; supported sort fields include id and createdAt.")
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return walletService.getTransactions(principal.id(), pageable);
    }

    @Operation(operationId = "topUpWallet", summary = "Start a wallet top-up",
            description = "PATIENT only. Creates a PENDING WALLET_TOP_UP payment and returns a simulated Mock Gateway URL. Submit an amount in Toman (IRT), not card, CVV, OTP, or banking credentials. The wallet is credited only after a verified successful callback; 50000.00 means 50,000 Toman.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Pending payment and simulated gateway URL."),
            @ApiResponse(responseCode = "422", description = "Amount must be positive and have at most two decimal places."),
            @ApiResponse(responseCode = "503", description = "The simulated gateway could not initialize the payment (`SRV-002`).")
    })
    @PostMapping("/topup")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentInitiateResponse topUp(@AuthenticationPrincipal HamyarPrincipal principal,
                                         @Valid @RequestBody PaymentInitiateRequest request) {
        return paymentService.initiate(principal.id(), request.amount(), request.description());
    }
}
