package ir.ArkByte.hamyar.doctor.api;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsRequest;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsResponse;
import ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotQueryParams;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest;
import ir.ArkByte.hamyar.doctor.service.AvailabilitySlotService;
import jakarta.validation.Valid;

/**
 * Availability of the logged-in doctor plus the public slot surface
 * (Sprint 3: 3.4.4-3.4.5, 3.4.9-3.4.13).
 */
@RestController
@RequestMapping("/doctors")
public class AvailabilitySlotController {

    private final AvailabilitySlotService slotService;

    public AvailabilitySlotController(AvailabilitySlotService slotService) {
        this.slotService = slotService;
    }

    /** 3.4.9 (S3) - publish one visit window. */
    @PostMapping("/me/slots")
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public DoctorSlotResponse create(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @Valid @RequestBody CreateSlotRequest request) {
        return slotService.create(principal.id(), request);
    }

    /** 3.4.10 (S3) - recurring weekly availability. */
    @PostMapping("/me/slots/bulk")
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.CREATED)
    public BulkCreateSlotsResponse bulkCreate(@AuthenticationPrincipal HamyarPrincipal principal,
                                              @Valid @RequestBody BulkCreateSlotsRequest request) {
        return slotService.bulkCreate(principal.id(), request);
    }

    /** 3.4.11 (S3) - own slots; {@code onlyOpen} is a separate flag because the DTO has no such field. */
    @GetMapping("/me/slots")
    @PreAuthorize("hasRole('DOCTOR')")
    public List<DoctorSlotResponse> ownSlots(@AuthenticationPrincipal HamyarPrincipal principal,
                                             @RequestParam(required = false) LocalDate from,
                                             @RequestParam(required = false) LocalDate to,
                                             @RequestParam(defaultValue = "false") boolean onlyOpen) {
        return slotService.listOwnSlots(principal.id(), new SlotQueryParams(from, to, null), onlyOpen);
    }

    /** 3.4.12 (S3) - partial slot edit. */
    @PutMapping("/me/slots/{slotId}")
    @PreAuthorize("hasRole('DOCTOR')")
    public DoctorSlotResponse update(@AuthenticationPrincipal HamyarPrincipal principal,
                                     @PathVariable Long slotId,
                                     @Valid @RequestBody UpdateSlotRequest request) {
        return slotService.update(principal.id(), slotId, request);
    }

    /** 3.4.13 (S3) - remove a slot that no appointment references. */
    @DeleteMapping("/me/slots/{slotId}")
    @PreAuthorize("hasRole('DOCTOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HamyarPrincipal principal,
                       @PathVariable Long slotId) {
        slotService.delete(principal.id(), slotId);
    }

    /** 3.4.4 (S3) - open future slots of a doctor; public and without the meeting URL. */
    @GetMapping("/{id}/slots")
    public List<SlotResponse> publicSlots(@PathVariable("id") Long doctorId,
                                          @RequestParam(required = false) LocalDate from,
                                          @RequestParam(required = false) LocalDate to,
                                          @RequestParam(required = false) ConsultationType sessionType) {
        return slotService.listPublicSlots(doctorId, new SlotQueryParams(from, to, sessionType));
    }

    /** 3.4.5 (S3) - earliest open slot of the type, or 204 when none exists. */
    @GetMapping("/{id}/next-available")
    public ResponseEntity<SlotResponse> nextAvailable(
            @PathVariable("id") Long doctorId,
            @RequestParam(required = false) ConsultationType sessionType) {
        return slotService.nextAvailable(doctorId, sessionType)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
