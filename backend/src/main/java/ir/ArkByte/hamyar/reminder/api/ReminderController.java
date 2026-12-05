package ir.ArkByte.hamyar.reminder.api;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.reminder.api.dto.CreateReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderFilterParams;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderOccurrenceResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.api.dto.SnoozeReminderRequest;
import ir.ArkByte.hamyar.reminder.api.dto.UpdateReminderRequest;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Reminders (Sprint 2: 2.2.1-2.2.9).
 *
 * <p>A reminder is one row with one occurrence in {@code remindAt}; the product knows only two
 * kinds, an appointment reminder and a preparation reminder for a visit or a test. Delivery always
 * goes through the notification service, never directly from here.</p>
 */
@Tag(name = "Reminders", description = "Appointment and preparation reminders: one row, one "
        + "occurrence, delivered through the notification service.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/reminders")
public class ReminderController {

    private final ReminderService reminderService;

    public ReminderController(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    /** 2.2.1 (S2) - create a confirmed reminder. */
    @Operation(operationId = "createReminder", summary = "Create a reminder",
            description = """
                    Creates a `CONFIRMED` reminder owned by the caller with `source = USER`.
                    `remindAt` must be in the future. A reminder always serves a medical
                    appointment: the two types are `APPOINTMENT` (the visit itself) and
                    `PREPARATION` (what to do before the visit or the test). The user sets the
                    time; the default lead time is 60 minutes before the appointment.

                    Any authenticated role.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The created reminder."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the caller's account no "
                    + "longer exists."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` `remindAt` is in the "
                    + "past.")
    })
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @Valid @RequestBody CreateReminderRequest request) {
        return reminderService.create(principal.id(), request);
    }

    /** 2.2.2 (S2) - own reminders; drafts and rejected rows are excluded upstream. */
    @Operation(operationId = "listReminders", summary = "List the own reminders",
            description = """
                    The caller's real reminders with optional `status`, `type` and `from`/`to`
                    filters on `remindAt`. AI drafts (`DRAFT`) and rejected drafts (`REJECTED`) are
                    not part of this list: they have their own `/drafts` resource.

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
                                               @PageableDefault(size = 20, sort = "remindAt")
                                               Pageable pageable) {
        return reminderService.list(principal.id(), params, pageable);
    }

    /** 2.2.3 (S2) - today's occurrences for the home page. */
    @Operation(operationId = "listTodayReminders", summary = "Read today's reminders",
            description = """
                    The occurrences of today in the configured zone (`Asia/Tehran`): every reminder
                    whose `remindAt` falls inside the local day, with its time and whether it is
                    overdue.

                    Any authenticated role.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "Today's reminder occurrences; an empty array on a free day."))
    @GetMapping("/today")
    public List<ReminderOccurrenceResponse> today(@AuthenticationPrincipal HamyarPrincipal principal) {
        return reminderService.today(principal.id());
    }

    /** 2.2.4 (S2) - one own reminder. */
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

    /** 2.2.5 (S2) - edit a live reminder. */
    @Operation(operationId = "updateReminder", summary = "Edit a reminder",
            description = """
                    Whole-object replacement of `title`, `description`, `remindAt` and `type`.
                    `remindAt` must stay in the future. An AI draft is edited through
                    `PUT /drafts/{id}` instead, and a reminder in another state is not editable.

                    Any authenticated role; only the owner can edit it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated reminder."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such reminder belongs "
                    + "to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the reminder is a draft or "
                    + "is no longer editable."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` `remindAt` is in the "
                    + "past.")
    })
    @PutMapping("/{id}")
    public ReminderResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @Parameter(description = "Reminder id.", example = "11")
                                   @PathVariable Long id,
                                   @Valid @RequestBody UpdateReminderRequest request) {
        return reminderService.update(principal.id(), id, request);
    }

    /** 2.2.6 (S2) - complete the reminder. */
    @Operation(operationId = "completeReminder", summary = "Mark a reminder as done",
            description = """
                    Sets the reminder to `COMPLETED` with the completion instant and records a
                    `DONE` action. A reminder is a single occurrence, so completing it ends it: no
                    follow-up occurrence is created.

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

    /** 2.2.7 (S2) - snooze by 1…1440 minutes. */
    @Operation(operationId = "snoozeReminder", summary = "Postpone a reminder",
            description = """
                    Moves `remindAt` forward by the given number of minutes (1 to 1440) and records
                    a `SNOOZE` action. The body is optional; an absent body or a `null` `minutes`
                    means the default of 10 minutes.

                    Any authenticated role; only the owner can snooze it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The postponed reminder."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such reminder belongs "
                    + "to the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` the reminder is in a "
                    + "state that cannot be snoozed.")
    })
    @PatchMapping("/{id}/snooze")
    public ReminderResponse snooze(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @PathVariable Long id,
                                   @Valid @RequestBody(required = false) SnoozeReminderRequest request) {
        return reminderService.snooze(principal.id(), id, request);
    }

    /** 2.2.8 (S2) - dismiss the current occurrence. */
    @Operation(operationId = "dismissReminder", summary = "Dismiss a reminder",
            description = """
                    Cancels the reminder (`status = CANCELLED`) and records a `DISMISS` action. As
                    with completion, the single occurrence ends here.

                    Any authenticated role; only the owner can dismiss it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The cancelled reminder."),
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

    /** 2.2.9 (S2) - hard delete. */
    @Operation(operationId = "deleteReminder", summary = "Delete a reminder",
            description = """
                    Hard deletes the reminder together with its action and delivery rows: it is
                    personal convenience data, not a medical record.

                    Any authenticated role; only the owner can delete it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The reminder is gone."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such reminder belongs "
                    + "to the caller.")
    })
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal,
                       @Parameter(description = "Reminder id.", example = "11")
                       @PathVariable Long id) {
        reminderService.delete(principal.id(), id);
    }
}
