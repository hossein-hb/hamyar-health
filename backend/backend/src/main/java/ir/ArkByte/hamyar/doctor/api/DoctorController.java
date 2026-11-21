package ir.ArkByte.hamyar.doctor.api;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorNearbyParams;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorOwnProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSearchParams;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateDoctorProfileRequest;
import ir.ArkByte.hamyar.doctor.service.DoctorService;
import jakarta.validation.Valid;

/** Doctor discovery and the doctor's own profile (Sprint 3: 3.4.2-3.4.3, 3.4.6-3.4.8, 3.4.14). */
@RestController
@RequestMapping("/doctors")
public class DoctorController {

    private final DoctorService doctorService;
    private final AppointmentService appointmentService;

    public DoctorController(DoctorService doctorService, AppointmentService appointmentService) {
        this.doctorService = doctorService;
        this.appointmentService = appointmentService;
    }

    /** 3.4.2 (S3) - search VERIFIED doctors; public. */
    @GetMapping
    public PageResponse<DoctorProfileResponse> search(@Valid @ModelAttribute DoctorSearchParams params,
                                                      @PageableDefault(size = 20) Pageable pageable) {
        return doctorService.search(params, pageable);
    }

    /** 3.4.6 (S3) - VERIFIED doctors within a radius, by distance; public. */
    @GetMapping("/nearby")
    public List<DoctorProfileResponse> nearby(@Valid @ModelAttribute DoctorNearbyParams params) {
        return doctorService.nearby(params);
    }

    /** 3.4.7 (S3) - own profile including the verification state. */
    @GetMapping("/me/profile")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorOwnProfileResponse ownProfile(@AuthenticationPrincipal HamyarPrincipal principal) {
        return doctorService.ownProfile(principal.id());
    }

    /** 3.4.8 (S3) - update the own profile. */
    @PutMapping("/me/profile")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorOwnProfileResponse updateOwnProfile(@AuthenticationPrincipal HamyarPrincipal principal,
                                                     @Valid @RequestBody UpdateDoctorProfileRequest request) {
        return doctorService.updateOwnProfile(principal.id(), request);
    }

    /** 3.4.14 (S3) - the doctor's own schedule, filtered by status, session type and day. */
    @GetMapping("/me/appointments")
    @PreAuthorize("hasRole('DOCTOR')")
    public PageResponse<AppointmentSummaryResponse> ownAppointments(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @RequestParam(required = false) AppointmentStatus status,
            @RequestParam(required = false) ConsultationType sessionType,
            @RequestParam(required = false) LocalDate date,
            @PageableDefault(size = 20, sort = "startAt") Pageable pageable) {
        return appointmentService.listForDoctor(principal.id(), status, sessionType, date, pageable);
    }

    /** 3.4.3 (S3) - public profile of a VERIFIED doctor. */
    @GetMapping("/{id}")
    public DoctorProfileResponse publicProfile(@PathVariable("id") Long doctorId) {
        return doctorService.publicProfile(doctorId);
    }
}
