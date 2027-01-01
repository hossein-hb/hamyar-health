package ir.ArkByte.hamyar.payment.api;

import java.time.Instant;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.AdminTransactionResponse;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.service.AdminTransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Administrator read-only transaction list with server-side filters, search and pagination. */
@Tag(name = "Admin Transactions", description = "Administrator transaction list over existing payment records.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/admin/transactions")
@PreAuthorize("hasRole('ADMIN')")
public class AdminTransactionController {

    private final AdminTransactionService adminTransactionService;

    public AdminTransactionController(AdminTransactionService adminTransactionService) {
        this.adminTransactionService = adminTransactionService;
    }

    @Operation(operationId = "listAdminTransactions", summary = "List financial transactions for administrators",
            description = """
                    ADMIN only. Paginated list of existing financial transactions with optional filters by
                    type (`PaymentPurpose`), status, creation window, related user, doctor or appointment,
                    plus text search over gateway reference, description, gateway, user/doctor name or email
                    and numeric ids. Default order is newest first (`createdAt` descending, then `id`).
                    Amounts are Toman (IRT). Read-only: no payment state is changed.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "One page of matching transactions."))
    @GetMapping
    public PageResponse<AdminTransactionResponse> list(
            @Parameter(description = "Transaction type filter.", example = "APPOINTMENT")
            @RequestParam(required = false) PaymentPurpose purpose,
            @Parameter(description = "Transaction lifecycle status filter.", example = "APPROVED")
            @RequestParam(required = false) PaymentStatus status,
            @Parameter(description = "Only transactions created at or after this instant (ISO-8601).",
                    example = "2026-12-01T00:00:00Z")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(description = "Only transactions created before this instant (ISO-8601).",
                    example = "2027-01-01T00:00:00Z")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @Parameter(description = "Only transactions of this user.", example = "41")
            @RequestParam(required = false) Long userId,
            @Parameter(description = "Only transactions related to this doctor.", example = "12")
            @RequestParam(required = false) Long doctorId,
            @Parameter(description = "Only transactions related to this appointment.", example = "501")
            @RequestParam(required = false) Long appointmentId,
            @Parameter(description = "Search term for reference, description, names, email or ids.",
                    example = "REF-1001")
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = {"createdAt", "id"},
                    direction = Sort.Direction.DESC) Pageable pageable) {
        return adminTransactionService.list(purpose, status, from, to, userId, doctorId,
                appointmentId, q, pageable);
    }
}
