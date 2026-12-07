package ir.ArkByte.hamyar.reminder.api;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderFilterParams;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderOccurrenceResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderLeadTimeRequest;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Reminders of the caller's appointments.
 *
 * <p>Reminders are not created, re-timed or deleted through the API: the booking flow creates one
 * per appointment at {@code startAt - offset}, re-times it whenever the appointment moves and
 * cancels it with the appointment. The user only reads them, marks one as done, switches its
 * notification off ({@code DISMISSED}, {@code active = false}) or stores its own settings — the
 * on/off switch and the offset as hours + minutes. Delivery always goes through the notification
 * service, never directly from here.</p>
 */
@Tag(name = "Reminders", description = "Appointment reminders: one row per appointment, created "
        + "automatically, delivered through the notification service.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/reminders")
public class ReminderController {

    private final ReminderService reminderService;

    public ReminderController(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    /** 2.2.2 - the caller's reminders; the {@code DISMISSED} state is a normal filter value. */
    @Operation(operationId = "listReminders", summary = "List the own reminders",
            description = """
                    The caller's appointment reminders with optional `status`, `type` and
                    `from`/`to` filters on the reminder time. Every reminder is attached to an
                    appointment and carries the appointment start, its effective lead time
                    (`leadTimeMinutes`) and whether that value is the user's own
                    (`leadTimeCustomized`).

                    Any authenticated role. An inverted `from`/`to` window is a client error, not
                    an empty page.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "One page of the matching reminders."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` `from` is after `to`.")
    })
    @GetMapping
    public PageResponse<ReminderResponse> list(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @ModelAttribute ReminderFilterParams params,
            @PageableDefault(size = 20, sort = "remindAt") Pageable pageable) {
        return reminderService.list(principal.id(), params, pageable);
    }

    /** 2.2.3 - today's occurrences for the home page. */
    @Operation(operationId = "listTodayReminders", summary = "Read today's reminders",
            description = """
                    The occurrences of today in the configured zone (`Asia/Tehran`): every reminder
                    whose time falls inside the local day, with its time and whether it is overdue.

                    Any authenticated role.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "Today's reminder occurrences; an empty array on a free day."))
    @GetMapping("/today")
    public List<ReminderOccurrenceResponse> today(@AuthenticationPrincipal HamyarPrincipal principal) {
        return reminderService.today(principal.id());
    }

    /** 2.2.4 - one own reminder. */
    @Operation(operationId = "getReminder", summary = "Read one reminder",
            description = "Returns one reminder of the caller. Any authenticated role; a reminder "
                    + "of another account is reported as not found.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The reminder."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such reminder belongs "
                    + "to the caller.")
    })
    @GetMapping("/{id}")
    public ReminderResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                @Parameter(description = "Reminder id.", example = "11")
                                @PathVariable Long id) {
        return reminderService.get(principal.id(), id);
    }

    /** 2.2.6 - complete the reminder. */
    @Operation(operationId = "completeReminder", summary = "Mark a reminder as done",
            description = """
                    Sets the reminder to `COMPLETED` with the completion instant and records a
                    `DONE` action. A reminder is a single occurrence, so completing it ends it: no
                    follow-up occurrence is created and a later booking change does not re-arm it.

                    Any authenticated role; only the owner can complete it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The completed reminder."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such reminder belongs "
                    + "to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the reminder is in a "
                    + "state that cannot be completed.")
    })
    @PatchMapping("/{id}/complete")
    public ReminderResponse complete(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @Parameter(description = "Reminder id.", example = "11")
                                     @PathVariable Long id) {
        return reminderService.complete(principal.id(), id);
    }

    /** 2.2.8 - dismiss the pre-appointment notification. */
    @Operation(operationId = "dismissReminder", summary = "Dismiss a reminder",
            description = """
                    Switches the pre-appointment notification off: the reminder becomes
                    `DISMISSED` and no reminder message is sent for it. Only a `CONFIRMED` reminder
                    can be dismissed. Nothing else is affected: the "booked", "cancelled" and
                    "rescheduled" messages keep going out. Choosing a new lead time through
                    `PATCH /reminders/{id}/lead-time` brings the reminder back to `CONFIRMED`.

                    Any authenticated role; only the owner can dismiss it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The dismissed reminder."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such reminder belongs "
                    + "to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the reminder is in a "
                    + "state that cannot be dismissed.")
    })
    @PatchMapping("/{id}/dismiss")
    public ReminderResponse dismiss(@AuthenticationPrincipal HamyarPrincipal principal,
                                    @Parameter(description = "Reminder id.", example = "11")
                                    @PathVariable Long id) {
        return reminderService.dismiss(principal.id(), id);
    }

    /** 2.2.10 - the reminder's switch and offset; the only user edit of a reminder. */
    @Operation(operationId = "setReminderLeadTime", summary = "Update the reminder's settings",
            description = """
                    Stores the reminder's on/off switch and its offset before the appointment, given
                    as independent hours and minutes (for example 1 hour and 20 minutes), and moves
                    the notification to
                    `appointmentStartAt - (hours * 60 + minutes)`. The offset becomes this
                    reminder's own value, so a later change of the account preference leaves it
                    alone. The sent marker is cleared, so the notification goes out again at the new
                    time (exactly once).

                    `hours` is 0…24 and `minutes` is 0…59; their total must stay inside the account
                    preference range (5…1440). With `active = false` the reminder keeps its settings
                    but no message is sent and its state becomes `DISMISSED`; with `active = true` it
                    returns to `CONFIRMED`. The request is rejected with `422 BIZ-010` when an active
                    reminder's computed time is already in the past, or when the appointment has
                    started or been cancelled. A `CANCELLED` or `COMPLETED` reminder answers
                    `409 BIZ-004`.

                    Any authenticated role; only the owner can change it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated reminder."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such reminder belongs "
                    + "to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the reminder is cancelled "
                    + "or completed."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` `hours`/`minutes` or their "
                    + "total is outside the range, or `BIZ-010` the new time is in the past / the "
                    + "appointment is over.")
    })
    @PatchMapping("/{id}/lead-time")
    public ReminderResponse setLeadTime(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @Parameter(description = "Reminder id.", example = "11")
                                        @PathVariable Long id,
                                        @Valid @RequestBody UpdateReminderLeadTimeRequest request) {
        return reminderService.setLeadTime(principal.id(), id, request);
    }
}
