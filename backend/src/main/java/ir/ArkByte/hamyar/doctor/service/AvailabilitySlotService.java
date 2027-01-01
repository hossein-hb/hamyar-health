package ir.ArkByte.hamyar.doctor.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentExpiryLockService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsRequest;
import ir.ArkByte.hamyar.doctor.api.dto.BulkCreateSlotsResponse;
import ir.ArkByte.hamyar.doctor.api.dto.CreateSlotRequest;
import ir.ArkByte.hamyar.doctor.api.dto.DoctorSlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotQueryParams;
import ir.ArkByte.hamyar.doctor.api.dto.SlotResponse;
import ir.ArkByte.hamyar.doctor.api.dto.SlotStatus;
import ir.ArkByte.hamyar.doctor.api.dto.UpdateSlotRequest;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.mapper.DoctorMapper;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotSpecifications;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.repository.AddressRepository;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.config.SelfHostedJitsiProperties;
import ir.ArkByte.hamyar.video.service.SelfHostedJitsiRoomService;

/**
 * Availability slots published by doctors (Sprint 3: 3.4.4, 3.4.5, 3.4.9-3.4.13; FR-04).
 *
 * <p>Only a {@code VERIFIED} doctor may publish availability ({@code 403 AUTH-011}), and an open
 * window never overlaps another open window of the same doctor ({@code 409 BIZ-003}, API 3.4.9).
 * A slot referenced by any appointment is immutable in its time and session type and cannot be
 * deleted (API 3.4.12, 3.4.13), which keeps a booked appointment self-consistent.</p>
 */
@Service
@Transactional(readOnly = true)
public class AvailabilitySlotService {

