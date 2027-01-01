package ir.ArkByte.hamyar.doctor.api;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSearchParams;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateDoctorProfileRequest;
import ir.ArkByte.hamyar.doctor.service.DoctorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Doctor discovery and the doctor's own profile (Sprint 3: 3.4.2-3.4.3, 3.4.6-3.4.8, 3.4.14). */
@Tag(name = "Doctors", description = "Public doctor discovery and the signed-in doctor's own "
        + "profile and schedule.")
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
    @Operation(operationId = "searchDoctors", summary = "Search verified doctors",
            description = """
                    Searches the VERIFIED doctors only: `PENDING` and `REJECTED` profiles never
                    appear. Every filter is optional and they combine with AND.

                    `sessionType` matches doctors that have at least one open future slot of that
                    type, where a `BOTH` slot matches both values. `date` requires an open slot on
                    that local day. `provinceId`, `cityId` and `district` filter on the structured
                    clinic address.

                    Each doctor carries `firstAvailableSlot`, the start of the earliest bookable
                    window (open, in the future and without an active appointment), computed by the
                    server in one query for the whole page; `null` means "no free appointment right
                    now". The client never derives it from a partial slot list.

                    Public: no access token required.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "One page of matching doctor profiles."))
    @GetMapping
    public PageResponse<DoctorProfileResponse> search(@Valid @ModelAttribute DoctorSearchParams params,
                                                      @PageableDefault(size = 20) Pageable pageable) {
        return doctorService.search(params, pageable);
    }

    /** 3.4.6 (S3) - VERIFIED doctors within a radius, by distance; public. */
    @Operation(operationId = "findNearbyDoctors", summary = "Find verified doctors near a point",
            description = """
                    VERIFIED doctors that have coordinates and at least one future open `IN_PERSON`
                    or `BOTH` slot, within `radiusKm` of the point, sorted by `distanceKm`.

                    `lat` and `lng` are required together; `radiusKm` defaults to 10 and is capped
                    at 100. The response includes at most 50 doctors, nearest first. Public: no
                    access token required.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "One page of the at most 50 nearest matching doctors; an empty page "
                            + "when none is in range."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the coordinates are "
                    + "missing or out of range.")
    })
    @GetMapping("/nearby")
    public PageResponse<DoctorProfileResponse> nearby(
            @Valid @ModelAttribute DoctorNearbyParams params,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return doctorService.nearby(params, pageable);
    }

    /** 3.4.7 (S3) - own profile including the verification state. */
    @Operation(operationId = "getOwnDoctorProfile", summary = "Read the own doctor profile",
            description = """
                    The profile of the signed-in doctor plus what only its owner sees: e-mail,
                    license number, verification status, verification instant, rejection reason and
                    coordinates.

                    Requires `ROLE_DOCTOR`; a patient receives `403 AUTH-011`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The caller's doctor profile."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the caller has no doctor "
                    + "profile.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me/profile")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorOwnProfileResponse ownProfile(@AuthenticationPrincipal HamyarPrincipal principal) {
        return doctorService.ownProfile(principal.id());
    }

    /** 3.4.8 (S3) - disabled: the registered doctor profile is immutable. */
    @Operation(operationId = "updateOwnDoctorProfile", summary = "Update the own doctor profile",
            description = """
                    Disabled. The registered doctor profile (name, specialty, license number,
                    bio, clinic address and coordinates) is immutable after registration and is
                    managed by the system; every call is rejected with `403 AUTH-011`.

                    Requires `ROLE_DOCTOR`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the doctor profile is "
                    + "immutable and cannot be edited by the doctor.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/me/profile")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorOwnProfileResponse updateOwnProfile(@AuthenticationPrincipal HamyarPrincipal principal,
                                                     @Valid @RequestBody UpdateDoctorProfileRequest request) {
        return doctorService.updateOwnProfile(principal.id(), request);
    }

    @Operation(operationId = "getOwnDoctorPricing", summary = "Read own consultation prices",
            description = """
                    Doctor-only. Fees are whole Toman (IRT); null means that session type cannot
                    be booked. The response also carries `minFee` and `maxFee`, the accepted
                    inclusive range from the server configuration, so the client can validate
                    before saving.

                    Requires `ROLE_DOCTOR`; a patient receives `403 AUTH-011`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The doctor's configured prices and limits."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the caller is not a doctor."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the caller has no doctor profile.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me/pricing")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorPricingResponse ownPricing(@AuthenticationPrincipal HamyarPrincipal principal) {
        return doctorService.ownPricing(principal.id());
    }

    @Operation(operationId = "updateOwnDoctorPricing", summary = "Set own consultation prices",
            description = """
                    Doctor-only. Each fee is either null (disables booking that session type) or a
                    whole Toman amount between the configured `minFee` and `maxFee` inclusive. Zero,
                    negative, fractional and out-of-range amounts are rejected with `422 VAL-010`
                    and per-field messages. These prices affect new bookings only; the price
                    snapshot of existing appointments is immutable.

                    Requires `ROLE_DOCTOR`; a patient receives `403 AUTH-011`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated pricing in whole Toman (IRT) with the accepted limits."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the caller is not a doctor."),
            @ApiResponse(responseCode = "404", description = "`RES-001` the caller has no doctor profile."),
            @ApiResponse(responseCode = "422", description = "`VAL-010` a fee is not a whole Toman amount between the configured minFee and maxFee.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/me/pricing")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorPricingResponse updateOwnPricing(@AuthenticationPrincipal HamyarPrincipal principal,
                                                  @Valid @RequestBody DoctorPricingRequest request) {
        return doctorService.updatePricing(principal.id(), request);
    }

    /** 3.4.14 (S3) - the doctor's own schedule, filtered by status, session type and day. */
    @Operation(operationId = "listOwnDoctorAppointments",
            summary = "List the doctor's own appointments",
            description = """
                    The appointments this doctor holds, newest reservation first by default
                    (`createdAt` descending, then `id` descending), with the
                    optional `status`, `sessionType` and `date` filters. The patient identity is
                    part of each row; contact and medical details are not.

                    Requires `ROLE_DOCTOR`.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "One page of the doctor's appointments."))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me/appointments")
    @PreAuthorize("hasRole('DOCTOR')")
    public PageResponse<AppointmentSummaryResponse> ownAppointments(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Parameter(description = "Only appointments in this lifecycle state.",
                    example = "CONFIRMED")
            @RequestParam(required = false) AppointmentStatus status,
            @Parameter(description = "Only appointments of this delivery mode.", example = "VIRTUAL")
            @RequestParam(required = false) ConsultationType sessionType,
            @Parameter(description = "Only appointments starting on this local day.",
                    example = "2026-11-09")
            @RequestParam(required = false) LocalDate date,
            @PageableDefault(size = 20, sort = {"createdAt", "id"},
                    direction = Sort.Direction.DESC) Pageable pageable) {
        return appointmentService.listForDoctor(principal.id(), status, sessionType, date, pageable);
    }

    /** 3.4.3 (S3) - public profile of a VERIFIED doctor. */
    @Operation(operationId = "getDoctorProfile", summary = "Read a doctor's public profile",
            description = """
                    The public surface of one VERIFIED doctor: specialty, bio, clinic address,
                    rating, whether bookings are accepted and the public consultation fees
                    (`inPersonFee`, `virtualFee`, `currency`). Only the fee amounts are exposed;
                    no commission or settlement data is returned. A `PENDING` or `REJECTED` doctor
                    is reported as not found, so the verification queue is not enumerable.

                    Public: no access token required.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The doctor's public profile."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no VERIFIED doctor has "
                    + "this id.")
    })
    @GetMapping("/{id}")
    public DoctorProfileResponse publicProfile(
            @Parameter(description = "Doctor id.", example = "12") @PathVariable("id") Long doctorId) {
        return doctorService.publicProfile(doctorId);
    }
}
