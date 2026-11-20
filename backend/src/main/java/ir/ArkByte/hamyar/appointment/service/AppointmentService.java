package ir.ArkByte.hamyar.appointment.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentRemindersRequest;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceMethod;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.RescheduleAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ShareSummaryRequest;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.repository.AiAssessmentRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.doctor.service.SlotTypes;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.FamilyNotificationService;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.reminder.api.dto.ReminderResponse;
import ir.ArkByte.hamyar.reminder.domain.Reminder;
import ir.ArkByte.hamyar.reminder.domain.ReminderSource;
import ir.ArkByte.hamyar.reminder.domain.ReminderStatus;
import ir.ArkByte.hamyar.reminder.domain.ReminderType;
import ir.ArkByte.hamyar.reminder.mapper.ReminderMapper;
import ir.ArkByte.hamyar.reminder.repository.ReminderRepository;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Appointment lifecycle (Sprint 3: 3.4.14-3.4.15, 3.5.1-3.5.8, 3.5.11; FR-06).
 *
 * <p>Booking runs in one transaction that locks the slot row ({@code SELECT ... FOR UPDATE}),
 * re-validates it, inserts the appointment, the virtual session row and the appointment reminders,
 * and notifies both parties. The database exclusion constraints stay the final guard, so a lost
 * race surfaces as {@code 409 BIZ-002} rather than a duplicate booking.</p>
 */
@Service
@Transactional(readOnly = true)
public class AppointmentService {

