package ir.ArkByte.hamyar.reminder.api;

import java.time.LocalDate;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.reminder.api.dto.ScheduleResponse;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** The "My Schedule" home view (Sprint 2: 2.3.1). */
@Tag(name = "Schedule", description = "The combined daily view of the home page.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/schedule")
public class ScheduleController {

    private final ReminderService reminderService;

    public ScheduleController(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    /** 2.3.1 (S2) - one local day of reminders and non-cancelled appointments. */
    @Operation(operationId = "getSchedule", summary = "Read one day of the schedule",
            description = """
                    The home page of the product: the caller's reminders due on the requested local
                    day plus the day's appointments that are not cancelled. Days are calendar days
                    in the configured zone (`Asia/Tehran`), not 24-hour windows from the request.

                    Any authenticated role. Without `date` the current day is used.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "The day, its reminder occurrences and its appointments."))
    @GetMapping
    public ScheduleResponse schedule(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Local day to show (`YYYY-MM-DD`); today when omitted.",
                    example = "2026-11-09")
            @RequestParam(required = false) LocalDate date) {
        return reminderService.schedule(principal.id(), date);
    }
}
