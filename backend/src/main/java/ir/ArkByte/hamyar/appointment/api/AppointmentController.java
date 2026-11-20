package ir.ArkByte.hamyar.appointment.api;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentRemindersRequest;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.RescheduleAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ShareSummaryRequest;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import jakarta.validation.Valid;

/** Appointment lifecycle (Sprint 3: 3.5.1-3.5.8, 3.5.11). */
@RestController
@RequestMapping("/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;

    public AppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    /** 3.5.1 (S3) - side-effect-free booking summary. */
    @PostMapping("/preview")
    public AppointmentPreviewResponse preview(@AuthenticationPrincipal HamyarPrincipal principal,
                                              @Valid @RequestBody AppointmentPreviewRequest request) {
        return appointmentService.preview(principal.id(), request);
    }

    /** 3.5.2 (S3) - final booking; 201 with a Location header. */
    @PostMapping
    public ResponseEntity<BookAppointmentResponse> book(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @RequestBody BookAppointmentRequest request) {
        BookAppointmentResponse booked = appointmentService.book(principal.id(), request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(booked.id()).toUri();
        return ResponseEntity.created(location).body(booked);
    }

    /** 3.5.3 (S3) - own appointments with the documented filter recipes. */
    @GetMapping
    public PageResponse<AppointmentSummaryResponse> listOwn(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @RequestParam(required = false) List<AppointmentStatus> status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @PageableDefault(size = 20, sort = "startAt") Pageable pageable) {
        return appointmentService.listOwn(principal.id(), status, from, to, pageable);
    }

    /** 3.5.4 (S3) - details for one of the two parties. */
    @GetMapping("/{id}")
    public AppointmentResponse get(@AuthenticationPrincipal HamyarPrincipal principal,
                                   @PathVariable Long id) {
        return appointmentService.get(principal.id(), id);
    }

    /** 3.5.5 (S3) - reschedule to a new slot. */
    @PatchMapping("/{id}/reschedule")
    public AppointmentResponse reschedule(@AuthenticationPrincipal HamyarPrincipal principal,
                                          @PathVariable Long id,
                                          @Valid @RequestBody RescheduleAppointmentRequest request) {
        return appointmentService.reschedule(principal.id(), id, request);
    }

    /** 3.5.6 (S3) - cancel while active and before the start. */
    @PatchMapping("/{id}/cancel")
    public AppointmentResponse cancel(@AuthenticationPrincipal HamyarPrincipal principal,
                                      @PathVariable Long id,
                                      @Valid @RequestBody(required = false) CancelAppointmentRequest request) {
        return appointmentService.cancel(principal.id(), id, request);
    }

    /** 3.5.7 (S3) - the doctor marks the visit completed. */
    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasRole('DOCTOR')")
    public AppointmentResponse complete(@AuthenticationPrincipal HamyarPrincipal principal,
                                        @PathVariable Long id) {
        return appointmentService.complete(principal.id(), id);
    }

    /** 3.5.8 (S3) - patient-side assessment sharing. */
    @PutMapping("/{id}/share-summary")
    @PreAuthorize("hasAnyRole('PATIENT','ELDERLY')")
    public AppointmentResponse shareSummary(@AuthenticationPrincipal HamyarPrincipal principal,
                                            @PathVariable Long id,
                                            @Valid @RequestBody ShareSummaryRequest request) {
        return appointmentService.shareSummary(principal.id(), id, request);
    }

    /** 3.5.11 (S3) - replace the appointment reminder offsets. */
    @PutMapping("/{id}/reminders")
    @PreAuthorize("hasAnyRole('PATIENT','ELDERLY')")
    public List<ReminderResponse> updateReminders(@AuthenticationPrincipal HamyarPrincipal principal,
                                                  @PathVariable Long id,
                                                  @Valid @RequestBody AppointmentRemindersRequest request) {
        return appointmentService.updateReminders(principal.id(), id, request);
    }
}