    /** Statuses that keep a slot busy: PENDING, CONFIRMED and PENDING_PAYMENT hold the window. */
    private static final List<AppointmentStatus> ACTIVE_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED,
                    AppointmentStatus.PENDING_PAYMENT);

    /** Default window of the public slot list when the caller sent no {@code to}. */
    private static final int DEFAULT_PUBLIC_WINDOW_DAYS = 14;

    /** Safety cap for the recurring generator; a longer range is a client mistake. */
    private static final int MAX_BULK_RANGE_DAYS = 366;

    /** Default horizon of the recurring generator when {@code effectiveTo} is omitted. */
    private static final int DEFAULT_BULK_WEEKS = 4;

    /** Candidate window read for next-available, so booked slots can be skipped. */
    private static final int FREE_CANDIDATE_PAGE = 20;

    private final AvailabilitySlotRepository slotRepository;
    private final DoctorRepository doctorRepository;
    private final AddressRepository addressRepository;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentExpiryLockService appointmentExpiryLockService;
    private final DoctorMapper doctorMapper;
    private final MeetingUrlGenerator meetingUrlGenerator;
    private final JaasProperties jaasProperties;
    private final SelfHostedJitsiProperties selfHostedJitsiProperties;
    private final SelfHostedJitsiRoomService selfHostedJitsiRoomService;
    private final Clock clock;
    private final ZoneId zone;

    public AvailabilitySlotService(AvailabilitySlotRepository slotRepository,
                                   DoctorRepository doctorRepository,
                                   AddressRepository addressRepository,
                                   AppointmentRepository appointmentRepository,
                                   AppointmentExpiryLockService appointmentExpiryLockService,
                                   DoctorMapper doctorMapper,
                                   MeetingUrlGenerator meetingUrlGenerator,
                                   JaasProperties jaasProperties,
                                   SelfHostedJitsiProperties selfHostedJitsiProperties,
                                   SelfHostedJitsiRoomService selfHostedJitsiRoomService,
                                   Clock clock, ZoneId zone) {
        this.slotRepository = slotRepository;
        this.doctorRepository = doctorRepository;
        this.addressRepository = addressRepository;
        this.appointmentRepository = appointmentRepository;
        this.appointmentExpiryLockService = appointmentExpiryLockService;
        this.doctorMapper = doctorMapper;
        this.meetingUrlGenerator = meetingUrlGenerator;
        this.jaasProperties = jaasProperties;
        this.selfHostedJitsiProperties = selfHostedJitsiProperties;
        this.selfHostedJitsiRoomService = selfHostedJitsiRoomService;
        this.clock = clock;
        this.zone = zone;
    }

    /** Sprint 3: POST /doctors/me/slots - publish a single window. */
    @Transactional
    public DoctorSlotResponse create(Long userId, CreateSlotRequest request) {
        Doctor doctor = requireVerifiedDoctor(userId);
        Instant now = clock.instant();
        if (!request.endAt().isAfter(request.startAt())) {
            throw new BusinessRuleViolationException("پایان بازه باید بعد از شروع آن باشد");
        }
        if (!request.startAt().isAfter(now)) {
            throw new BusinessRuleViolationException("زمان شروع بازه باید در آینده باشد");
        }
        if (slotRepository.existsOpenOverlapping(doctor.getId(), request.startAt(), request.endAt())) {
            throw ConflictException.overlap("این بازه با یکی از بازه‌های باز شما هم‌پوشانی دارد");
        }
        String meetingUrl = resolveMeetingUrl(request.sessionType(), request.meetingUrl());
        rejectVirtualAddressFields(request.sessionType(), request.addressId(),
                request.locationAddress());
        Address address = request.addressId() == null ? null
                : requireOwnedAddress(doctor.getId(), request.addressId());
        AvailabilitySlot slot = doctorMapper.toNewSlot(request, doctor, meetingUrl);
        applyAddressSnapshot(slot, address);
        requireAddressText(slot.getSessionType(), slot.getLocationAddress());
        return doctorMapper.toDoctorSlotResponse(slotRepository.save(slot), true, null);
    }

    /**
     * Sprint 3: POST /doctors/me/slots/bulk - repeat a weekly window between {@code effectiveFrom}
     * and {@code effectiveTo} (defaults to four weeks).
     *
     * <p>Windows overlapping an existing slot of the doctor, and windows already in the past, are
     * skipped rather than failing the whole batch; only true overlaps are reported back (API
     * 3.4.10 {@code skippedConflicts}).</p>
     */
    @Transactional
    public BulkCreateSlotsResponse bulkCreate(Long userId, BulkCreateSlotsRequest request) {
        Doctor doctor = requireVerifiedDoctor(userId);
        Instant now = clock.instant();
        rejectVirtualAddressFields(request.sessionType(), request.addressId(),
                request.locationAddress());
        Address address = request.addressId() == null ? null
                : requireOwnedAddress(doctor.getId(), request.addressId());
        String snapshot = address == null ? null : address.toSingleLine();
        requireAddressText(request.sessionType(),
                address != null ? snapshot : request.locationAddress());

        LocalDate from = request.effectiveFrom();
        LocalDate to = request.effectiveTo() == null
                ? from.plusWeeks(DEFAULT_BULK_WEEKS) : request.effectiveTo();
        if (to.isBefore(from)) {
            throw new BusinessRuleViolationException("پایان بازه تکرار نباید قبل از شروع آن باشد");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_BULK_RANGE_DAYS) {
            throw new BusinessRuleViolationException("بازه تکرار حداکثر می‌تواند یک سال باشد");
        }

        Duration length = Duration.between(request.startTime(), request.endTime());
        List<Instant> candidates = weeklyStarts(request, from, to);
        if (candidates.isEmpty()) {
            return doctorMapper.toBulkCreateResponse(0, 0);
        }

        Instant rangeStart = candidates.getFirst();
        Instant rangeEnd = candidates.getLast().plus(length);
        List<AvailabilitySlot> occupied = new ArrayList<>(
                slotRepository.findOverlapping(doctor.getId(), rangeStart, rangeEnd));
        String meetingUrl = resolveMeetingUrl(request.sessionType(), request.meetingUrl());

        List<AvailabilitySlot> created = new ArrayList<>();
        int skipped = 0;
        for (Instant start : candidates) {
            Instant end = start.plus(length);
            if (!start.isAfter(now)) {
                continue; // the recurring window already passed; nothing to publish
            }
            if (overlapsAny(occupied, start, end)) {
                skipped++;
                continue;
            }
            CreateSlotRequest single = new CreateSlotRequest(start, end, request.sessionType(),
                    request.addressId(), request.locationAddress(), request.meetingUrl());
            AvailabilitySlot slot = doctorMapper.toNewSlot(single, doctor, meetingUrl);
            if (address != null) {
                slot.setAddress(address);
                slot.setLocationAddress(snapshot);
            }
            created.add(slot);
            occupied.add(slot);
        }
        slotRepository.saveAll(created);
        return doctorMapper.toBulkCreateResponse(created.size(), skipped);
    }

    /**
     * Sprint 3: GET /doctors/{id}/slots (API 3.4.4).
     *
     * <p>Without {@code includeUnavailable} only the bookable windows are returned, which is the
     * original contract. With it, every window of the asked range is returned together with its
     * {@link SlotStatus}, so a booking screen can list a booked, closed or past window as
     * non-selectable instead of hiding it.</p>
     */
    public PageResponse<SlotResponse> listPublicSlots(Long doctorId, SlotQueryParams params,
                                                      boolean includeUnavailable, Pageable pageable) {
        Doctor doctor = doctorRepository.findByIdAndVerificationStatus(doctorId,
                        DoctorVerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException("پزشک یافت نشد"));
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone);
        LocalDate from = params == null || params.from() == null ? today : params.from();
        LocalDate to = params == null || params.to() == null
                ? from.plusDays(DEFAULT_PUBLIC_WINDOW_DAYS) : params.to();

        Instant windowStart = from.atStartOfDay(zone).toInstant();
        Instant windowEnd = to.plusDays(1).atStartOfDay(zone).toInstant();
        SlotSessionType requestedType = params == null ? null : SlotTypes.of(params.sessionType());

        Page<AvailabilitySlot> slots = slotRepository.findAll(
                includeUnavailable
                        ? AvailabilitySlotSpecifications.every(doctor.getId(), windowStart, windowEnd,
                                requestedType)
                        : AvailabilitySlotSpecifications.open(doctor.getId(), windowStart, windowEnd,
                                requestedType, now),
                pageable);
        return PageMapper.toPageResponse(slots,
                slot -> doctorMapper.toSlotResponse(slot, statusOf(slot, now)));
    }

    /** Sprint 3: GET /doctors/me/slots - own slots, with the meeting URL and booking state. */
    public PageResponse<DoctorSlotResponse> listOwnSlots(Long userId, SlotQueryParams params,
                                                        boolean onlyOpen, Pageable pageable) {
        Doctor doctor = requireDoctor(userId);
        Instant now = clock.instant();
        Instant from = params == null || params.from() == null
                ? null : params.from().atStartOfDay(zone).toInstant();
        Instant to = params == null || params.to() == null
                ? null : params.to().plusDays(1).atStartOfDay(zone).toInstant();

        Page<AvailabilitySlot> slots = slotRepository.findAll(
                AvailabilitySlotSpecifications.ownedBy(doctor.getId(), from, to, onlyOpen), pageable);
        return PageMapper.toPageResponse(slots, slot -> {
            boolean free = isFree(slot.getId(), now);
            return doctorMapper.toDoctorSlotResponse(slot, free, null);
        });
    }

    /**
     * Sprint 3: GET /doctors/{id}/next-available - the earliest open slot of the requested session
     * type, or empty so the controller answers {@code 204} (API 3.4.5).
     */
    public Optional<SlotResponse> nextAvailable(Long doctorId, ir.ArkByte.hamyar.appointment.domain.ConsultationType sessionType) {
        doctorRepository.findByIdAndVerificationStatus(doctorId, DoctorVerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException("پزشک یافت نشد"));
        Instant now = clock.instant();
        List<AvailabilitySlot> candidates = slotRepository.findNextOpen(doctorId, now,
                SlotTypes.serving(sessionType), PageRequest.of(0, FREE_CANDIDATE_PAGE));
        return candidates.stream()
                .filter(slot -> isFree(slot.getId(), now))
                .findFirst()
                .map(slot -> doctorMapper.toSlotResponse(slot, SlotStatus.AVAILABLE));
    }

    /** Sprint 3: PUT /doctors/me/slots/{slotId} - partial edit of an own slot. */
    @Transactional
    public DoctorSlotResponse update(Long userId, Long slotId, UpdateSlotRequest request) {
        Instant now = clock.instant();
        // Lock the owned slot row before touching its holds; the booking path takes the same slot
        // lock before the ordered expiry lock, so a concurrent edit and booking are serialised.
        AvailabilitySlot slot = slotRepository.findByIdAndDoctorUserIdForUpdate(slotId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("بازه یافت نشد"));
        // Release a due unpaid hold so an expired deadline never locks the slot forever.
        appointmentExpiryLockService.expireDue(slotId, null, null, now);

        Instant startAt = request.startAt() == null ? slot.getStartAt() : request.startAt();
        Instant endAt = request.endAt() == null ? slot.getEndAt() : request.endAt();
        SlotSessionType sessionType = request.sessionType() == null
                ? slot.getSessionType() : request.sessionType();
        if (!endAt.isAfter(startAt)) {
            throw new BusinessRuleViolationException("پایان بازه باید بعد از شروع آن باشد");
        }

        boolean active = isActive(slotId, now);
        boolean structuralChange = !startAt.equals(slot.getStartAt())
                || !endAt.equals(slot.getEndAt())
                || sessionType != slot.getSessionType();
        if (active && structuralChange) {
            throw ConflictException.invalidState(
                    "این بازه نوبت فعال دارد؛ زمان و نوع جلسه قابل تغییر نیست");
        }
        if (sessionType == SlotSessionType.VIRTUAL && request.addressId() != null) {
            throw new BusinessRuleViolationException("برای جلسه مجازی، آدرس محل نباید انتخاب شود");
        }
        Address address = request.addressId() == null ? null
                : requireOwnedAddress(slot.getDoctor().getId(), request.addressId());
        if (!active && (request.startAt() != null || request.endAt() != null)
                && !startAt.isAfter(now)) {
            throw new BusinessRuleViolationException("زمان شروع بازه باید در آینده باشد");
        }
        boolean willBeOpen = request.isOpen() == null ? slot.isOpen() : request.isOpen();
        if (willBeOpen && overlapsAnotherOpenSlot(slotId, slot.getDoctor().getId(), startAt, endAt)) {
            throw ConflictException.overlap("این بازه با یکی از بازه‌های باز شما هم‌پوشانی دارد");
        }

        String managedRoom = selfHostedJitsiProperties.isEnabled()
                ? selfHostedJitsiRoomService.roomOf(slot.getMeetingUrl()) : null;
        boolean changesManagedRoom = managedRoom != null
                && (sessionType == SlotSessionType.IN_PERSON
                    || (request.meetingUrl() != null
                        && !request.meetingUrl().equals(slot.getMeetingUrl())));
        if (changesManagedRoom) {
            throw new BusinessRuleViolationException(
                    "لینک اتاق Jitsi خودمیزبان قابل حذف یا جایگزینی نیست");
        }

        doctorMapper.applySlotUpdate(slot, request);
        if (sessionType == SlotSessionType.VIRTUAL) {
            slot.setAddress(null);
            slot.setLocationAddress(null);
        } else if (address != null) {
            applyAddressSnapshot(slot, address);
        }
        normalizeDeliveryDetails(slot);
        return doctorMapper.toDoctorSlotResponse(slotRepository.save(slot), !active, null);
    }

    /** Sprint 3: DELETE /doctors/me/slots/{slotId} - a booked slot cannot be removed. */
    @Transactional
    public void delete(Long userId, Long slotId) {
        Instant now = clock.instant();
        AvailabilitySlot slot = slotRepository.findByIdForUpdate(slotId)
                .filter(candidate -> candidate.getDoctor() != null
                        && candidate.getDoctor().getUser() != null
                        && candidate.getDoctor().getUser().getId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("بازه یافت نشد"));
        appointmentExpiryLockService.expireDue(slotId, null, null, now);
        if (isActive(slotId, now)) {
            throw ConflictException.invalidState("این بازه دارای نوبت است و قابل حذف نیست");
        }
        if (appointmentRepository.existsDependentExpiredForSlot(slotId)) {
            throw ConflictException.invalidState(
                    "این بازه دارای نوبت منقضی با سابقه مالی یا رکورد وابسته است و قابل حذف نیست");
        }
        appointmentRepository.deleteExpiredForSlot(slotId);
        if (appointmentRepository.existsBySlotId(slotId)) {
            throw ConflictException.invalidState("این بازه دارای نوبت است و قابل حذف نیست");
        }
        slotRepository.delete(slot);
    }

    /** The caller's doctor profile; the slot endpoints work for pending doctors too. */
    Doctor requireDoctor(Long userId) {
        return doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
    }

    /** Publishing availability is reserved to verified doctors (API 3.4.9, {@code AUTH-011}). */
    private Doctor requireVerifiedDoctor(Long userId) {
        Doctor doctor = requireDoctor(userId);
        if (doctor.getVerificationStatus() != DoctorVerificationStatus.VERIFIED) {
            throw new ForbiddenOperationException("حساب پزشکی شما هنوز تایید نشده است");
        }
        return doctor;
    }

    private boolean isFree(Long slotId, Instant now) {
        return !isActive(slotId, now);
    }

    /**
     * The public state of one window. A past window is reported as such even when it is booked, and
     * a booked future window stays {@code BOOKED} instead of looking merely closed; nothing about
     * the appointment itself (id, patient) is exposed.
     */
    private SlotStatus statusOf(AvailabilitySlot slot, Instant now) {
        if (!slot.getStartAt().isAfter(now)) {
            return SlotStatus.PAST;
        }
        if (isActive(slot.getId(), now)) {
            return SlotStatus.BOOKED;
        }
        return slot.isOpen() ? SlotStatus.AVAILABLE : SlotStatus.UNAVAILABLE;
    }

    private boolean isActive(Long slotId, Instant now) {
        return appointmentRepository.existsActiveBySlotIdAt(slotId, ACTIVE_STATUSES, now);
    }

    /** Resolves a saved address of the doctor; another doctor's address is a 404 (RES-001). */
    private Address requireOwnedAddress(Long doctorId, Long addressId) {
        return addressRepository.findByIdAndDoctorId(addressId, doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("نشانی یافت نشد"));
    }

    /** VIRTUAL slots carry no saved address and no free-text address. */
    private static void rejectVirtualAddressFields(SlotSessionType sessionType, Long addressId,
                                                   String locationAddress) {
        if (sessionType == SlotSessionType.VIRTUAL
                && (addressId != null || locationAddress != null)) {
            throw new BusinessRuleViolationException("برای جلسه مجازی، آدرس محل نباید انتخاب شود");
        }
    }

    /** Stores the saved address and snapshots its text so ck_slots_type_details still holds. */
    private static void applyAddressSnapshot(AvailabilitySlot slot, Address address) {
        if (address == null) {
            return;
        }
        slot.setAddress(address);
        slot.setLocationAddress(address.toSingleLine());
    }

    /** IN_PERSON and BOTH slots need a non-blank address text after resolution. */
    private static void requireAddressText(SlotSessionType sessionType, String locationAddress) {
        if (sessionType != SlotSessionType.VIRTUAL
                && (locationAddress == null || locationAddress.isBlank())) {
            throw new BusinessRuleViolationException("برای جلسه حضوری، آدرس محل لازم است");
        }
    }

    /**
     * The final meeting URL of a slot: none for {@code IN_PERSON}, the requested manual link when
     * present, a freshly generated JaaS room while only JaaS is enabled, and no link while the
     * Self-hosted provider or no provider is enabled so booking can settle the room.
     */
    private String resolveMeetingUrl(SlotSessionType sessionType, String requestedUrl) {
        if (sessionType == SlotSessionType.IN_PERSON) {
            return null;
        }
        if (requestedUrl != null && !requestedUrl.isBlank()) {
            return requestedUrl;
        }
        if (!selfHostedJitsiProperties.isEnabled() && jaasProperties.isEnabled()) {
            return meetingUrlGenerator.generate();
        }
        return null;
    }

    /**
     * Re-validates the merged delivery data after a partial edit: in-person visits need a physical
     * address and carry no room; unsettled virtual slots stay empty outside JaaS mode.
     */
    private void normalizeDeliveryDetails(AvailabilitySlot slot) {
        if (slot.getSessionType() == SlotSessionType.IN_PERSON) {
            slot.setMeetingUrl(null);
        } else if ((slot.getMeetingUrl() == null || slot.getMeetingUrl().isBlank())
                && !selfHostedJitsiProperties.isEnabled() && jaasProperties.isEnabled()) {
            slot.setMeetingUrl(meetingUrlGenerator.generate());
        }
        if (slot.getSessionType() != SlotSessionType.VIRTUAL
                && (slot.getLocationAddress() == null || slot.getLocationAddress().isBlank())) {
            throw new BusinessRuleViolationException("برای جلسه حضوری، آدرس محل لازم است");
        }
    }

    /** Whether another open slot of the doctor (never the edited one) overlaps the window. */
    private boolean overlapsAnotherOpenSlot(Long slotId, Long doctorId, Instant startAt, Instant endAt) {
        return slotRepository.findOverlapping(doctorId, startAt, endAt).stream()
                .anyMatch(other -> other.isOpen() && !other.getId().equals(slotId));
    }

    private static boolean overlapsAny(List<AvailabilitySlot> slots, Instant startAt, Instant endAt) {
        return slots.stream().anyMatch(s -> s.getStartAt().isBefore(endAt) && s.getEndAt().isAfter(startAt));
    }

    /** Every start instant of the requested weekday inside {@code [from, to]}. */
    private List<Instant> weeklyStarts(BulkCreateSlotsRequest request, LocalDate from, LocalDate to) {
        List<Instant> starts = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            if (date.getDayOfWeek().name().substring(0, 3)
                    .equals(request.dayOfWeek().name())) {
                starts.add(date.atTime(request.startTime()).atZone(zone).toInstant());
            }
        }
        return starts;
    }
}
