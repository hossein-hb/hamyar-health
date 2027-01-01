package ir.ArkByte.hamyar.payment.api;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.PatientRefundRequestResponse;
import ir.ArkByte.hamyar.payment.api.dto.RefundRequestCreateRequest;
import ir.ArkByte.hamyar.payment.service.RefundRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.data.domain.Pageable;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Patient-facing refund request registration and status history. */
@Tag(name = "Refund Requests", description = "Patient refund request workflow for successful appointment payments.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/payments")
@PreAuthorize("hasRole('PATIENT')")
public class RefundRequestController {

    private final RefundRequestService refundRequestService;

    public RefundRequestController(RefundRequestService refundRequestService) {
        this.refundRequestService = refundRequestService;
    }

    @Operation(operationId = "createRefundRequest", summary = "Register a refund request for an owned payment",
            description = "PATIENT only and payment owner only. Requires a non-blank Idempotency-Key header (1-80 chars). The server ignores client ownership claims, validates the requested amount against the collected payment minus prior or reserved refunds, and creates a PENDING_REVIEW request. No refund is executed at this step.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Refund request registered or idempotent replay returned."),
            @ApiResponse(responseCode = "404", description = "Payment not found or not owned by the patient."),
            @ApiResponse(responseCode = "409", description = "Open duplicate request or idempotency key conflict."),
            @ApiResponse(responseCode = "422", description = "Ineligible payment, invalid amount or missing Idempotency-Key.")
    })
    @PostMapping("/{paymentId}/refund-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public PatientRefundRequestResponse create(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Original appointment payment id.", example = "501")
            @PathVariable @Positive Long paymentId,
            @Parameter(description = "Client-generated unique key for safe retries.", example = "refund-123e4567")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RefundRequestCreateRequest request) {
        return refundRequestService.create(principal.id(), paymentId, request.amount(),
                request.reason(), idempotencyKey);
    }

    @Operation(operationId = "listMyRefundRequests", summary = "List the patient's refund requests",
            description = "PATIENT only. Returns the authenticated patient's own refund requests, newest first, with clear status and feedback. Optional paymentId filters to one original payment.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "A page of the patient's refund requests."))
    @GetMapping("/me/refund-requests")
    public PageResponse<PatientRefundRequestResponse> listMine(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Optional original payment id filter.")
            @RequestParam(required = false) @Positive Long paymentId,
            @PageableDefault(size = 20) Pageable pageable) {
        return refundRequestService.listPatient(principal.id(), paymentId, pageable);
    }
}
