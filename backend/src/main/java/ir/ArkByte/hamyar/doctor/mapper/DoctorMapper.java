package ir.ArkByte.hamyar.doctor.mapper;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.doctor.api.dto.AddressResponse;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsResponse;
import ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorOwnProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorPricingResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorProfileResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSummaryResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotStatus;
import ir.ArkByte.hamyar.doctor.api.dto.SpecialtyResponse;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateDoctorProfileRequest;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.location.domain.Address;

/**
 * Stateless mappings of doctors, specialties and availability slots.
 *
 * <p>Computed values are supplied by the caller: rating average and count come from approved
 * reviews (ERD D18), distance from the nearby search, {@code isBookable} and
 * {@code bookedAppointmentId} from the booking state.
 *
 * <p>Requires fetched: {@code doctor.user} and {@code doctor.specialty}. The meeting URL is only
 * mapped into {@link DoctorSlotResponse} for the owning doctor (NFR-04).
 */
@Component
public class DoctorMapper {

    /** Reference data row shared by every specialty projection. */
    public SpecialtyResponse toSpecialty(Specialty specialty) {
        return new SpecialtyResponse(specialty.getId(), specialty.getName());
    }

    /** Compact doctor projection used by appointments, proposals and the schedule. */
    public DoctorSummaryResponse toSummary(Doctor doctor) {
        return new DoctorSummaryResponse(
                doctor.getId(),
                doctor.getUser().getFullName(),
                toSpecialty(doctor.getSpecialty()));
    }

    /**
     * Public profile of a VERIFIED doctor.
     *
     * @param ratingAverage approved-review average, or null when the doctor has none
     * @param ratingCount   number of approved reviews, or null when the doctor has none
     * @param distanceKm    distance from the search origin, only in the nearby search
     * @param firstAvailableSlot start of the earliest bookable window, or null when there is none
     */
    public DoctorProfileResponse toProfile(Doctor doctor, BigDecimal ratingAverage,
                                           Long ratingCount, BigDecimal distanceKm,
                                           Instant firstAvailableSlot) {
        return new DoctorProfileResponse(
                doctor.getId(),
                doctor.getUser().getFullName(),
                toSpecialty(doctor.getSpecialty()),
                doctor.getBio(),
                clinicAddressOf(doctor),
                ratingAverage,
                ratingCount,
                doctor.isAcceptingBookings(),
                distanceKm,
                toAddressResponse(doctor.getAddress()),
                firstAvailableSlot,
                doctor.getFeeInPerson(),
                doctor.getFeeVirtual(),
                "IRT");
    }

    /** Profile of the logged-in doctor including verification and contact data. */
    public DoctorOwnProfileResponse toOwnProfile(Doctor doctor, BigDecimal ratingAverage,
                                                 Long ratingCount, BigDecimal distanceKm) {
        return new DoctorOwnProfileResponse(
                doctor.getId(),
                doctor.getUser().getFullName(),
                toSpecialty(doctor.getSpecialty()),
                doctor.getBio(),
                clinicAddressOf(doctor),
                ratingAverage,
                ratingCount,
                doctor.isAcceptingBookings(),
                distanceKm,
                doctor.getUser().getEmail(),
                doctor.getLicenseNumber(),
                doctor.getVerificationStatus(),
                doctor.getVerifiedAt(),
                doctor.getRejectionReason(),
                doctor.getLatitude(),
                doctor.getLongitude(),
                toAddressResponse(doctor.getAddress()));
    }

    /**
     * The legacy {@code clinicAddress} string, now composed from the structured address when one
     * exists, so old clients keep seeing a filled field. Falls back to the stored free text.
     */
    public String clinicAddressOf(Doctor doctor) {
        Address address = doctor.getAddress();
        if (address == null) {
            return doctor.getClinicAddress();
        }
        String composed = address.toSingleLine();
        return composed.isBlank() ? doctor.getClinicAddress() : composed;
    }