    private static final List<AppointmentStatus> ACTIVE_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED);

    /** Documented default reminder offsets, in minutes (API 3.5.2). */
    private static final List<Integer> DEFAULT_REMINDER_OFFSETS = List.of(1440, 60);

    private static final String RESCHEDULED_REASON = "RESCHEDULED";

    private final AppointmentRepository appointmentRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final AiAssessmentRepository assessmentRepository;
    private final ReminderRepository reminderRepository;
    private final AppointmentMapper appointmentMapper;
    private final ReminderMapper reminderMapper;
    private final MeetingUrlGenerator meetingUrlGenerator;
    private final NotificationService notificationService;
    private final FamilyNotificationService familyNotificationService;
    private final SessionService sessionService;
    private final AuditService auditService;
    private final Clock clock;
    private final ZoneId zone;

    public AppointmentService(AppointmentRepository appointmentRepository,
                              AvailabilitySlotRepository slotRepository,
                              DoctorRepository doctorRepository,
                              UserRepository userRepository,
                              AiAssessmentRepository assessmentRepository,
                              ReminderRepository reminderRepository,
                              AppointmentMapper appointmentMapper,
                              ReminderMapper reminderMapper,
                              MeetingUrlGenerator meetingUrlGenerator,
                              NotificationService notificationService,
                              FamilyNotificationService familyNotificationService,
                              SessionService sessionService,
                              AuditService auditService,
                              Clock clock, ZoneId zone) {
        this.appointmentRepository = appointmentRepository;
        this.slotRepository = slotRepository;
        this.doctorRepository = doctorRepository;
        this.userRepository = userRepository;
        this.assessmentRepository = assessmentRepository;
        this.reminderRepository = reminderRepository;
        this.appointmentMapper = appointmentMapper;
        this.reminderMapper = reminderMapper;
        this.meetingUrlGenerator = meetingUrlGenerator;
        this.notificationService = notificationService;
        this.familyNotificationService = familyNotificationService;
        this.sessionService = sessionService;
        this.auditService = auditService;
        this.clock = clock;
        this.zone = zone;
    }

    /** Sprint 3: POST /appointments/preview - validated summary with no side effects. */
    public AppointmentPreviewResponse preview(Long userId, AppointmentPreviewRequest request) {
        AvailabilitySlot slot = requireSlot(request.slotId());
        Doctor doctor = requireSlotDoctor(slot, request.doctorId());
        ConsultationType sessionType = resolveType(slot, request.sessionType());
        requireBookable(slot, clock.instant());
        return appointmentMapper.toPreview(doctor, slot, sessionType, attendanceOf(slot, sessionType),
                false, DEFAULT_REMINDER_OFFSETS, false);
    }

    /** Sprint 3: POST /appointments - the final booking (locked slot, reminders, notifications). */
    @Transactional
    public BookAppointmentResponse book(Long userId, BookAppointmentRequest request) {
        User patient = requireUser(userId);
        AvailabilitySlot slot = slotRepository.findByIdForUpdate(request.slotId())
                .orElseThrow(() -> new ResourceNotFoundException("بازه انتخاب‌شده یافت نشد"));
        requireSlotDoctor(slot, request.doctorId());
        ConsultationType sessionType = resolveType(slot, request.sessionType());

        Instant now = clock.instant();
        requireBookable(slot, now);
        if (appointmentRepository.existsPatientOverlap(patient.getId(), ACTIVE_STATUSES,
                slot.getStartAt(), slot.getEndAt())) {
            throw ConflictException.overlap("شما در این بازه نوبت فعال دیگری دارید");
        }
        AiAssessment assessment = requireOwnAssessment(userId, request.assessmentId());

        Appointment appointment = appointmentMapper.toNewAppointmentFromSlot(patient, slot, sessionType,
                assessment, Boolean.TRUE.equals(request.shareSummaryWithDoctor()));
        Appointment saved = appointmentRepository.save(appointment);
        sessionService.openIfVirtual(saved);

        List<Reminder> reminders = createAppointmentReminders(saved, request.reminderOffsetsMinutes(),
                Boolean.TRUE.equals(request.notifyFamily()), now);
        notifyBooked(saved);
        auditService.recordActor(userId);

        List<Long> reminderIds = reminders.stream().map(Reminder::getId).toList();
        return appointmentMapper.toBookResponse(saved, reminderIds);
    }

    /** Sprint 3: GET /appointments - the caller's own appointments. */
    public PageResponse<AppointmentSummaryResponse> listOwn(Long userId,
                                                            Collection<AppointmentStatus> statuses,
                                                            Instant from, Instant to,
                                                            Pageable pageable) {
        Page<Appointment> page = appointmentRepository.findPatientAppointments(userId,
                statuses == null || statuses.isEmpty() ? null : statuses, from, to, pageable);
        return PageMapper.toPageResponse(page, appointment -> appointmentMapper.toSummary(appointment, false));
    }

    /** Sprint 3: GET /doctors/me/appointments - the doctor's schedule. */
    public PageResponse<AppointmentSummaryResponse> listForDoctor(Long userId, AppointmentStatus status,
                                                                  ConsultationType sessionType,
                                                                  LocalDate date, Pageable pageable) {
        Doctor doctor = requireDoctorProfile(userId);
        Instant dayStart = date == null ? null : date.atStartOfDay(zone).toInstant();
        Instant dayEnd = date == null ? null : date.plusDays(1).atStartOfDay(zone).toInstant();
        Page<Appointment> page = appointmentRepository.findDoctorAppointments(doctor.getId(), status,
                sessionType, dayStart, dayEnd, pageable);
        return PageMapper.toPageResponse(page, appointment -> appointmentMapper.toSummary(appointment, true));
    }

    /** Sprint 3: GET /appointments/{id} - details for one of the two parties. */
    public AppointmentResponse get(Long userId, Long appointmentId) {
        return view(requireParty(appointmentId, userId), userId);
    }

    /**
     * Sprint 3: PATCH /appointments/{id}/reschedule - the old appointment is cancelled with the
     * {@code RESCHEDULED} reason and a replacement is booked on the new slot (ERD D7).
     */
    @Transactional
    public AppointmentResponse reschedule(Long userId, Long appointmentId,
                                          RescheduleAppointmentRequest request) {
        Appointment previous = requireParty(appointmentId, userId);
        Instant now = clock.instant();
        requireReschedulable(previous, now);

        AvailabilitySlot slot = slotRepository.findByIdForUpdate(request.slotId())
                .orElseThrow(() -> new ResourceNotFoundException("بازه انتخاب‌شده یافت نشد"));
        if (!slot.getDoctor().getId().equals(previous.getDoctor().getId())) {
            throw new BusinessRuleViolationException("بازه انتخاب‌شده متعلق به این پزشک نیست");
        }
        ConsultationType requested = request.sessionType() == null
                ? previous.getSessionType() : request.sessionType();
        ConsultationType sessionType = resolveType(slot, requested);
        requireBookable(slot, now);
        if (appointmentRepository.existsPatientOverlap(previous.getPatient().getId(),
                ACTIVE_STATUSES, slot.getStartAt(), slot.getEndAt())) {
            throw ConflictException.overlap("شما در این بازه نوبت فعال دیگری دارید");
        }

        List<Reminder> oldReminders = reminderRepository
                .findByAppointmentIdAndSource(previous.getId(), ReminderSource.APPOINTMENT);
        List<Integer> offsets = oldReminders.stream()
                .map(reminder -> (int) Math.max(0,
                        java.time.Duration.between(reminder.getRemindAt(), previous.getStartAt()).toMinutes()))
                .distinct()
                .toList();
        boolean notifyFamily = oldReminders.stream().anyMatch(Reminder::isNotifyFamily);

        User actor = requireUser(userId);
        appointmentMapper.applyCancellation(previous, new CancelAppointmentRequest(RESCHEDULED_REASON),
                actor, now);
        appointmentRepository.save(previous);
        cancelAppointmentReminders(previous);
        sessionService.end(previous, VirtualSessionStatus.CANCELLED);

        Appointment replacement = appointmentMapper.toRescheduledAppointment(previous, slot, sessionType);
        Appointment saved = appointmentRepository.save(replacement);
        sessionService.openIfVirtual(saved);
        createAppointmentReminders(saved, offsets.isEmpty() ? null : offsets, notifyFamily, now);

        notifyBoth(saved, NotificationType.APPOINTMENT_RESCHEDULED, "نوبت جابه‌جا شد",
                "نوبت شما به زمان جدید منتقل شد.");
        auditService.recordActor(userId);
        return view(saved, userId);
    }

    /** Sprint 3: PATCH /appointments/{id}/cancel - allowed while active and before the start. */
    @Transactional
    public AppointmentResponse cancel(Long userId, Long appointmentId,
                                      CancelAppointmentRequest request) {
        Appointment appointment = requireParty(appointmentId, userId);
        Instant now = clock.instant();
        if (!ACTIVE_STATUSES.contains(appointment.getStatus())
                || !appointment.getStartAt().isAfter(now)) {
            throw ConflictException.invalidState("این نوبت قابل لغو نیست");
        }
        User actor = requireUser(userId);
        appointmentMapper.applyCancellation(appointment, request == null
                ? new CancelAppointmentRequest(null) : request, actor, now);
        appointmentRepository.save(appointment);
        cancelAppointmentReminders(appointment);
        sessionService.end(appointment, VirtualSessionStatus.CANCELLED);
        releaseGeneratedRoom(appointment);

        notifyBoth(appointment, NotificationType.APPOINTMENT_CANCELLED, "نوبت لغو شد",
                "نوبت روز " + appointment.getStartAt() + " لغو شد.");
        auditService.recordActor(userId);
        return view(appointment, userId);
    }

    /** Sprint 3: PATCH /appointments/{id}/complete - doctor only, after the start time. */
    @Transactional
    public AppointmentResponse complete(Long userId, Long appointmentId) {
        Appointment appointment = appointmentRepository
                .findByIdAndDoctorUserId(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        Instant now = clock.instant();
        if (appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            throw ConflictException.invalidState("فقط نوبت تاییدشده قابل تکمیل است");
        }
        if (appointment.getStartAt().isAfter(now)) {
            throw new BusinessRuleViolationException("پیش از زمان شروع نوبت نمی‌توان آن را تکمیل کرد");
        }
        appointment.setStatus(AppointmentStatus.COMPLETED);
        appointmentRepository.save(appointment);
        sessionService.end(appointment, VirtualSessionStatus.COMPLETED);

        notificationService.notify(appointment.getPatient(), NotificationType.APPOINTMENT_COMPLETED,
                "ویزیت تکمیل شد", "ویزیت شما ثبت شد. می‌توانید نظر خود را ثبت کنید.",
                NotificationEntityType.APPOINTMENT, appointment.getId());
        auditService.recordActor(userId);
        return appointmentMapper.toDoctorView(appointment);
    }

    /** Sprint 3: PUT /appointments/{id}/share-summary - patient-side assessment consent. */
    @Transactional
    public AppointmentResponse shareSummary(Long userId, Long appointmentId,
                                            ShareSummaryRequest request) {
        Appointment appointment = appointmentRepository.findByIdAndPatientId(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw ConflictException.invalidState("نوبت لغوشده قابل به‌روزرسانی نیست");
        }
        AiAssessment assessment = requireOwnAssessment(userId, request.assessmentId());
        appointmentMapper.applyShareSummary(appointment, assessment, request.shareSummaryWithDoctor());
        return appointmentMapper.toPatientView(appointmentRepository.save(appointment));
    }

    /**
     * Sprint 3: PUT /appointments/{id}/reminders - replaces the appointment reminder rows
     * ({@code source=APPOINTMENT}) with the requested offsets.
     */
    @Transactional
    public List<ReminderResponse> updateReminders(Long userId, Long appointmentId,
                                                  AppointmentRemindersRequest request) {
        Appointment appointment = appointmentRepository.findByIdAndPatientId(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        Instant now = clock.instant();
        if (!ACTIVE_STATUSES.contains(appointment.getStatus())) {
            throw ConflictException.invalidState("این نوبت فعال نیست");
        }
        cancelAppointmentReminders(appointment);
        List<Reminder> created = createAppointmentReminders(appointment, request.offsetsMinutes(),
                Boolean.TRUE.equals(request.notifyFamily()), now);
        return created.stream().map(reminder -> reminderMapper.toResponse(reminder, now)).toList();
    }

    /** Sprint 3: GET /doctors/me/appointments/{id}/patient-summary lives in the shared service. */
    Appointment requireParty(Long appointmentId, Long userId) {
        return appointmentRepository.findByIdForParty(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
    }

    private AppointmentResponse view(Appointment appointment, Long userId) {
        boolean doctor = appointment.getDoctor().getUser().getId().equals(userId);
        return doctor ? appointmentMapper.toDoctorView(appointment)
                : appointmentMapper.toPatientView(appointment);
    }

    private AvailabilitySlot requireSlot(Long slotId) {
        return slotRepository.findById(slotId)
                .orElseThrow(() -> new ResourceNotFoundException("بازه انتخاب‌شده یافت نشد"));
    }

    /** A slot always belongs to exactly one doctor; a mismatch is a client error, not a 404. */
    private Doctor requireSlotDoctor(AvailabilitySlot slot, Long doctorId) {
        Doctor doctor = slot.getDoctor();
        if (doctorId != null && !doctor.getId().equals(doctorId)) {
            throw new BusinessRuleViolationException("بازه انتخاب‌شده متعلق به این پزشک نیست");
        }
        if (doctor.getVerificationStatus() != DoctorVerificationStatus.VERIFIED) {
            throw new ForbiddenOperationException("این پزشک هنوز تایید نشده است");
        }
        if (!doctor.isAcceptingBookings()) {
            throw new BusinessRuleViolationException("این پزشک در حال حاضر نوبت نمی‌پذیرد");
        }
        return doctor;
    }

    /**
     * The concrete consultation type of a booking: a {@code BOTH} slot needs an explicit choice, a
     * typed slot fixes it and rejects a conflicting request ({@code 422 BIZ-010}).
     */
    private ConsultationType resolveType(AvailabilitySlot slot, ConsultationType requested) {
        SlotSessionType slotType = slot.getSessionType();
        if (slotType == SlotSessionType.BOTH) {
            if (requested == null) {
                throw new BusinessRuleViolationException("نوع جلسه را انتخاب کنید");
            }
            return requested;
        }
        if (requested != null && !SlotTypes.accepts(slotType, requested)) {
            throw new BusinessRuleViolationException("نوع جلسه با این بازه سازگار نیست");
        }
        return SlotTypes.concreteOf(slotType);
    }

    private void requireBookable(AvailabilitySlot slot, Instant now) {
        if (!slot.isOpen()) {
            throw new BusinessRuleViolationException("این بازه بسته شده است");
        }
        if (!slot.getStartAt().isAfter(now)) {
            throw new BusinessRuleViolationException("زمان این بازه گذشته است");
        }
        if (appointmentRepository.existsBySlotIdAndStatusIn(slot.getId(), ACTIVE_STATUSES)) {
            throw ConflictException.slotTaken();
        }
    }

    private void requireReschedulable(Appointment appointment, Instant now) {
        if (!ACTIVE_STATUSES.contains(appointment.getStatus())) {
            throw ConflictException.invalidState("این نوبت قابل جابه‌جایی نیست");
        }
        if (!appointment.getStartAt().isAfter(now)) {
            throw ConflictException.invalidState("نوبت شروع‌شده قابل جابه‌جایی نیست");
        }
    }

    private AttendanceResponse attendanceOf(AvailabilitySlot slot, ConsultationType sessionType) {
        if (sessionType == ConsultationType.VIRTUAL) {
            return new AttendanceResponse(AttendanceMethod.VIDEO, null,
                    slot.getStartAt().minus(java.time.Duration.ofMinutes(15)));
        }
        return new AttendanceResponse(AttendanceMethod.IN_PERSON, slot.getLocationAddress(), null);
    }

    /** Only the caller's own assessment may be linked ({@code 422} otherwise, API 3.5.2). */
    private AiAssessment requireOwnAssessment(Long userId, Long assessmentId) {
        if (assessmentId == null) {
            return null;
        }
        return assessmentRepository.findByIdAndUserId(assessmentId, userId)
                .orElseThrow(() -> new BusinessRuleViolationException(
                        "ارزیابی انتخاب‌شده متعلق به شما نیست"));
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
    }

    private Doctor requireDoctorProfile(Long userId) {
        return doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("پروفایل پزشک یافت نشد"));
    }

    /**
     * Creates the appointment reminder rows (ERD D12): {@code source=APPOINTMENT},
     * {@code type=APPOINTMENT}, one per offset, skipping offsets that already lie in the past.
     */
    private List<Reminder> createAppointmentReminders(Appointment appointment, List<Integer> offsets,
                                                      boolean notifyFamily, Instant now) {
        List<Integer> effective = offsets == null || offsets.isEmpty()
                ? DEFAULT_REMINDER_OFFSETS : offsets;
        List<Reminder> created = new ArrayList<>();
        for (Integer minutes : effective.stream().distinct().toList()) {
            Instant remindAt = appointment.getStartAt()
                    .minus(java.time.Duration.ofMinutes(minutes.longValue()));
            if (!remindAt.isAfter(now)) {
                continue;
            }
            Reminder reminder = new Reminder(appointment.getPatient(),
                    "یادآوری نوبت " + appointment.getDoctor().getUser().getFullName());
            reminder.setAppointment(appointment);
            reminder.setRemindAt(remindAt);
            reminder.setReminderType(ReminderType.APPOINTMENT);
            reminder.setSource(ReminderSource.APPOINTMENT);
            reminder.setStatus(ReminderStatus.CONFIRMED);
            reminder.setConfirmedAt(now);
            reminder.setNotifyFamily(notifyFamily);
            created.add(reminderRepository.save(reminder));
        }
        return created;
    }

    /** Cancels (never deletes) the appointment reminder rows so the delivery history stays honest. */
    private void cancelAppointmentReminders(Appointment appointment) {
        reminderRepository.findByAppointmentIdAndSource(appointment.getId(), ReminderSource.APPOINTMENT)
                .stream()
                .filter(reminder -> reminder.getStatus() == ReminderStatus.CONFIRMED)
                .forEach(reminder -> {
                    reminder.setStatus(ReminderStatus.CANCELLED);
                    reminderRepository.save(reminder);
                });
    }

    /**
     * A cancelled virtual appointment gets a fresh room so a rebooked patient never receives the
     * previous join URL (NFR-04, API 3.5.10).
     */
    private void releaseGeneratedRoom(Appointment appointment) {
        if (appointment.getSessionType() != ConsultationType.VIRTUAL) {
            return;
        }
        AvailabilitySlot slot = appointment.getSlot();
        if (meetingUrlGenerator.isGenerated(slot.getMeetingUrl())) {
            slot.setMeetingUrl(meetingUrlGenerator.generate());
            slotRepository.save(slot);
        }
    }

    private void notifyBooked(Appointment appointment) {
        notificationService.notify(appointment.getPatient(), NotificationType.APPOINTMENT_BOOKED,
                "نوبت ثبت شد", "نوبت شما با " + appointment.getDoctor().getUser().getFullName()
                        + " ثبت شد.", NotificationEntityType.APPOINTMENT, appointment.getId());
        notificationService.notify(appointment.getDoctor().getUser(),
                NotificationType.APPOINTMENT_BOOKED, "نوبت جدید",
                "نوبت جدیدی برای شما ثبت شد.", NotificationEntityType.APPOINTMENT,
                appointment.getId());
        // Phase 4: the same event reaches the eligible family contacts by email.
        familyNotificationService.notifyAppointment(appointment, NotificationType.APPOINTMENT_BOOKED);
    }

    private void notifyBoth(Appointment appointment, NotificationType type, String title, String body) {
        notificationService.notify(appointment.getPatient(), type, title, body,
                NotificationEntityType.APPOINTMENT, appointment.getId());
        notificationService.notify(appointment.getDoctor().getUser(), type, title, body,
                NotificationEntityType.APPOINTMENT, appointment.getId());
        familyNotificationService.notifyAppointment(appointment, type);
    }
}
