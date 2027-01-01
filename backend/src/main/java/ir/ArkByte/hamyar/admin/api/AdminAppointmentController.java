package ir.ArkByte.hamyar.admin.api;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.admin.service.AdminAppointmentService;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Administrator appointment list. */
@Tag(name = "Admin Appointments", description = "Administrator list of all appointments.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/admin/appointments")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAppointmentController {

    private final AdminAppointmentService adminAppointmentService;

    public AdminAppointmentController(AdminAppointmentService adminAppointmentService) {
        this.adminAppointmentService = adminAppointmentService;
    }

    @Operation(operationId = "listAdminAppointments", summary = "List appointments for administrators",
            description = """
                    ADMIN only. Paginated list of all appointments with the patient summary included.
                    Default order is newest reservation first (`createdAt` descending, then `id`
                    descending). The read has no side effects: due `PENDING_PAYMENT` holds are not
                    expired here.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "One page of matching appointments."))
    @GetMapping
    public PageResponse<AppointmentSummaryResponse> list(
            @Parameter(description = "Repeatable lifecycle filter.", example = "CONFIRMED")
            @RequestParam(required = false) List<AppointmentStatus> status,
            @Parameter(description = "Only appointments starting at or after this instant "
                    + "(ISO-8601).", example = "2026-11-09T00:00:00Z")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(description = "Only appointments starting before this instant (ISO-8601).",
                    example = "2026-12-09T00:00:00Z")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @Parameter(description = "Only appointments of this patient.",
                    example = "41")
            @RequestParam(required = false) Long patientId,
            @Parameter(description = "Only appointments of this doctor.",
                    example = "12")
            @RequestParam(required = false) Long doctorId,
            @PageableDefault(size = 20, sort = {"createdAt", "id"},
                    direction = Sort.Direction.DESC) Pageable pageable) {
        return adminAppointmentService.list(status, from, to, patientId, doctorId, pageable);
    }

    @Operation(operationId = "getAdminAppointment", summary = "Read one appointment as administrator",
            description = """
                    ADMIN only. Full appointment detail with the patient block, the reminder ids
                    and the safe payment summary. The read has no side effects: due
                    `PENDING_PAYMENT` holds are not expired here.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The appointment detail."),
            @ApiResponse(responseCode = "404", description = "`RES-001` appointment not found.")
    })
    @GetMapping("/{id}")
    public AppointmentResponse detail(@PathVariable Long id) {
        return adminAppointmentService.detail(id);
    }
}
