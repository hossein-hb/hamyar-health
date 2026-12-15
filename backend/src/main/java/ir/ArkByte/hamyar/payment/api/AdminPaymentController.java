package ir.ArkByte.hamyar.payment.api;


import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentLogResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentResponse;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.service.PaymentService;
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

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Payments & Mock Gateway", description = "Administrator payment records and event logs. Monetary values are Toman (IRT).")
@io.swagger.v3.oas.annotations.security.SecurityRequirements({
        @SecurityRequirement(name = "bearerAuth"),
        @SecurityRequirement(name = "cookieAuth")
})
@RestController
@RequestMapping("/admin/payments")
@PreAuthorize("hasRole('ADMIN')")
public class AdminPaymentController {

    private final PaymentService paymentService;

    public AdminPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Operation(operationId = "listPaymentsForAdmin", summary = "List payments for administrators",
            description = "ADMIN only. Optionally filter by one `PaymentStatus`; results use the shared page envelope and default to newest first. Payment and financial amounts are Toman (IRT).")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "A page of payments."))
    @GetMapping
    public PageResponse<PaymentResponse> list(
            @Parameter(description = "Optional status filter.") @RequestParam(required = false) PaymentStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return paymentService.getAdminPayments(status, pageable);
    }

    @Operation(operationId = "listPaymentLogs", summary = "List payment event logs",
            description = "ADMIN only. Returns paginated payment events oldest first. Internal event metadata is for administrative diagnosis and is not a patient-facing payment contract.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "A page of payment log events."),
            @ApiResponse(responseCode = "404", description = "Payment does not exist.")
    })
    @GetMapping("/{id}/logs")
    public PageResponse<PaymentLogResponse> logs(
            @Parameter(description = "Payment id.", example = "501") @PathVariable Long id,
            @PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return paymentService.getPaymentLogs(id, pageable);
    }
}
