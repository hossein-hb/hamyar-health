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
import ir.ArkByte.hamyar.payment.api.dto.PatientRefundResponse;

import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.payment.service.RefundQueryService;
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
    private final RefundQueryService refundQueryService;

    public PaymentController(PaymentService paymentService, RefundQueryService refundQueryService) {
        this.paymentService = paymentService;
        this.refundQueryService = refundQueryService;
    }

    @Operation(operationId = "initiatePayment", summary = "Initiate a payment",
            description = "PATIENT only. Creates a pending wallet top-up payment and returns a simulated gateway URL. Amount is Toman (IRT); 50000.00 means 50,000 Toman.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Payment initiated."),
            @ApiResponse(responseCode = "422", description = "Invalid Toman amount.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/initiate")
    @PreAuthorize("hasRole('PATIENT')")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentInitiateResponse initiate(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @Valid @RequestBody PaymentInitiateRequest request) {
        return paymentService.initiate(principal.id(), request.amount(), request.description());
    }

    @Operation(operationId = "initiateAppointmentPayment", summary = "Initiate an appointment payment",
            description = "Creates a separate simulated appointment payment using the immutable price snapshot recorded at booking. The client cannot supply or override the amount. A configured commission policy is required. On verified success, internal doctor/platform allocations are recorded; no wallet credit, real transfer, or settlement occurs.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Appointment payment initiated."),
            @ApiResponse(responseCode = "403", description = "Requires ROLE_PATIENT and appointment ownership."),
            @ApiResponse(responseCode = "404", description = "Appointment does not exist or is not owned by the patient."),
            @ApiResponse(responseCode = "409", description = "A pending or approved appointment payment already exists."),
            @ApiResponse(responseCode = "422", description = "The appointment has no valid booking-time price or no active commission policy is configured.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/appointments/{appointmentId}/initiate")
    @PreAuthorize("hasRole('PATIENT')")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentInitiateResponse initiateAppointment(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Appointment id owned by the authenticated patient.", example = "501")
            @PathVariable @Positive Long appointmentId) {
        return paymentService.initiateAppointment(principal.id(), appointmentId);
    }

    @Operation(operationId = "payAppointmentFromWallet", summary = "Pay an appointment from the patient's wallet",
            description = "PATIENT only. The amount is taken from the appointment's immutable booking-time price snapshot; the endpoint accepts no amount or commission from the client. The wallet debit and doctor/platform allocation are atomic internal accounting entries; no gateway is called.")
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/appointments/{appointmentId}/wallet")
    @PreAuthorize("hasRole('PATIENT')")
    public PaymentResponse payAppointmentFromWallet(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Appointment owned by the authenticated patient.")
            @PathVariable @Positive Long appointmentId) {
        return paymentService.payAppointmentFromWallet(principal.id(), appointmentId);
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
            description = "Admin-only for supported non-top-up payment purposes. WALLET_TOP_UP cannot be manually approved and is credited only after successful gateway verification. Amounts are Toman (IRT).")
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

    @Operation(operationId = "listPaymentRefunds", summary = "List refunds for a payment",
            description = "PATIENT may view only refunds for their own payment; ADMIN may view any payment's refund history. Provider responses and internal failure details are never exposed. Results are paginated and a successful status in the Mock environment is simulated, not a bank settlement.")
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{id}/refunds")
    @PreAuthorize("hasAnyRole('PATIENT', 'ADMIN')")
    public PageResponse<PatientRefundResponse> refunds(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PathVariable @Positive Long id,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return refundQueryService.forPayment(id, principal.id(), principal.role(), pageable);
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
