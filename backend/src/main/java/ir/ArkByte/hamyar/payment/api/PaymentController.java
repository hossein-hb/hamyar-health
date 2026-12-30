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
import ir.ArkByte.hamyar.payment.api.dto.PatientFinancialTransactionResponse;
import ir.ArkByte.hamyar.payment.api.dto.PatientRefundResponse;

import ir.ArkByte.hamyar.payment.service.PatientTransactionHistoryService;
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

@Tag(name = "Payments & Mock Gateway", description = "Patient payment initiation, simulated gateway callbacks, payment status, and payment administration. All monetary amounts are Toman (IRT).")
@RestController
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final RefundQueryService refundQueryService;
    private final PatientTransactionHistoryService transactionHistoryService;

    public PaymentController(PaymentService paymentService, RefundQueryService refundQueryService,
                             PatientTransactionHistoryService transactionHistoryService) {
        this.paymentService = paymentService;
        this.refundQueryService = refundQueryService;
        this.transactionHistoryService = transactionHistoryService;
    }

    @Operation(operationId = "initiatePayment", tags = {"Payments & Mock Gateway"}, summary = "Initiate a wallet top-up payment",
            description = "PATIENT only. Creates a PENDING WALLET_TOP_UP payment and returns a simulated Mock Gateway URL. Amount is Toman (IRT). No card number, CVV, OTP, or banking credentials are requested. The wallet is credited only after a verified successful callback.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Payment initiated."),
            @ApiResponse(responseCode = "422", description = "Invalid Toman amount."),
            @ApiResponse(responseCode = "503", description = "The simulated gateway could not initialize the payment (`SRV-002`).")
    })
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
    @PostMapping("/initiate")
    @PreAuthorize("hasRole('PATIENT')")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentInitiateResponse initiate(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @Valid @RequestBody PaymentInitiateRequest request) {
        return paymentService.initiate(principal.id(), request.amount(), request.description());
    }

    @Operation(operationId = "initiateAppointmentPayment", summary = "Initiate an appointment payment",
            description = "PATIENT only and only for the authenticated patient's appointment. Creates a separate APPOINTMENT payment using the immutable booking-time price snapshot; this endpoint has no request body and the client cannot set the amount or commission. Requires an active commission policy. A verified successful callback records internal doctor/platform allocations; no patient wallet credit, real transfer, or settlement occurs.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Appointment payment initiated."),
            @ApiResponse(responseCode = "403", description = "Requires ROLE_PATIENT and appointment ownership."),
            @ApiResponse(responseCode = "404", description = "Appointment does not exist or is not owned by the patient."),
            @ApiResponse(responseCode = "409", description = "A pending or approved appointment payment already exists."),
            @ApiResponse(responseCode = "422", description = "The appointment has no valid booking-time price or no active commission policy is configured."),
            @ApiResponse(responseCode = "503", description = "The simulated gateway could not initialize the payment (`SRV-002`).")
    })
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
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
            description = "PATIENT only and appointment owner only. No request body is accepted: amount and commission come from the immutable booking-time snapshot and active policy. The wallet debit and doctor/platform allocation are atomic internal accounting entries; the Mock Gateway is not called.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment approved from the patient wallet and internal allocation recorded."),
            @ApiResponse(responseCode = "404", description = "Appointment does not exist or is not owned by the patient."),
            @ApiResponse(responseCode = "409", description = "Appointment is ineligible or already has a payment attempt."),
            @ApiResponse(responseCode = "422", description = "Invalid booking-time price, missing active commission policy, or insufficient wallet balance.")
    })
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
    @PostMapping("/appointments/{appointmentId}/wallet")
    @PreAuthorize("hasRole('PATIENT')")
    public PaymentResponse payAppointmentFromWallet(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Appointment owned by the authenticated patient.")
            @PathVariable @Positive Long appointmentId) {
        return paymentService.payAppointmentFromWallet(principal.id(), appointmentId);
    }

    @Operation(operationId = "paymentGatewayCallback", tags = {"Payments & Mock Gateway"}, summary = "Receive a simulated gateway callback",
            description = "Public GET callback used by the Mock Gateway redirect; no JWT or CSRF token is required. The server validates the unpredictable authority using the gateway adapter; the success parameter alone is never trusted. The acknowledgement is not proof of payment success—fetch the payment with GET /payments/{id}. It returns no payment details.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Generic callback acknowledgement; unknown and invalid references are indistinguishable."),
            @ApiResponse(responseCode = "503", description = "The simulated gateway could not verify the callback (`SRV-002`).")
    })
    @GetMapping("/callback")
    public PaymentCallbackResponse callback(
            @Parameter(description = "Payment id supplied in the gateway redirect.", example = "501")
            @RequestParam @Positive Long paymentId,
            @Parameter(description = "Simulated gateway outcome; not trusted without the authority.", example = "true", schema = @io.swagger.v3.oas.annotations.media.Schema(allowableValues = {"true", "false"}))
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

    @Operation(operationId = "manuallyApprovePayment", tags = {"Payments & Mock Gateway"}, summary = "Manual payment approval (unavailable for current purposes)",
            description = "ADMIN-only route retained for compatibility. It currently cannot approve either supported purpose: WALLET_TOP_UP and APPOINTMENT both require successful Mock Gateway verification. Every existing payment therefore receives HTTP 409 (`BIZ-004`) from this operation; this is not a supported frontend payment workflow.")
    @ApiResponses({
            @ApiResponse(responseCode = "409", description = "Both supported purposes (`WALLET_TOP_UP` and `APPOINTMENT`) are not manually approvable; gateway verification is required (`BIZ-004`)."),
            @ApiResponse(responseCode = "403", description = "Requires ROLE_ADMIN.")
    })
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public PaymentResponse approve(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @Parameter(description = "Payment id.", example = "501")
                                   @PathVariable @Positive Long id) {
        return paymentService.approveManually(id, principal.id());
    }

    @Operation(operationId = "manuallyRejectPayment", tags = {"Payments & Mock Gateway"}, summary = "Reject a pending payment",
            description = "ADMIN only. Rejects a pending payment once; provide a non-blank reason of at most 500 characters. Rejection does not approve a payment or trigger a transfer.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rejected payment."),
            @ApiResponse(responseCode = "403", description = "Requires ROLE_ADMIN."),
            @ApiResponse(responseCode = "409", description = "Payment is not pending.")
    })
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public PaymentResponse reject(@AuthenticationPrincipal HamyarPrincipal principal,
                                  @Parameter(description = "Payment id.", example = "501")
                                  @PathVariable @Positive Long id,
                                  @Valid @RequestBody PaymentRejectRequest request) {
        return paymentService.rejectManually(id, principal.id(), request.reason());
    }

    @Operation(operationId = "listPatientFinancialTransactions", tags = {"Payments & Mock Gateway"}, summary = "List patient appointment payments and cancellation refunds",
            description = "PATIENT only. Returns the authenticated patient's appointment payments and appointment cancellation refunds, newest first, derived from existing payment, cancellation and refund records. Each refund shows its actual amount, destination (WALLET or GATEWAY), status (PENDING, PROCESSING, SUCCEEDED, FAILED, EXHAUSTED) and separate cancellation penalty. A refund request is not shown as completed until its status is SUCCEEDED. No duplicate financial records are created.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "A page of the patient's appointment payment and refund history."))
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
    @GetMapping("/me/transactions")
    @PreAuthorize("hasRole('PATIENT')")
    public PageResponse<PatientFinancialTransactionResponse> myTransactions(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return transactionHistoryService.history(principal.id(), pageable);
    }

    @Operation(operationId = "listCurrentUserPayments", tags = {"Payments & Mock Gateway"}, summary = "List current user's payments",
            description = "Returns only payments owned by the authenticated caller, newest first. Amounts are Toman (IRT).")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "A page of the caller's payments."))
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<PaymentResponse> listMine(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return paymentService.getUserPayments(principal.id(), pageable);
    }

    @Operation(operationId = "listPaymentRefunds", tags = {"Refunds & Cancellations"}, summary = "List patient-safe refunds for a payment",
            description = "PATIENT may view only refunds for their own payment; ADMIN may view any payment's refund history. Provider responses and internal failure details are never exposed. Results are paginated and a successful status in the Mock environment is simulated, not a bank settlement.")
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
    @GetMapping("/{id}/refunds")
    @PreAuthorize("hasAnyRole('PATIENT', 'ADMIN')")
    public PageResponse<PatientRefundResponse> refunds(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @PathVariable @Positive Long id,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return refundQueryService.forPayment(id, principal.id(), principal.role(), pageable);
    }

    @Operation(operationId = "getPayment", tags = {"Payments & Mock Gateway"}, summary = "Get payment details",
            description = "Only the payment owner or an administrator can view details. Amounts are Toman (IRT).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment details."),
            @ApiResponse(responseCode = "404", description = "Payment does not exist or is not visible to the caller.")
    })
    @io.swagger.v3.oas.annotations.security.SecurityRequirements({
            @SecurityRequirement(name = "bearerAuth"),
            @SecurityRequirement(name = "cookieAuth")
    })
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public PaymentResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                               @Parameter(description = "Payment id.", example = "501")
                               @PathVariable @Positive Long id) {
        return paymentService.getPayment(id, principal.id(), principal.role() == RoleName.ADMIN);
    }
}
