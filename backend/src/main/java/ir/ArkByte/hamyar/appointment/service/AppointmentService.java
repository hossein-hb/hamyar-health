package ir.ArkByte.hamyar.appointment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPaymentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewRequest;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentPreviewResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AppointmentSummaryResponse;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceMethod;
import ir.ArkByte.hamyar.appointment.api.dto.AttendanceResponse;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.BookAppointmentResponse;
import ir.ArkByte.hamyar.appointment.api.dto.CancelAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.RescheduleAppointmentRequest;
import ir.ArkByte.hamyar.appointment.api.dto.ShareSummaryRequest;
import ir.ArkByte.hamyar.appointment.config.AppointmentPaymentProperties;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.AppointmentSpecifications;
import ir.ArkByte.hamyar.assessment.domain.AiAssessment;
import ir.ArkByte.hamyar.assessment.repository.AiAssessmentRepository;
import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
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
import ir.ArkByte.hamyar.doctor.service.SlotTypes;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialService;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.reminder.service.ReminderService;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.video.config.SelfHostedJitsiProperties;
import ir.ArkByte.hamyar.video.service.JaasRoomService;
import ir.ArkByte.hamyar.video.service.SelfHostedJitsiRoomService;

/**
 * Appointment lifecycle (Sprint 3: 3.4.14-3.4.15, 3.5.1-3.5.8; FR-06).
 *
 * <p>Booking runs in one transaction that locks the slot row ({@code SELECT ... FOR UPDATE}),
 * re-validates it and inserts the appointment in {@code PENDING_PAYMENT} with its price snapshot
 * and payment deadline. The virtual session, reminder and booking notifications start only in
 * {@link #finalizeConfirmation(Appointment)} after the payment confirms the appointment. The
 * database exclusion constraints stay the final guard, so a lost race surfaces as
 * {@code 409 BIZ-002} rather than a duplicate booking.</p>
 *
 * <p>The reminder itself is owned by {@link ReminderService}: it fires at the patient's own lead
 * time, is re-timed on every reschedule and is cancelled with the appointment.</p>
 */
@Service
@Transactional(readOnly = true)
public class AppointmentService {

