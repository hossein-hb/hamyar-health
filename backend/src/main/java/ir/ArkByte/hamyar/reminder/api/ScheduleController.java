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

/** The "My Schedule" home view (Sprint 2: 2.3.1). */
@RestController
@RequestMapping("/schedule")
public class ScheduleController {

    private final ReminderService reminderService;

    public ScheduleController(ReminderService reminderService) {
        this.reminderService = reminderService;
    }

    /** 2.3.1 (S2) - one local day of reminders and non-cancelled appointments. */
    @GetMapping
    public ScheduleResponse schedule(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @RequestParam(required = false) LocalDate date) {
        return reminderService.schedule(principal.id(), date);
    }
}
