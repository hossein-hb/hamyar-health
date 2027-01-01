package ir.ArkByte.hamyar.doctor.api;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.api.dto.SlotResponse;
import ir.ArkByte.hamyar.common.web.HamyarPrincipal;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsRequest;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsResponse;
import ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotQueryParams;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest;
import ir.ArkByte.hamyar.doctor.service.AvailabilitySlotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Availability of the logged-in doctor plus the public slot surface
 * (Sprint 3: 3.4.4-3.4.5, 3.4.9-3.4.13).
 */
@Tag(name = "Doctor Availability", description = "The signed-in doctor's visit windows and the "
        + "public slot surface patients book from.")
@RestController
@RequestMapping("/doctors")
public class AvailabilitySlotController {

    private final AvailabilitySlotService slotService;

    public AvailabilitySlotController(AvailabilitySlotService slotService) {
        this.slotService = slotService;
    }

    /** 3.4.9 (S3) - publish one visit window. */
    @Operation(operationId = "createSlot", summary = "Publish one visit window",
            description = """
                    Adds one bookable window. `IN_PERSON` and `BOTH` need a `locationAddress`; an
                    `IN_PERSON` slot must not carry a `meetingUrl`, while a `VIRTUAL` or `BOTH` slot
                    without one gets a generated video room. The window must start in the future and
                    end after it starts, and it must not overlap another open slot of this doctor.

                    Requires `ROLE_DOCTOR`; only a VERIFIED doctor may publish slots, a PENDING one
                    receives `403 AUTH-011`.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The published slot."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the doctor profile is "
                    + "not VERIFIED yet."),
            @ApiResponse(responseCode = "409", description = "`BIZ-003` the window overlaps an "
                    + "open slot of this doctor."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the window is in the past "
                    + "or its address/URL rules are violated.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/me/slots")
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public DoctorSlotResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @Valid @RequestBody CreateSlotRequest request) {
        return slotService.create(principal.id(), request);
    }

    /** 3.4.10 (S3) - recurring weekly availability. */
    @Operation(operationId = "createSlotsBulk", summary = "Generate recurring weekly availability",
            description = """
                    Generates the concrete slots of one weekly window between `effectiveFrom` and
                    `effectiveTo` (at most one year) and reports how many were created and how many
                    were skipped because they overlap an existing slot. Skipped windows are not an
                    error, so the call always answers `201`.

                    Requires `ROLE_DOCTOR` and a VERIFIED profile.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "The generator ran; `createdCount` "
                    + "and `skippedConflicts` describe the outcome."),
            @ApiResponse(responseCode = "403", description = "`AUTH-011` the doctor profile is "
                    + "not VERIFIED yet."),
            @ApiResponse(responseCode = "422", description = "`BIZ-010` the time window or the "
                    + "effective range is invalid, or it spans more than a year.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/me/slots/bulk")
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public BulkCreateSlotsResponse bulkCreate(@AuthenticationPrincipal HamyarPrincipal principal,
                                              @Valid @RequestBody BulkCreateSlotsRequest request) {
        return slotService.bulkCreate(principal.id(), request);
    }

