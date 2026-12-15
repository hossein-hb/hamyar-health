package ir.ArkByte.hamyar.ticket.api;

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

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.CreateTicketRequest;
import ir.ArkByte.hamyar.ticket.api.dto.TicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketMetaResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** User-side support tickets of patients and doctors. Admin ticket handling comes later. */
@Tag(name = "Tickets", description = "Support tickets opened by a patient or a doctor, and their replies.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/tickets")
@PreAuthorize("hasAnyRole('PATIENT','DOCTOR')")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @Operation(operationId = "createTicket", summary = "Open a support ticket",
            description = """
                    PATIENT or DOCTOR. The issue type must match the category and the caller role,
                    and the optional wallet transaction (patient) or doctor financial transaction
                    (doctor) or required appointment must belong to the caller. The new ticket starts OPEN; another OPEN or IN_REVIEW ticket of the
                    same caller for the same transaction or appointment is 409 BIZ-004.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The created ticket."),
            @ApiResponse(responseCode = "400", description = "`VAL-001` malformed request body."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` invalid field or incompatible reference."),
            @ApiResponse(responseCode = "404", description = "`RES-001` referenced transaction or appointment not found for the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` duplicate active ticket for the same resource.")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDetailResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @Valid @RequestBody CreateTicketRequest request) {
        return ticketService.create(principal.id(), principal.role(), request);
    }

    @Operation(operationId = "listTickets", summary = "List the caller's own tickets",
            description = """
                    PATIENT or DOCTOR. Newest first, optionally filtered by status and category.
                    Only the caller's own tickets are returned.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200", description = "One page of tickets."))
    @GetMapping
    public PageResponse<TicketSummaryResponse> list(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Optional status filter.", example = "OPEN")
            @RequestParam(required = false) TicketStatus status,
            @Parameter(description = "Optional category filter.", example = "WALLET_TRANSACTION")
            @RequestParam(required = false) TicketCategory category,
            @Parameter(description = "Zero-based page index.", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size, 1 to 100.", example = "20")
            @RequestParam(defaultValue = "20") int size) {
        return ticketService.list(principal.id(), status, category, page, size);
    }

    @Operation(operationId = "getTicketMeta", summary = "List allowed categories and issue types",
            description = "PATIENT or DOCTOR. Labels are Persian and only the issue types allowed for the caller role are included.")
    @ApiResponses(@ApiResponse(responseCode = "200", description = "Categories and their issue types."))
    @GetMapping("/meta")
    public TicketMetaResponse meta(@AuthenticationPrincipal HamyarPrincipal principal) {
        return ticketService.meta(principal.role());
    }

    @Operation(operationId = "getTicket", summary = "Read one ticket of the caller",
            description = """
                    PATIENT or DOCTOR. Returns the ticket, summary of the linked transaction or
                    appointment and all admin replies. A ticket of another account is reported as
                    not found.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The ticket detail."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such ticket belongs to the caller.")
    })
    @GetMapping("/{id}")
    public TicketDetailResponse detail(@AuthenticationPrincipal HamyarPrincipal principal,
                                       @PathVariable Long id) {
        return ticketService.detail(principal.id(), id);
    }
}