    private static final List<AppointmentStatus> ACTIVE_STATUSES =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED,
                    AppointmentStatus.PENDING_PAYMENT);

    private static final String RESCHEDULED_REASON = "RESCHEDULED";
    private static final List<PaymentStatus> COLLECTED_PAYMENT_STATUSES = List.of(
            PaymentStatus.APPROVED, PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.REFUNDED);
    private static final String PAYMENT_EXPIRED_MESSAGE = "مهلت پرداخت این نوبت تمام شده است";

    private final AppointmentRepository appointmentRepository;
    private final AppointmentExpiryLockService appointmentExpiryLockService;
    private final AvailabilitySlotRepository slotRepository;
    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final AiAssessmentRepository assessmentRepository;
    private final AppointmentMapper appointmentMapper;
    private final JaasRoomService jaasRoomService;
    private final SelfHostedJitsiProperties selfHostedJitsiProperties;
    private final SelfHostedJitsiRoomService selfHostedJitsiRoomService;
    private final NotificationService notificationService;
    private final ReminderService reminderService;
    private final SessionService sessionService;
    private final AuditService auditService;
    private final CancellationFinancialService cancellationFinancialService;
    private final CommissionPolicyService commissionPolicyService;
    private final PaymentRepository paymentRepository;
    private final AppointmentPaymentProperties paymentProperties;
    private final Clock clock;
    private final ZoneId zone;

    public AppointmentService(AppointmentRepository appointmentRepository,
                              AppointmentExpiryLockService appointmentExpiryLockService,
                              AvailabilitySlotRepository slotRepository,
                              DoctorRepository doctorRepository,
                              UserRepository userRepository,
                              AiAssessmentRepository assessmentRepository,
                              AppointmentMapper appointmentMapper,
                              JaasRoomService jaasRoomService,
                              SelfHostedJitsiProperties selfHostedJitsiProperties,
                              SelfHostedJitsiRoomService selfHostedJitsiRoomService,
                              NotificationService notificationService,
                              ReminderService reminderService,
                              SessionService sessionService,
                              AuditService auditService,
                              CancellationFinancialService cancellationFinancialService,
                              CommissionPolicyService commissionPolicyService,
                              PaymentRepository paymentRepository,
                              AppointmentPaymentProperties paymentProperties,
                              Clock clock, ZoneId zone) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentExpiryLockService = appointmentExpiryLockService;
        this.slotRepository = slotRepository;
        this.doctorRepository = doctorRepository;
        this.userRepository = userRepository;
        this.assessmentRepository = assessmentRepository;
        this.appointmentMapper = appointmentMapper;
        this.jaasRoomService = jaasRoomService;
        this.selfHostedJitsiProperties = selfHostedJitsiProperties;
        this.selfHostedJitsiRoomService = selfHostedJitsiRoomService;
        this.notificationService = notificationService;
        this.reminderService = reminderService;
        this.sessionService = sessionService;
        this.auditService = auditService;
        this.cancellationFinancialService = cancellationFinancialService;
        this.commissionPolicyService = commissionPolicyService;
        this.paymentRepository = paymentRepository;
        this.paymentProperties = paymentProperties;
        this.clock = clock;
        this.zone = zone;
    }

    /** Sprint 3: POST /appointments/preview - validated summary with no side effects. */
    public AppointmentPreviewResponse preview(Long userId, AppointmentPreviewRequest request) {
        AvailabilitySlot slot = requireSlot(request.slotId());
        Doctor doctor = requireSlotDoctor(slot, request.doctorId());
        ConsultationType sessionType = resolveType(slot, request.sessionType());
        requireBookable(slot, clock.instant());
        PriceSnapshot price = priceSnapshot(doctor, sessionType);
        return appointmentMapper.toPreview(doctor, slot, sessionType,
                attendanceOf(slot, sessionType), false,
                reminderService.leadTimeMinutes(userId), price.gross(), "IRT",
                paymentProperties.getPaymentTimeoutMinutes());
    }

    /**
     * Moves a due {@code PENDING_PAYMENT} appointment to {@code EXPIRED}. It does nothing while the
     * payment window is open or for any other status, and repeating it is harmless.
     */
    @Transactional
    public boolean expireIfDue(Appointment appointment, Instant now) {
        if (appointment == null || appointment.getStatus() != AppointmentStatus.PENDING_PAYMENT
                || appointment.getPaymentExpiresAt() == null || now == null
                || now.isBefore(appointment.getPaymentExpiresAt())) {
            return false;
        }
        appointment.expire();
        appointmentRepository.saveAndFlush(appointment);
        return true;
    }

    /**
     * Sprint 3: POST /appointments - books the slot as {@code PENDING_PAYMENT} with a payment
     * deadline. Virtual session, reminder and booking notifications are deferred to
     * {@link #finalizeConfirmation(Appointment)} after payment.
     */
    @Transactional
    public BookAppointmentResponse book(Long userId, BookAppointmentRequest request) {
        User patient = requireUser(userId);
        AvailabilitySlot slot = slotRepository.findByIdForUpdate(request.slotId())
                .orElseThrow(() -> new ResourceNotFoundException("بازه انتخاب‌شده یافت نشد"));
        Doctor doctor = requireSlotDoctor(slot, request.doctorId());
        ConsultationType sessionType = resolveType(slot, request.sessionType());

        Instant now = clock.instant();
        // Expire due holds before the slot and patient checks; the slot row lock keeps this order
        // compatible with concurrent bookings of the same slot.
        appointmentExpiryLockService.expireDue(slot.getId(), patient.getId(), null, now);
        requireBookable(slot, now);
        PriceSnapshot price = priceSnapshot(doctor, sessionType);
        if (appointmentRepository.existsPatientOverlap(patient.getId(), ACTIVE_STATUSES,
                slot.getStartAt(), slot.getEndAt())) {
            throw ConflictException.overlap("شما در این بازه نوبت فعال دیگری دارید");
        }
        AiAssessment assessment = requireOwnAssessment(userId, request.assessmentId());

        Appointment appointment = appointmentMapper.toNewAppointmentFromSlot(patient, slot, sessionType,
                assessment, Boolean.TRUE.equals(request.shareSummaryWithDoctor()));
        appointment.setReason(normalizeReason(request.reason()));
        appointment.setStatus(AppointmentStatus.PENDING_PAYMENT);
        appointment.snapshotFinancials(price.gross(), price.doctorNet(), price.commission(),
                price.rate(), price.policy());
        appointment.setPaymentExpiresAt(now.plus(paymentProperties.paymentTimeout()));
        if (selfHostedJitsiProperties.isEnabled()
                && sessionType == ConsultationType.VIRTUAL) {
            selfHostedJitsiRoomService.roomFor(appointment);
        }
        Appointment saved = appointmentRepository.save(appointment);
        auditService.recordActor(userId);

        return appointmentMapper.toBookResponse(saved, List.of());
    }

    /**
     * Runs the side effects that belong after payment confirmation: opens the virtual session,
     * creates or synchronizes the appointment reminder and sends the {@code APPOINTMENT_BOOKED}
     * notifications.
     */
    // TODO(payment): call after the payment confirmation step in stage 5, never directly at booking.
    @Transactional
    public void finalizeConfirmation(Appointment appointment) {
        sessionService.openIfVirtual(appointment);
        reminderService.syncAppointmentReminder(appointment);
        notifyBooked(appointment);
    }

    /** Sprint 3: GET /appointments - the caller's own appointments. */
    @Transactional
    public PageResponse<AppointmentSummaryResponse> listOwn(Long userId,
                                                            Collection<AppointmentStatus> statuses,
                                                            Instant from, Instant to,
                                                            Pageable pageable) {
        appointmentExpiryLockService.expireDue(null, userId, null, clock.instant());
        Page<Appointment> page = appointmentRepository.findAll(
                AppointmentSpecifications.ownedBy(userId, statuses, from, to), pageable);
        return PageMapper.toPageResponse(page, appointment -> appointmentMapper.toSummary(appointment, false));
    }

    /** Sprint 3: GET /doctors/me/appointments - the doctor's schedule. */
    @Transactional
    public PageResponse<AppointmentSummaryResponse> listForDoctor(Long userId, AppointmentStatus status,
                                                                  ConsultationType sessionType,
                                                                  LocalDate date, Pageable pageable) {
        Doctor doctor = requireDoctorProfile(userId);
        Long doctorId = doctor.getId();
        appointmentExpiryLockService.expireDue(null, null, doctorId, clock.instant());
        Instant dayStart = date == null ? null : date.atStartOfDay(zone).toInstant();
        Instant dayEnd = date == null ? null : date.plusDays(1).atStartOfDay(zone).toInstant();
        Page<Appointment> page = appointmentRepository.findAll(
                AppointmentSpecifications.heldByDoctor(doctorId, status, sessionType, dayStart,
                        dayEnd), pageable);
        return PageMapper.toPageResponse(page, appointment -> appointmentMapper.toSummary(appointment, true));
    }

    /** Sprint 3: GET /appointments/{id} - details for one of the two parties. */
    @Transactional
    public AppointmentResponse get(Long userId, Long appointmentId) {
        Appointment appointment = requireParty(appointmentId, userId);
        expireIfDue(appointment, clock.instant());
        List<Long> reminderIds = reminderService.reminderIdsForAppointment(appointment.getId());
        return view(appointment, userId, reminderIds);
    }

    /**
     * Sprint 3: PATCH /appointments/{id}/reschedule - the old appointment is cancelled with the
     * {@code RESCHEDULED} reason and a replacement is booked on the new slot (ERD D7).
     */
    @Transactional(noRollbackFor = ConflictException.class)
    public AppointmentResponse reschedule(Long userId, Long appointmentId,
                                          RescheduleAppointmentRequest request) {
        Appointment previous = appointmentRepository.findByIdForPartyForUpdate(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        Instant now = clock.instant();
        expireIfDue(previous, now);
        if (previous.getStatus() == AppointmentStatus.EXPIRED) {
            throw ConflictException.invalidState(PAYMENT_EXPIRED_MESSAGE);
        }
        requireReschedulable(previous, now);
        cancellationFinancialService.assertReschedulable(previous);
        Long patientId = previous.getPatient().getId();

        // Reschedule involves the previous virtual slot (rotated on cancellation) and the target
        // slot. Lock both slot rows in ascending id order while the appointment row is already
        // locked, so every reschedule uses appointment -> smaller slot -> larger slot and cannot
        // deadlock on two slots.
        Long targetSlotId = request.slotId();
        Long previousSlotId = previous.getSlot() == null ? null : previous.getSlot().getId();
        boolean lockPreviousSlot = previous.getSessionType() == ConsultationType.VIRTUAL
                && previousSlotId != null && !previousSlotId.equals(targetSlotId);
        AvailabilitySlot slot;
        if (lockPreviousSlot && previousSlotId < targetSlotId) {
            requireSlotForUpdate(previousSlotId);
            slot = requireSlotForUpdate(targetSlotId);
        } else {
            slot = requireSlotForUpdate(targetSlotId);
            if (lockPreviousSlot) {
                requireSlotForUpdate(previousSlotId);
            }
        }
        if (!slot.getDoctor().getId().equals(previous.getDoctor().getId())) {
            throw new BusinessRuleViolationException("بازه انتخاب‌شده متعلق به این پزشک نیست");
        }
        ConsultationType requested = request.sessionType() == null
                ? previous.getSessionType() : request.sessionType();
        ConsultationType sessionType = resolveType(slot, requested);
        appointmentExpiryLockService.expireDue(slot.getId(), patientId, null, now);
        requireBookable(slot, now);
        PriceSnapshot price = priceSnapshot(slot.getDoctor(), sessionType);
        if (appointmentRepository.existsPatientOverlap(patientId,
                ACTIVE_STATUSES, slot.getStartAt(), slot.getEndAt())) {
            throw ConflictException.overlap("شما در این بازه نوبت فعال دیگری دارید");
        }

        User actor = requireUser(userId);
        appointmentMapper.applyCancellation(previous, new CancelAppointmentRequest(RESCHEDULED_REASON),
                actor, now);
        previous = appointmentRepository.save(previous);
        reminderService.cancelAppointmentReminders(previous);
        sessionService.end(previous, VirtualSessionStatus.CANCELLED);
        releaseGeneratedRoom(previous);

        Appointment replacement = appointmentMapper.toRescheduledAppointment(previous, slot, sessionType);
        replacement.snapshotFinancials(price.gross(), price.doctorNet(), price.commission(),
                price.rate(), price.policy());
        Appointment saved = appointmentRepository.save(replacement);
        sessionService.openIfVirtual(saved);
        reminderService.syncAppointmentReminder(saved);

        notifyBoth(saved, NotificationType.APPOINTMENT_RESCHEDULED, "نوبت جابه‌جا شد",
                "نوبت شما به زمان جدید منتقل شد.");
        auditService.recordActor(userId);
        return view(saved, userId);
    }

    /** Sprint 3: PATCH /appointments/{id}/cancel - allowed while active and before the start. */
    @Transactional(noRollbackFor = ConflictException.class)
    public AppointmentResponse cancel(Long userId, Long appointmentId,
                                      CancelAppointmentRequest request) {
        User actor = requireUser(userId);
        if (actor.getRole() == null || (actor.getRole().getName()
                != ir.ArkByte.hamyar.user.domain.RoleName.PATIENT
                && actor.getRole().getName() != ir.ArkByte.hamyar.user.domain.RoleName.DOCTOR)) {
            throw new ForbiddenOperationException("لغو نوبت فقط برای بیمار یا پزشک مجاز است");
        }
        Appointment appointment = appointmentRepository.findByIdForPartyForUpdate(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        boolean ownsAppointment = actor.getRole().getName() == ir.ArkByte.hamyar.user.domain.RoleName.PATIENT
                ? appointment.getPatient().getId().equals(userId)
                : appointment.getDoctor().getUser().getId().equals(userId);
        if (!ownsAppointment) {
            throw new ResourceNotFoundException("نوبت یافت نشد");
        }
        Instant now = clock.instant();
        if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
            if (!appointment.getStartAt().isAfter(now)) {
                throw ConflictException.invalidState("این نوبت قابل لغو نیست");
            }
            expireIfDue(appointment, now);
            if (appointment.getStatus() == AppointmentStatus.EXPIRED) {
                throw ConflictException.invalidState(PAYMENT_EXPIRED_MESSAGE);
            }
            appointment.cancelFromPendingPayment(now, actor,
                    request == null ? null : request.reason());
            appointmentRepository.save(appointment);
            auditService.recordActor(userId);
            return view(appointment, userId);
        }
        if (!ACTIVE_STATUSES.contains(appointment.getStatus())
                || !appointment.getStartAt().isAfter(now)) {
            throw ConflictException.invalidState("این نوبت قابل لغو نیست");
        }
        appointmentMapper.applyCancellation(appointment, request == null
                ? new CancelAppointmentRequest(null) : request, actor, now);
        CancellationActor cancellationActor = actor.getRole().getName()
                == ir.ArkByte.hamyar.user.domain.RoleName.DOCTOR
                ? CancellationActor.DOCTOR : CancellationActor.PATIENT;
        cancellationFinancialService.recordCancellation(appointment, cancellationActor, actor,
                request == null ? null : request.reason(), now);
        appointmentRepository.save(appointment);
        reminderService.cancelAppointmentReminders(appointment);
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
        reminderService.cancelAppointmentReminders(appointment);
        sessionService.end(appointment, VirtualSessionStatus.COMPLETED);

        notificationService.notify(appointment.getPatient(), NotificationType.APPOINTMENT_COMPLETED,
                "ویزیت تکمیل شد", "ویزیت شما ثبت شد. می‌توانید نظر خود را ثبت کنید.",
                NotificationEntityType.APPOINTMENT, appointment.getId());
        auditService.recordActor(userId);
        return view(appointment, userId);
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
        return view(appointmentRepository.save(appointment), userId);
    }

    /** ADMIN-triggered platform cancellation; the payment refund is full and has no penalty. */
    @Transactional(noRollbackFor = ConflictException.class)
    public AppointmentResponse cancelByAdmin(Long adminId, Long appointmentId, String reason) {
        User admin = requireUser(adminId);
        if (admin.getRole() == null || admin.getRole().getName()
                != ir.ArkByte.hamyar.user.domain.RoleName.ADMIN) {
            throw new ForbiddenOperationException("این عملیات فقط برای مدیر مجاز است");
        }
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        Instant now = clock.instant();
        if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
            if (!appointment.getStartAt().isAfter(now)) {
                throw ConflictException.invalidState("این نوبت قابل لغو نیست");
            }
            expireIfDue(appointment, now);
            if (appointment.getStatus() == AppointmentStatus.EXPIRED) {
                throw ConflictException.invalidState(PAYMENT_EXPIRED_MESSAGE);
            }
            appointment.cancelFromPendingPayment(now, admin, reason);
            appointmentRepository.save(appointment);
            auditService.recordActor(adminId);
            return view(appointment, adminId);
        }
        if (!ACTIVE_STATUSES.contains(appointment.getStatus())
                || !appointment.getStartAt().isAfter(now)) {
            throw ConflictException.invalidState("این نوبت قابل لغو نیست");
        }
        appointmentMapper.applyCancellation(appointment, new CancelAppointmentRequest(reason), admin, now);
        cancellationFinancialService.recordCancellation(appointment, CancellationActor.SYSTEM,
                admin, reason, now);
        appointmentRepository.save(appointment);
        reminderService.cancelAppointmentReminders(appointment);
        sessionService.end(appointment, VirtualSessionStatus.CANCELLED);
        releaseGeneratedRoom(appointment);
        auditService.recordActor(adminId);
        return view(appointment, adminId);
    }

    /** ADMIN approves an emergency waiver for a doctor cancellation; patient refund is unaffected. */
    @Transactional(noRollbackFor = ConflictException.class)
    public AppointmentResponse cancelWithEmergencyExemption(Long adminId, Long appointmentId, String reason) {
        User admin = requireUser(adminId);
        if (admin.getRole() == null || admin.getRole().getName()
                != ir.ArkByte.hamyar.user.domain.RoleName.ADMIN) {
            throw new ForbiddenOperationException("این عملیات فقط برای مدیر مجاز است");
        }
        Appointment appointment = appointmentRepository.findByIdForUpdate(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        Instant now = clock.instant();
        if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
            if (!appointment.getStartAt().isAfter(now)) {
                throw ConflictException.invalidState("این نوبت قابل لغو نیست");
            }
            expireIfDue(appointment, now);
            if (appointment.getStatus() == AppointmentStatus.EXPIRED) {
                throw ConflictException.invalidState(PAYMENT_EXPIRED_MESSAGE);
            }
            User doctorUser = appointment.getDoctor().getUser();
            appointment.cancelFromPendingPayment(now, doctorUser, reason);
            appointmentRepository.save(appointment);
            auditService.recordActor(adminId);
            return view(appointment, adminId);
        }
        if (!ACTIVE_STATUSES.contains(appointment.getStatus()) || !appointment.getStartAt().isAfter(now)) {
            throw ConflictException.invalidState("این نوبت قابل لغو نیست");
        }
        User doctorUser = appointment.getDoctor().getUser();
        appointmentMapper.applyCancellation(appointment, new CancelAppointmentRequest(reason), doctorUser, now);
        cancellationFinancialService.recordDoctorExemption(appointment, admin, reason, now);
        appointmentRepository.save(appointment);
        reminderService.cancelAppointmentReminders(appointment);
        sessionService.end(appointment, VirtualSessionStatus.CANCELLED);
        releaseGeneratedRoom(appointment);
        notifyBoth(appointment, NotificationType.APPOINTMENT_CANCELLED, "نوبت لغو شد",
                "نوبت روز " + appointment.getStartAt() + " لغو شد.");
        auditService.recordActor(adminId);
        return view(appointment, adminId);
    }

    /** Sprint 3: GET /doctors/me/appointments/{id}/patient-summary lives in the shared service. */
    Appointment requireParty(Long appointmentId, Long userId) {
        return appointmentRepository.findByIdForParty(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
    }

    private AppointmentResponse view(Appointment appointment, Long userId) {
        return view(appointment, userId, List.of());
    }

    private AppointmentResponse view(Appointment appointment, Long userId, List<Long> reminderIds) {
        boolean doctor = appointment.getDoctor().getUser().getId().equals(userId);
        AppointmentPaymentSummaryResponse payment = paymentSummary(appointment);
        return doctor ? appointmentMapper.toDoctorView(appointment, reminderIds, payment)
                : appointmentMapper.toPatientView(appointment, reminderIds, payment);
    }

    /**
     * Safe payment summary of the appointment itself. Payment rows belong to one appointment
     * ({@code payments.appointment_id} is immutable), so a rescheduled replacement never inherits
     * the predecessor's payment. A collected payment is preferred over later failed or pending
     * attempts; when none exists, the latest attempt is reported with its real status.
     */
    private AppointmentPaymentSummaryResponse paymentSummary(Appointment appointment) {
        Long id = appointment.getId();
        if (id == null) {
            return null;
        }
        Optional<Payment> payment = paymentRepository
                .findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
                        id, PaymentPurpose.APPOINTMENT, COLLECTED_PAYMENT_STATUSES);
        if (payment.isEmpty()) {
            payment = paymentRepository
                    .findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
                            id, PaymentPurpose.APPOINTMENT);
        }
        return payment.map(appointmentMapper::toPaymentSummary).orElse(null);
    }

    private static String normalizeReason(String reason) {
        if (reason == null) {
            return null;
        }
        String trimmed = reason.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private AvailabilitySlot requireSlot(Long slotId) {
        return slotRepository.findById(slotId)
                .orElseThrow(() -> new ResourceNotFoundException("بازه انتخاب‌شده یافت نشد"));
    }

    private AvailabilitySlot requireSlotForUpdate(Long slotId) {
        return slotRepository.findByIdForUpdate(slotId)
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
        if (appointmentRepository.existsActiveBySlotIdAt(slot.getId(), ACTIVE_STATUSES, now)) {
            throw ConflictException.slotTaken();
        }
    }

    private void requireReschedulable(Appointment appointment, Instant now) {
        if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
            throw ConflictException.invalidState(
                    "نوبت در انتظار پرداخت قابل جابه‌جایی نیست؛ آن را لغو و دوباره رزرو کنید");
        }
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

    private static BigDecimal priceFor(Doctor doctor, ConsultationType type) {
        return type == ConsultationType.IN_PERSON ? doctor.getFeeInPerson() : doctor.getFeeVirtual();
    }

    /**
     * Resolves the immutable booking-time financial terms. The doctor's configured fee is the NET
     * amount the doctor must earn; the platform commission is calculated on that NET fee and added
     * on top to form the GROSS price payable by the patient.
     */
    private PriceSnapshot priceSnapshot(Doctor doctor, ConsultationType type) {
        BigDecimal doctorNet = requireFee(doctor, type).setScale(2, RoundingMode.UNNECESSARY);
        CommissionPolicy policy = commissionPolicyService.requireActivePolicy();
        BigDecimal commission = commissionPolicyService.calculateCommission(doctorNet, policy);
        BigDecimal gross = commissionPolicyService.calculateGrossPrice(doctorNet, policy);
        return new PriceSnapshot(gross, doctorNet, commission, policy.getRate(), policy);
    }

    /** Captured financial terms of one booking attempt. */
    private record PriceSnapshot(BigDecimal gross, BigDecimal doctorNet, BigDecimal commission,
                                 BigDecimal rate, CommissionPolicy policy) {
    }

    /** A session type without a configured doctor fee cannot be booked or previewed (VAL-010). */
    private static BigDecimal requireFee(Doctor doctor, ConsultationType type) {
        BigDecimal fee = priceFor(doctor, type);
        if (fee == null) {
            throw new FieldValidationException("sessionType",
                    "پزشک برای این نوع جلسه تعرفه‌ای تعیین نکرده است");
        }
        return fee;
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
     * A cancelled virtual appointment gets a fresh room so a rebooked patient never receives the
     * previous join URL (NFR-04, API 3.5.10).
     */
    private void releaseGeneratedRoom(Appointment appointment) {
        if (appointment.getSessionType() != ConsultationType.VIRTUAL) {
            return;
        }
        jaasRoomService.rotateGeneratedRoom(appointment.getSlot());
    }

    /** Booking: the patient gets the e-mail too, the doctor an in-app copy. */
    private void notifyBooked(Appointment appointment) {
        notificationService.notifyAppointment(appointment.getPatient(),
                NotificationType.APPOINTMENT_BOOKED, "نوبت ثبت شد",
                "نوبت شما با " + appointment.getDoctor().getUser().getFullName() + " ثبت شد.",
                appointment.getId(), appointment.getStartAt());
        notificationService.notify(appointment.getDoctor().getUser(),
                NotificationType.APPOINTMENT_BOOKED, "نوبت جدید",
                "نوبت جدیدی برای شما ثبت شد.", NotificationEntityType.APPOINTMENT,
                appointment.getId());
    }

    /** Cancel/reschedule: both parties get the in-app row, the patient also the e-mail. */
    private void notifyBoth(Appointment appointment, NotificationType type, String title, String body) {
        notificationService.notifyAppointment(appointment.getPatient(), type, title, body,
                appointment.getId(), appointment.getStartAt());
        notificationService.notify(appointment.getDoctor().getUser(), type, title, body,
                NotificationEntityType.APPOINTMENT, appointment.getId());
    }
}