    /** Structured address projection; null when the doctor has none. */
    public AddressResponse toAddressResponse(Address address) {
        if (address == null) {
            return null;
        }
        return new AddressResponse(
                address.getId(),
                address.getLabel(),
                address.getPhone(),
                address.isPrimary(),
                address.getCity() == null ? null : address.getCity().getId(),
                address.getCity() == null || address.getCity().getProvince() == null
                        ? null : address.getCity().getProvince().getName(),
                address.getCity() == null ? null : address.getCity().getName(),
                address.getDistrict(),
                address.getAddressLine(),
                address.getPostalCode(),
                address.getLatitude(),
                address.getLongitude());
    }

    /**
     * Applies the doctor profile edit.
     *
     * @param specialty the specialty row resolved from {@code specialtyId} by the service
     */
    public void applyProfileUpdate(Doctor doctor, UpdateDoctorProfileRequest request,
                                   Specialty specialty) {
        doctor.setSpecialty(specialty);
        doctor.setBio(request.bio());
        doctor.setClinicAddress(request.clinicAddress());
        doctor.setLatitude(request.latitude());
        doctor.setLongitude(request.longitude());
        doctor.setAcceptingBookings(Boolean.TRUE.equals(request.isAcceptingBookings()));
    }

    public DoctorPricingResponse toPricing(Doctor doctor, BigDecimal minFee, BigDecimal maxFee) {
        return new DoctorPricingResponse(doctor.getId(), doctor.getFeeInPerson(),
                doctor.getFeeVirtual(), "IRT", minFee, maxFee);
    }

    public void applyPricing(Doctor doctor, DoctorPricingRequest request) {
        doctor.setFeeInPerson(request.inPersonFee());
        doctor.setFeeVirtual(request.virtualFee());
    }

    /** Result of the recurring weekly slot generator. */
    public BulkCreateSlotsResponse toBulkCreateResponse(int createdCount, int skippedConflicts) {
        return new BulkCreateSlotsResponse(createdCount, skippedConflicts);
    }

    /** Public slot projection without the meeting URL; {@code isBookable} follows {@code status}. */
    public SlotResponse toSlotResponse(AvailabilitySlot slot, SlotStatus status) {
        return new SlotResponse(
                slot.getId(),
                slot.getStartAt(),
                slot.getEndAt(),
                slot.getSessionType(),
                slot.getLocationAddress(),
                status == SlotStatus.AVAILABLE,
                status);
    }

    /**
     * Slot projection for the owning doctor.
     *
     * @param bookedAppointmentId the id of the active appointment of the slot, or null
     */
    public DoctorSlotResponse toDoctorSlotResponse(AvailabilitySlot slot, boolean isBookable,
                                                   Long bookedAppointmentId) {
        return new DoctorSlotResponse(
                slot.getId(),
                slot.getStartAt(),
                slot.getEndAt(),
                slot.getSessionType(),
                slot.getLocationAddress(),
                isBookable,
                slot.getMeetingUrl(),
                slot.isOpen(),
                bookedAppointmentId);
    }

    /**
     * Builds a new slot.
     *
     * @param resolvedMeetingUrl the final meeting URL: the requested one, or the server-generated
     *                           room for VIRTUAL and BOTH slots
     */
    public AvailabilitySlot toNewSlot(CreateSlotRequest request, Doctor doctor,
                                      String resolvedMeetingUrl) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, request.startAt(), request.endAt(),
                request.sessionType());
        slot.setLocationAddress(request.locationAddress());
        slot.setMeetingUrl(resolvedMeetingUrl);
        return slot;
    }

    /**
     * Applies a partial slot edit; null components leave the current value unchanged. The service
     * must first reject time or sessionType changes while an active appointment exists (API 3.4.12).
     */
    public void applySlotUpdate(AvailabilitySlot slot, UpdateSlotRequest request) {
        if (request.startAt() != null) {
            slot.setStartAt(request.startAt());
        }
        if (request.endAt() != null) {
            slot.setEndAt(request.endAt());
        }
        if (request.sessionType() != null) {
            slot.setSessionType(request.sessionType());
        }
        if (request.locationAddress() != null) {
            slot.setLocationAddress(request.locationAddress());
        }
        if (request.meetingUrl() != null) {
            slot.setMeetingUrl(request.meetingUrl());
        }
        if (request.isOpen() != null) {
            slot.setOpen(request.isOpen());
        }
    }
}