    /** 3.4.11 (S3) - own slots; {@code onlyOpen} is a separate flag because the DTO has no such field. */
    @Operation(operationId = "listOwnSlots", summary = "List the own visit windows",
            description = """
                    Every slot of the signed-in doctor, including closed ones and the ones a
                    patient already booked, with the meeting URL and the booking id that patients
                    never see.

                    Requires `ROLE_DOCTOR`.
                    """)
    @ApiResponses(@ApiResponse(responseCode = "200",
            description = "One page of the doctor's slots matching the filters."))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me/slots")
    @PreAuthorize("hasRole('DOCTOR')")
    public PageResponse<DoctorSlotResponse> ownSlots(
            @AuthenticationPrincipal HamyarPrincipal principal,
            @Valid @ModelAttribute SlotQueryParams params,
            @Parameter(description = "Return only slots that are still open for booking.",
                    example = "false")
            @RequestParam(defaultValue = "false") boolean onlyOpen,
            @PageableDefault(size = 20, sort = "startAt", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return slotService.listOwnSlots(principal.id(), params, onlyOpen, pageable);
    }

    /** 3.4.12 (S3) - partial slot edit. */
    @Operation(operationId = "updateSlot", summary = "Edit a visit window",
            description = """
                    Partial edit: every field is optional and `null` means "leave unchanged".
                    Closing a slot (`isOpen = false`) stops new bookings without touching the
                    appointments that already reference it. While an active appointment references
                    the slot, its times and session type are immutable.

                    Requires `ROLE_DOCTOR`; only the owner of the slot can edit it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated slot."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such slot belongs to "
                    + "the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` an active appointment "
                    + "references the slot, or `BIZ-003` the new window overlaps another open "
                    + "slot.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @PutMapping("/me/slots/{slotId}")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorSlotResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @Parameter(description = "Slot id.", example = "345")
                                     @PathVariable Long slotId,
                                     @Valid @RequestBody UpdateSlotRequest request) {
        return slotService.update(principal.id(), slotId, request);
    }

    /** 3.4.13 (S3) - remove a slot that no appointment references. */
    @Operation(operationId = "deleteSlot", summary = "Delete a visit window",
            description = """
                    Removes a slot that no appointment references. A referenced slot cannot be
                    removed: cancel the appointments or close the slot instead.

                    Requires `ROLE_DOCTOR`; only the owner of the slot can delete it.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The slot is gone."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no such slot belongs to "
                    + "the caller."),
            @ApiResponse(responseCode = "409", description = "`BIZ-004` an appointment references "
                    + "the slot.")
    })
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/me/slots/{slotId}")
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal,
                       @Parameter(description = "Slot id.", example = "345")
                       @PathVariable Long slotId) {
        slotService.delete(principal.id(), slotId);
    }

    /** 3.4.4 (S3) - open future slots of a doctor; public and without the meeting URL. */
    @Operation(operationId = "listDoctorSlots", summary = "List a doctor's slots with their state",
            description = """
                    The slots of a VERIFIED doctor, optionally limited by `from`, `to` and
                    `sessionType` (an exact match or a `BOTH` slot). Defaults to today through the
                    next 14 days.

                    Every slot carries its `status`: `AVAILABLE` (bookable), `BOOKED` (an active
                    appointment holds it), `UNAVAILABLE` (the doctor closed the window) or `PAST`.
                    `isBookable` stays true only for `AVAILABLE`.

                    By default only bookable windows are returned. Pass `includeUnavailable=true`
                    to receive the booked, closed and past windows of the range as well, which is
                    what a booking screen needs to show them as non-selectable.

                    The meeting URL is never part of this projection, and a booked slot reveals no
                    patient data: it is only released by `GET /appointments/{id}/session` to the two
                    parties inside the time window. Public: no access token required.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200",
                    description = "One page of the matching slots; an empty page when the doctor "
                            + "has none."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no VERIFIED doctor has "
                    + "this id.")
    })
    @GetMapping("/{id}/slots")
    public PageResponse<SlotResponse> publicSlots(
            @Parameter(description = "Doctor id.", example = "12") @PathVariable("id") Long doctorId,
            @Valid @ModelAttribute SlotQueryParams params,
            @Parameter(description = "Also return booked, closed and past windows with their "
                    + "status instead of only the bookable ones.", example = "false")
            @RequestParam(defaultValue = "false") boolean includeUnavailable,
            @PageableDefault(size = 20, sort = "startAt", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return slotService.listPublicSlots(doctorId, params, includeUnavailable, pageable);
    }

    /** 3.4.5 (S3) - earliest open slot of the type, or 204 when none exists. */
    @Operation(operationId = "getNextAvailableSlot", summary = "Find the earliest open slot",
            description = """
                    The earliest open future slot of the doctor, used by the voice assistant. A
                    `BOTH` slot matches any requested type. When the doctor has no open slot the
                    endpoint answers `204 No Content` rather than `404`, so "nothing free" is not an
                    error.

                    Public: no access token required.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The earliest matching slot."),
            @ApiResponse(responseCode = "204", description = "No open slot matches; empty body."),
            @ApiResponse(responseCode = "404", description = "`RES-001` no VERIFIED doctor has "
                    + "this id.")
    })
    @GetMapping("/{id}/next-available")
    public ResponseEntity<SlotResponse> nextAvailable(
            @Parameter(description = "Doctor id.", example = "12") @PathVariable("id") Long doctorId,
            @Parameter(description = "Preferred delivery mode; omitted means any.",
                    example = "VIRTUAL")
            @RequestParam(required = false) ConsultationType sessionType) {
        return slotService.nextAvailable(doctorId, sessionType)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
