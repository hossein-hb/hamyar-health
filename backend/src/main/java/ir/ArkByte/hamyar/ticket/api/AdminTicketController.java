package ir.ArkByte.hamyar.ticket.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketMessageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketStatsResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.ReplyTicketRequest;
import ir.ArkByte.hamyar.ticket.api.dto.UpdateTicketPriorityRequest;
import ir.ArkByte.hamyar.ticket.api.dto.UpdateTicketStatusRequest;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketPriority;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.service.AdminTicketService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Administrator review and handling of support tickets. */
@Tag(name = "Admin Tickets", description = "Administrator review, assignment, status changes and replies for support tickets.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/admin/tickets")
@PreAuthorize("hasRole('ADMIN')")
public class AdminTicketController {

    private final AdminTicketService adminTicketService;

    public AdminTicketController(AdminTicketService adminTicketService) {
        this.adminTicketService = adminTicketService;
    }

    @Operation(operationId = "listAdminTickets", summary = "List support tickets for administrators",
            description = """
                    ADMIN only. Paginated list with optional filters for status, category, issue type,
                    requester role (PATIENT or DOCTOR), priority, assignedToMe, unassigned and a text
                    query on subject or numeric ticket id. Default order is newest first; `sort`
                    accepts newest or oldest.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "One page of tickets."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` invalid filter combination or sort value.")
    })
    @GetMapping
    public PageResponse<AdminTicketSummaryResponse> list(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Optional status filter.", example = "OPEN")
            @RequestParam(required = false) TicketStatus status,
            @Parameter(description = "Optional category filter.", example = "WALLET_TRANSACTION")
            @RequestParam(required = false) TicketCategory category,
            @Parameter(description = "Optional issue type filter.", example = "FAILED_WITHDRAWAL")
            @RequestParam(required = false) TicketIssueType issueType,
            @Parameter(description = "Optional requester role filter: PATIENT or DOCTOR.", example = "PATIENT")
            @RequestParam(required = false) RoleName userRole,
            @Parameter(description = "Optional priority filter.", example = "HIGH")
            @RequestParam(required = false) TicketPriority priority,
            @Parameter(description = "Only tickets assigned to the caller.", example = "true")
            @RequestParam(required = false) Boolean assignedToMe,
            @Parameter(description = "Only tickets with no assignee.", example = "false")
            @RequestParam(required = false) Boolean unassigned,
            @Parameter(description = "Search on subject or numeric ticket id.", example = "برداشت")
            @RequestParam(required = false) String q,
            @Parameter(description = "Sort order: newest or oldest.", example = "newest")
            @RequestParam(defaultValue = "newest") String sort,
            @Parameter(description = "Zero-based page index.", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, 1 to 100.", example = "20")
            @RequestParam(defaultValue = "20") int size) {
        return adminTicketService.list(principal.id(), status, category, issueType, userRole,
                priority, assignedToMe, unassigned, q, sort, page, size);
    }

    @Operation(operationId = "getAdminTicketStats", summary = "Ticket counts for administrators",
            description = "ADMIN only. Counts of all tickets by status and tickets without an assignee.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Ticket counts."))
    @GetMapping("/stats")
    public AdminTicketStatsResponse stats() {
        return adminTicketService.stats();
    }

    @Operation(operationId = "getAdminTicket", summary = "Read one ticket as administrator",
            description = "ADMIN only. Full ticket view with requester contact, linked resource summaries and all messages with sender identity.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The ticket detail."),
            @ApiResponse(responseCode = "404", description = "`RES-001` ticket not found.")
    })
    @GetMapping("/{id}")
    public AdminTicketDetailResponse detail(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @PathVariable Long id) {
        return adminTicketService.detail(principal.id(), id);
    }

    @Operation(operationId = "updateAdminTicketStatus", summary = "Change ticket status",
            description = """
                    ADMIN only. Allowed transitions: OPEN to IN_REVIEW or REJECTED, IN_REVIEW to
                    RESOLVED or REJECTED. Any other transition or any change on a closed ticket is
                    409 BIZ-004. `note` is required for RESOLVED and REJECTED and is stored as an
                    administrator message; for IN_REVIEW it is optional. The requester is notified.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated ticket detail."),
            @ApiResponse(responseCode = "404", description = "`RES-001` ticket not found."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` transition not allowed."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` invalid status or missing note.")
    })
    @PatchMapping("/{id}/status")
    public AdminTicketDetailResponse updateStatus(@AuthenticationPrincipal HamyarPrincipal principal,
                                                  @PathVariable Long id,
                                                  @Valid @RequestBody UpdateTicketStatusRequest request) {
        return adminTicketService.updateStatus(principal.id(), id, request);
    }

    @Operation(operationId = "updateAdminTicketPriority", summary = "Change ticket priority",
            description = "ADMIN only. Allowed on OPEN or IN_REVIEW tickets; a closed ticket is 409 BIZ-004. Send null to clear the priority.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated ticket detail."),
            @ApiResponse(responseCode = "404", description = "`RES-001` ticket not found."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` closed ticket.")
    })
    @PatchMapping("/{id}/priority")
    public AdminTicketDetailResponse updatePriority(@AuthenticationPrincipal HamyarPrincipal principal,
                                                    @PathVariable Long id,
                                                    @RequestBody UpdateTicketPriorityRequest request) {
        return adminTicketService.updatePriority(principal.id(), id, request);
    }

    @Operation(operationId = "replyAdminTicket", summary = "Reply to a ticket as administrator",
            description = """
                    ADMIN only. Allowed only on OPEN or IN_REVIEW tickets; a closed ticket is 409
                    BIZ-004. An OPEN ticket becomes IN_REVIEW and the current administrator becomes
                    the assignee; replying to a ticket assigned to another administrator transfers
                    it to the caller. The requester is notified.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The created administrator message."),
            @ApiResponse(responseCode = "404", description = "`RES-001` ticket not found."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` ticket is closed."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` invalid message.")
    })
    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminTicketMessageResponse reply(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @PathVariable Long id,
                                            @Valid @RequestBody ReplyTicketRequest request) {
        return adminTicketService.reply(principal.id(), id, request);
    }
}
