package ir.ArkByte.hamyar.payment.api;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.AdminRefundRequestDetailResponse;
import ir.ArkByte.hamyar.payment.api.dto.AdminRefundRequestResponse;
import ir.ArkByte.hamyar.payment.api.dto.ManualRefundCompletionRequest;
import ir.ArkByte.hamyar.payment.api.dto.RefundDecisionRequest;
import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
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
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Authorized admin review and execution endpoints for patient refund requests. */
@Tag(name = "Admin Refund Requests", description = "Administrator review, approval, rejection and manual refund confirmation.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/admin/refund-requests")
@PreAuthorize("hasRole('ADMIN')")
public class AdminRefundRequestController {

    private final RefundRequestService refundRequestService;

    public AdminRefundRequestController(RefundRequestService refundRequestService) {
        this.refundRequestService = refundRequestService;
    }

    @Operation(operationId = "listAdminRefundRequests", summary = "List refund requests for review",
            description = "ADMIN only. Newest first; optional status filter. Each row includes the original payment, appointment, refund execution state and requester information. Provider failure details are kept in the admin view for diagnosis.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "A page of refund requests."))
    @GetMapping
    public PageResponse<AdminRefundRequestResponse> list(
            @Parameter(description = "Optional refund request status filter.")
            @RequestParam(required = false) RefundRequestStatus status,
            @PageableDefault(size = 20) Pageable pageable) {
        return refundRequestService.listAdmin(status, pageable);
    }

    @Operation(operationId = "getAdminRefundRequest", summary = "Get refund request details and audit history",
            description = "ADMIN only. Returns the full review context and the append-only list of every status transition with actor, reason, metadata and timestamp.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refund request details and events."),
            @ApiResponse(responseCode = "404", description = "Refund request not found.")
    })
    @GetMapping("/{id}")
    public AdminRefundRequestDetailResponse get(
            @Parameter(description = "Refund request id.") @PathVariable @Positive Long id) {
        return refundRequestService.detailAdmin(id);
    }

    @Operation(operationId = "approveRefundRequest", summary = "Approve a pending refund request",
            description = "ADMIN only. Revalidates the refundable amount under payment lock and accepts only PENDING_REVIEW. Wallet-funded payments are refunded synchronously to the internal wallet; supported automated gateways create a SIMULATED outbox refund and stay non-successful until provider confirmation; unsupported providers enter MANUAL_PROCESSING with no false success.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Approved refund request with its execution state."),
            @ApiResponse(responseCode = "404", description = "Refund request not found."),
            @ApiResponse(responseCode = "409", description = "Already reviewed or payment no longer refundable."),
            @ApiResponse(responseCode = "422", description = "Invalid decision reason or amount limit.")
    })
    @PostMapping("/{id}/approve")
    public AdminRefundRequestResponse approve(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Refund request id.") @PathVariable @Positive Long id,
            @Valid @RequestBody RefundDecisionRequest request) {
        return refundRequestService.approve(principal.id(), id, request.reason());
    }

    @Operation(operationId = "rejectRefundRequest", summary = "Reject a pending refund request",
            description = "ADMIN only. Accepts only PENDING_REVIEW, records the reviewer, reason and timestamp, and does not change any payment or ledger balance.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rejected refund request."),
            @ApiResponse(responseCode = "404", description = "Refund request not found."),
            @ApiResponse(responseCode = "409", description = "Already reviewed."),
            @ApiResponse(responseCode = "422", description = "Invalid decision reason.")
    })
    @PostMapping("/{id}/reject")
    public AdminRefundRequestResponse reject(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Refund request id.") @PathVariable @Positive Long id,
            @Valid @RequestBody RefundDecisionRequest request) {
        return refundRequestService.reject(principal.id(), id, request.reason());
    }

    @Operation(operationId = "completeManualRefundRequest", summary = "Confirm an offline manual refund",
            description = "ADMIN only. Accepts only MANUAL_PROCESSING requests, requires an explicit provider/bank reference for the offline refund, then finalizes the reserved payment amount, refund transaction, proportional ledgers and request status. Never use this endpoint without a real manual refund.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Manually confirmed refund request."),
            @ApiResponse(responseCode = "404", description = "Refund request not found."),
            @ApiResponse(responseCode = "409", description = "Request is not awaiting manual processing."),
            @ApiResponse(responseCode = "422", description = "Missing or invalid reference.")
    })
    @PostMapping("/{id}/complete-manual")
    public AdminRefundRequestResponse completeManual(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Refund request id.") @PathVariable @Positive Long id,
            @Valid @RequestBody ManualRefundCompletionRequest request) {
        return refundRequestService.completeManual(principal.id(), id, request.reference(),
                request.note());
    }
}
