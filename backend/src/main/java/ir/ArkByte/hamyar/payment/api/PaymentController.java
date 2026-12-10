package ir.ArkByte.hamyar.payment.api;

import java.util.HashMap;
import java.util.Map;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentCallbackResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentInitiateRequest;
import ir.ArkByte.hamyar.payment.api.dto.PaymentInitiateResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentRejectRequest;
import ir.ArkByte.hamyar.payment.api.dto.PaymentResponse;

import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Payments", description = "Payment initiation and status. All monetary amounts are Toman (IRT).")
@RestController
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Operation(operationId = "initiatePayment", summary = "Initiate a payment",
            description = "Creates a pending payment and returns a simulated gateway URL. Amount is Toman (IRT); 50000.00 means 50,000 Toman.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Payment initiated."),
            @ApiResponse(responseCode = "422", description = "Invalid Toman amount.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/initiate")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentInitiateResponse initiate(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @Valid @RequestBody PaymentInitiateRequest request) {
        return paymentService.initiate(principal.id(), request.amount(), request.description());
    }

    @Operation(operationId = "paymentGatewayCallback", summary = "Receive a gateway callback",
            description = "Public simulated gateway callback. The server validates the unpredictable authority using the gateway adapter; the success parameter alone is never trusted. It returns no payment details.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Generic callback acknowledgement; unknown and invalid references are indistinguishable."))
    @GetMapping("/callback")
    public PaymentCallbackResponse callback(
            @Parameter(description = "Payment id supplied in the gateway redirect.", example = "501")
            @RequestParam @Positive Long paymentId,
            @Parameter(description = "Simulated gateway outcome; not trusted without the authority.", example = "true")
            @RequestParam String success,
            @Parameter(description = "Unpredictable authority returned at initiation.")
            @RequestParam String authority,
            @Parameter(description = "Optional gateway reference.")
            @RequestParam(required = false) String gatewayReference) {
        Map<String, String> params = new HashMap<>();
        params.put("success", success);
        params.put("authority", authority);
        if (gatewayReference != null) {
            params.put("gatewayReference", gatewayReference);
        }
        return paymentService.processCallback(paymentId, params);
    }

    @Operation(operationId = "manuallyApprovePayment", summary = "Manually approve a payment",
            description = "Admin-only. Approves a pending payment and credits the owner's wallet atomically. Amounts are Toman (IRT).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Approved payment."),
            @ApiResponse(responseCode = "403", description = "Requires ROLE_ADMIN."),
            @ApiResponse(responseCode = "409", description = "Payment is not pending.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public PaymentResponse approve(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @Parameter(description = "Payment id.", example = "501")
                                   @PathVariable @Positive Long id) {
        return paymentService.approveManually(id, principal.id());
    }

    @Operation(operationId = "manuallyRejectPayment", summary = "Reject a payment",
            description = "Admin-only. A pending payment can be rejected once; provide a reason.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rejected payment."),
            @ApiResponse(responseCode = "403", description = "Requires ROLE_ADMIN."),
            @ApiResponse(responseCode = "409", description = "Payment is not pending.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public PaymentResponse reject(@AuthenticationPrincipal HamyarPrincipal principal,
                                  @Parameter(description = "Payment id.", example = "501")
                                  @PathVariable @Positive Long id,
                                  @Valid @RequestBody PaymentRejectRequest request) {
        return paymentService.rejectManually(id, principal.id(), request.reason());
    }

    @Operation(operationId = "listCurrentUserPayments", summary = "List current user's payments",
            description = "Returns only payments owned by the authenticated caller, newest first. Amounts are Toman (IRT).")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "A page of the caller's payments."))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<PaymentResponse> listMine(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return paymentService.getUserPayments(principal.id(), pageable);
    }

    @Operation(operationId = "getPayment", summary = "Get payment details",
            description = "Only the payment owner or an administrator can view details. Amounts are Toman (IRT).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment details."),
            @ApiResponse(responseCode = "404", description = "Payment does not exist or is not visible to the caller.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public PaymentResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                               @Parameter(description = "Payment id.", example = "501")
                               @PathVariable @Positive Long id) {
        return paymentService.getPayment(id, principal.id(), principal.role() == RoleName.ADMIN);
    }
}
