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
import jakarta.validation.Valid;

/** Reminders (Sprint 2: 2.2.1-2.2.9). */
@RestController
@RequestMapping("/reminders")
public class ReminderController {

    private final ReminderService reminderService;

    public ReminderController(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    /** 2.2.1 (S2) - create a confirmed reminder. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @Valid @RequestBody CreateReminderRequest request) {
        return reminderService.create(principal.id(), request);
    }

    /** 2.2.2 (S2) - own reminders; drafts and rejected rows are excluded upstream. */
    @GetMapping
    public PageResponse<ReminderResponse> list(@AuthenticationPrincipal HamyarPrincipal principal,
                                               @Valid @ModelAttribute ReminderFilterParams params,
                                               @PageableDefault(size = 20, sort = "remindAt")
                                               Pageable pageable) {
        return reminderService.list(principal.id(), params, pageable);
    }

    /** 2.2.3 (S2) - today's occurrences for the home page. */
    @GetMapping("/today")
    public List<ReminderOccurrenceResponse> today(@AuthenticationPrincipal HamyarPrincipal principal) {
        return reminderService.today(principal.id());
    }

    /** 2.2.4 (S2) - one own reminder. */
    @GetMapping("/{id}")
    public ReminderResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                @PathVariable Long id) {
        return reminderService.get(principal.id(), id);
    }

    /** 2.2.5 (S2) - edit a live reminder. */
    @PutMapping("/{id}")
    public ReminderResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @PathVariable Long id,
                                   @Valid @RequestBody UpdateReminderRequest request) {
        return reminderService.update(principal.id(), id, request);
    }

    /** 2.2.6 (S2) - complete, advancing repeats. */
    @PatchMapping("/{id}/complete")
    public ReminderResponse complete(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @PathVariable Long id) {
        return reminderService.complete(principal.id(), id);
    }

    /** 2.2.7 (S2) - snooze by 1…1440 minutes. */
    @PatchMapping("/{id}/snooze")
    public ReminderResponse snooze(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @PathVariable Long id,
                                   @Valid @RequestBody(required = false) SnoozeReminderRequest request) {
        return reminderService.snooze(principal.id(), id, request);
    }

    /** 2.2.8 (S2) - dismiss the current occurrence. */
    @PatchMapping("/{id}/dismiss")
    public ReminderResponse dismiss(@AuthenticationPrincipal HamyarPrincipal principal,
                                    @PathVariable Long id) {
        return reminderService.dismiss(principal.id(), id);
    }

    /** 2.2.9 (S2) - hard delete. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal, @PathVariable Long id) {
        reminderService.delete(principal.id(), id);
    }
}
