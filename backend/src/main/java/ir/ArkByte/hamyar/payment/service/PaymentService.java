package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.payment.domain.CancellationActor;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.api.dto.PaymentCallbackResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentInitiateResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentLogResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentResponse;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentLog;
import ir.ArkByte.hamyar.payment.domain.PaymentLogEvent;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentInitResult;
import ir.ArkByte.hamyar.payment.gateway.PaymentVerifyResult;
import ir.ArkByte.hamyar.payment.mapper.PaymentMapper;
import ir.ArkByte.hamyar.payment.repository.PaymentLogRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates payment state, gateway verification, audit events, and atomic wallet credits. */
@Service
@Transactional(readOnly = true)
public class PaymentService {

    private static final String PAYMENT_REFERENCE = "PAYMENT";
    private static final String APPOINTMENT_WALLET_REFERENCE = "APPOINTMENT_PAYMENT";
    private static final String CALLBACK_URL = "/payments/callback";
    private static final String PAYMENT_EXPIRED_MESSAGE = "مهلت پرداخت این نوبت تمام شده است";

    private final PaymentRepository paymentRepository;
    private final PaymentLogRepository logRepository;
    private final UserRepository userRepository;
    private final WalletService walletService;
    private final PaymentMapper paymentMapper;
    private final PaymentGateway gateway;
    private final Clock clock;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentAllocationService appointmentAllocationService;
    private final CancellationFinancialService cancellationFinancialService;
    private final AppointmentService appointmentService;

    private final EntityManager entityManager;

    public PaymentService(PaymentRepository paymentRepository, PaymentLogRepository logRepository,
                          UserRepository userRepository, WalletService walletService,
                          PaymentMapper paymentMapper, PaymentGateway gateway, Clock clock,
                          AppointmentRepository appointmentRepository,
                          AppointmentAllocationService appointmentAllocationService,
                          CancellationFinancialService cancellationFinancialService,
                          AppointmentService appointmentService,
                          EntityManager entityManager) {
        this.paymentRepository = paymentRepository;
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.walletService = walletService;
        this.paymentMapper = paymentMapper;
        this.gateway = gateway;
        this.clock = clock;
        this.appointmentRepository = appointmentRepository;
        this.appointmentAllocationService = appointmentAllocationService;
        this.cancellationFinancialService = cancellationFinancialService;
        this.appointmentService = appointmentService;
        this.entityManager = entityManager;
    }

    @Transactional
    public PaymentInitiateResponse initiate(Long userId, BigDecimal rawAmount, String description) {
        BigDecimal amount = requirePositiveToman(rawAmount);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        if (user.getRole() == null || user.getRole().getName() != RoleName.PATIENT) {
            throw new ForbiddenOperationException("شارژ کیف پول فقط برای بیمار مجاز است");
        }
        Payment payment = paymentRepository.saveAndFlush(
                new Payment(user, amount, description, gateway.gatewayName()));
        RoleName callerRole = user.getRole() == null ? RoleName.PATIENT : user.getRole().getName();
        writeLog(payment, PaymentLogEvent.INITIATED, actor(userId, callerRole),
                "Payment initiated in Toman (IRT).", "{}");

        PaymentInitResult init = gateway.initiate(payment);
        validateInit(init);
        payment.applyGatewayInit(init.authority(), init.gatewayReference(), CALLBACK_URL);
        paymentRepository.save(payment);
        return paymentMapper.toInitiateResponse(payment, init.gatewayUrl());
    }

    /** Starts an appointment payment using only the appointment's immutable booking-time price. */
    @Transactional(noRollbackFor = ConflictException.class)
    public PaymentInitiateResponse initiateAppointment(Long userId, Long appointmentId) {
        User patient = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        if (patient.getRole() == null || patient.getRole().getName() != RoleName.PATIENT) {
            throw new ForbiddenOperationException("پرداخت نوبت فقط برای بیمار مجاز است");
        }
        Appointment appointment = appointmentRepository.findByIdAndPatientIdForUpdate(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        Instant now = clock.instant();
        if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
            if (!appointment.isPaymentWindowOpen(now)) {
                expireIfDueForPayment(appointment, now);
                throw ConflictException.invalidState(PAYMENT_EXPIRED_MESSAGE);
            }
        } else if (appointment.getStatus() == AppointmentStatus.EXPIRED) {
            throw ConflictException.invalidState(PAYMENT_EXPIRED_MESSAGE);
        } else if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw ConflictException.invalidState("این نوبت لغو شده است و امکان پرداخت وجود ندارد");
        } else if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            throw ConflictException.invalidState("این نوبت تکمیل شده است و امکان پرداخت وجود ندارد");
        }
        AppointmentFinancials financials = requireAppointmentFinancials(appointment);
        if (paymentRepository.existsByAppointmentIdAndPurposeAndStatusIn(appointmentId,
                PaymentPurpose.APPOINTMENT, List.of(PaymentStatus.PENDING, PaymentStatus.APPROVED))) {
            throw ConflictException.invalidState("برای این نوبت پرداخت در حال انجام یا تأییدشده وجود دارد");
        }
        BigDecimal normalizedAmount = requirePositiveToman(financials.gross());
        Doctor doctor = appointment.getDoctor();
        Payment payment = paymentRepository.saveAndFlush(new Payment(patient, normalizedAmount,
                "پرداخت شبیه‌سازی‌شده نوبت " + appointmentId, gateway.gatewayName(),
                appointment, doctor, financials.policy(), financials.rate(),
                financials.doctorNet(), financials.commission()));
        writeLog(payment, PaymentLogEvent.INITIATED, actor(userId, RoleName.PATIENT),
                "Simulated appointment payment initiated in Toman (IRT).", "{}");
        PaymentInitResult init = gateway.initiate(payment);
        validateInit(init);
        payment.applyGatewayInit(init.authority(), init.gatewayReference(), CALLBACK_URL);
        paymentRepository.save(payment);
        return paymentMapper.toInitiateResponse(payment, init.gatewayUrl());
    }

    /** Pays an appointment from the authenticated patient's own wallet in one transaction. */
    @Transactional(noRollbackFor = ConflictException.class)
    public PaymentResponse payAppointmentFromWallet(Long userId, Long appointmentId) {
        User patient = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        if (patient.getRole() == null || patient.getRole().getName() != RoleName.PATIENT) {
            throw new ForbiddenOperationException("پرداخت نوبت از کیف پول فقط برای بیمار مجاز است");
        }

        // The appointment lock serializes wallet payment, gateway initiation, cancellation, and callback.
        Appointment appointment = appointmentRepository.findByIdAndPatientIdForUpdate(appointmentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
        Instant now = clock.instant();
        if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
            if (!appointment.isPaymentWindowOpen(now)) {
                expireIfDueForPayment(appointment, now);
                throw ConflictException.invalidState(PAYMENT_EXPIRED_MESSAGE);
            }
        } else if (appointment.getStatus() == AppointmentStatus.EXPIRED) {
            throw ConflictException.invalidState(PAYMENT_EXPIRED_MESSAGE);
        } else if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw ConflictException.invalidState("این نوبت لغو شده است و امکان پرداخت وجود ندارد");
        } else if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            throw ConflictException.invalidState("این نوبت تکمیل شده است و امکان پرداخت وجود ندارد");
        }

        // Lock all historical attempts as well: an expired/rejected gateway attempt can still report
        // a verified late capture, so do not create a competing wallet-funded capture for this slot.
        List<Payment> existingPayments = paymentRepository.findAppointmentPaymentsForUpdate(
                appointmentId, PaymentPurpose.APPOINTMENT, List.of(PaymentStatus.values()));
        if (!existingPayments.isEmpty()) {
            throw ConflictException.invalidState("برای این نوبت قبلاً تلاش پرداخت ثبت شده است");
        }

        AppointmentFinancials financials = requireAppointmentFinancials(appointment);
        BigDecimal normalizedAmount = requirePositiveToman(financials.gross());
        Doctor doctor = appointment.getDoctor();
        Payment payment = paymentRepository.saveAndFlush(new Payment(patient, normalizedAmount,
                "پرداخت نوبت از کیف پول " + appointmentId, "INTERNAL_WALLET", appointment,
                doctor, financials.policy(), financials.rate(), financials.doctorNet(),
                financials.commission(), PaymentFundingSource.WALLET));
        writeLog(payment, PaymentLogEvent.INITIATED, actor(userId, RoleName.PATIENT),
                "Appointment payment funded from the patient's internal wallet.", "{}");

        walletService.debit(userId, normalizedAmount, APPOINTMENT_WALLET_REFERENCE, payment.getId(),
                "Wallet payment for appointment " + appointmentId);
        payment.approve(null, null, clock.instant());
        paymentRepository.save(payment);
        appointmentAllocationService.allocate(payment);
        writeLog(payment, PaymentLogEvent.APPROVED, actor(userId, RoleName.PATIENT),
                "Appointment wallet payment approved.", "{}");
        if (appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
            confirmAndFinalize(appointment);
        }
        return paymentMapper.toResponse(payment);
    }

    /** Processes only a gateway-authenticated callback; the response deliberately reveals no payment. */
    @Transactional
    public PaymentCallbackResponse processCallback(Long paymentId, Map<String, String> callbackParams) {
        Payment callbackPayment = paymentRepository.findForCallbackById(paymentId).orElse(null);
        if (callbackPayment == null) {
            return new PaymentCallbackResponse(false, "Callback verification failed.");
        }
        PaymentVerifyResult verification = gateway.verify(callbackPayment,
                callbackParams == null ? Map.of() : Map.copyOf(callbackParams));
        if (verification == null) {
            throw new IntegrationUnavailableException("درگاه پرداخت پاسخ قابل بررسی ارائه نکرد");
        }
        if (!verification.authorityValid()) {
            // Do not persist attacker-controlled callback attempts: payment IDs are enumerable.
            return new PaymentCallbackResponse(false, "Callback verification failed.");
        }

        // Consistent lock order for appointment payments: appointment, then payment, then
        // cancellation/refund rows. Gateway verification above happens before acquiring locks.
        Appointment appointment = null;
        if (callbackPayment.getPurpose() == PaymentPurpose.APPOINTMENT) {
            Long appointmentId = callbackPayment.getAppointment() == null
                    ? null : callbackPayment.getAppointment().getId();
            if (appointmentId == null) {
                return new PaymentCallbackResponse(false, "Callback verification failed.");
            }
            appointment = appointmentRepository.findByIdForUpdate(appointmentId).orElse(null);
            if (appointment == null) {
                return new PaymentCallbackResponse(false, "Callback verification failed.");
            }
            entityManager.refresh(appointment, LockModeType.PESSIMISTIC_WRITE);
        }
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElse(null);
        if (payment == null) {
            return new PaymentCallbackResponse(false, "Callback verification failed.");
        }
        entityManager.refresh(payment, LockModeType.PESSIMISTIC_WRITE);
        if (!Objects.equals(payment.getAuthority(), callbackPayment.getAuthority())) {
            return new PaymentCallbackResponse(false, "Callback verification failed.");
        }
        if (payment.getStatus() == PaymentStatus.APPROVED
                || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED
                || payment.getStatus() == PaymentStatus.REFUNDED) {
            return new PaymentCallbackResponse(true, "Payment was already processed.");
        }
        boolean capturableState = payment.getStatus() == PaymentStatus.PENDING
                || payment.getStatus() == PaymentStatus.EXPIRED
                || payment.getStatus() == PaymentStatus.REJECTED
                || payment.getStatus() == PaymentStatus.CANCELED;
        if (!capturableState) {
            return new PaymentCallbackResponse(false, "Payment is no longer payable.");
        }
        if (!verification.successful() && payment.getStatus() != PaymentStatus.PENDING) {
            return new PaymentCallbackResponse(true, "Payment was not approved.");
        }
        writeLog(payment, PaymentLogEvent.CALLBACK_RECEIVED, "SYSTEM",
                "Gateway callback received.", "{}");
        writeLog(payment, PaymentLogEvent.VERIFIED, "SYSTEM", "Gateway verification completed.",
                "{\"authorityValid\":true,\"successful\":" + verification.successful() + "}");
        if (!verification.successful()) {
            String reason = "Gateway verification failed.";
            payment.reject(reason);
            paymentRepository.save(payment);
            writeLog(payment, PaymentLogEvent.REJECTED, "SYSTEM", reason, "{}");
            return new PaymentCallbackResponse(true, "Payment was not approved.");
        }
        if (verification.gatewayReference() != null && verification.gatewayReference().length() > 120) {
            throw new IntegrationUnavailableException("شناسه مرجع درگاه پرداخت معتبر نیست");
        }
        if (payment.getPurpose() == PaymentPurpose.APPOINTMENT
                && paymentRepository.existsOtherCapturedAppointmentPayment(appointment.getId(), paymentId)) {
            return new PaymentCallbackResponse(false, "Payment is no longer payable.");
        }
        Instant now = clock.instant();
        if (payment.getPurpose() == PaymentPurpose.APPOINTMENT
                && appointment.getStatus() == AppointmentStatus.PENDING_PAYMENT) {
            if (appointment.isPaymentWindowOpen(now)) {
                approveVerifiedCapture(payment, null, verification.gatewayReference(), "SYSTEM",
                        "Gateway payment verified.");
                confirmAndFinalize(appointment);
                return new PaymentCallbackResponse(true, "Payment was approved.");
            }
            expireIfDueForPayment(appointment, now);
            return approveAndRefundLate(payment, appointment, verification.gatewayReference(), now,
                    "appointment expiry");
        }
        if (payment.getPurpose() == PaymentPurpose.APPOINTMENT
                && (appointment.getStatus() == AppointmentStatus.EXPIRED
                    || appointment.getStatus() == AppointmentStatus.CANCELLED)) {
            return approveAndRefundLate(payment, appointment, verification.gatewayReference(), now,
                    appointment.getStatus() == AppointmentStatus.EXPIRED
                            ? "appointment expiry" : "appointment cancellation");
        }
        approveVerifiedCapture(payment, null, verification.gatewayReference(), "SYSTEM",
                "Gateway payment verified.");
        return new PaymentCallbackResponse(true, "Payment was approved.");
    }

    @Transactional
    public PaymentResponse approveManually(Long paymentId, Long adminId) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        User admin = requireAdmin(adminId);
        if (payment.getPurpose() == PaymentPurpose.WALLET_TOP_UP) {
            throw ConflictException.invalidState("شارژ کیف پول فقط پس از تأیید درگاه قابل تأیید است");
        }
        if (payment.getPurpose() == PaymentPurpose.APPOINTMENT) {
            throw ConflictException.invalidState("پرداخت نوبت فقط پس از تأیید درگاه قابل تأیید است");
        }
        approvePending(payment, admin, "MANUAL-" + payment.getId(), actor(adminId, RoleName.ADMIN),
                "Payment approved manually by an administrator.");
        return paymentMapper.toResponse(payment);
    }

    @Transactional
    public PaymentResponse rejectManually(Long paymentId, Long adminId, String rawReason) {
        String reason = rawReason == null ? "" : rawReason.trim();
        if (reason.isBlank() || reason.length() > 500) {
            throw new BusinessRuleViolationException("دلیل رد پرداخت الزامی و حداکثر ۵۰۰ نویسه است");
        }
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        requireAdmin(adminId);
        requirePending(payment);
        payment.reject(reason);
        paymentRepository.save(payment);
        writeLog(payment, PaymentLogEvent.REJECTED, actor(adminId, RoleName.ADMIN), reason, "{}");
        return paymentMapper.toResponse(payment);
    }

    /** Owner cancellation for internal callers; no public cancel route is currently exposed. */
    @Transactional
    public PaymentResponse cancelPending(Long paymentId, Long ownerId) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        if (!Objects.equals(payment.getUser().getId(), ownerId)) {
            throw new ResourceNotFoundException("پرداخت یافت نشد");
        }
        requirePending(payment);
        payment.cancel();
        paymentRepository.save(payment);
        RoleName role = payment.getUser().getRole() == null
                ? RoleName.PATIENT : payment.getUser().getRole().getName();
        writeLog(payment, PaymentLogEvent.CANCELED, actor(ownerId, role),
                "Payment canceled by its owner.", "{}");
        return paymentMapper.toResponse(payment);
    }

    /** Internal expiry transition; repeated scheduler calls are idempotent. */
    @Transactional
    public boolean expirePending(Long paymentId) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return false;
        }
        payment.expire();
        paymentRepository.save(payment);
        writeLog(payment, PaymentLogEvent.EXPIRED, "SYSTEM", "Pending payment expired.", "{}");
        return true;
    }

    public PaymentResponse getPayment(Long paymentId, Long callerId, boolean admin) {
        Payment payment = admin
                ? paymentRepository.findWithRelationsById(paymentId).orElse(null)
                : paymentRepository.findByIdAndUserId(paymentId, callerId).orElse(null);
        if (payment == null) {
            throw new ResourceNotFoundException("پرداخت یافت نشد");
        }
        return paymentMapper.toResponse(payment);
    }

    public PageResponse<PaymentResponse> getUserPayments(Long userId, Pageable pageable) {
        return toPaymentPage(paymentRepository.findByUserId(userId, pageable));
    }

    public PageResponse<PaymentResponse> getAdminPayments(PaymentStatus status, Pageable pageable) {
        return toPaymentPage(status == null
                ? paymentRepository.findAll(pageable)
                : paymentRepository.findByStatus(status, pageable));
    }

    public PageResponse<PaymentLogResponse> getPaymentLogs(Long paymentId, Pageable pageable) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new ResourceNotFoundException("پرداخت یافت نشد");
        }
        return PageMapper.toPageResponse(logRepository.findByPaymentId(paymentId, pageable),
                paymentMapper::toLogResponse);
    }

    private void approvePending(Payment payment, User approvedBy, String gatewayReference,
                                String actor, String message) {
        requirePending(payment);
        approveVerifiedCapture(payment, approvedBy, gatewayReference, actor, message);
    }

    private void confirmAndFinalize(Appointment appointment) {
        appointment.confirmAfterPayment();
        appointmentRepository.save(appointment);
        appointmentService.finalizeConfirmation(appointment);
    }

    private void expireIfDueForPayment(Appointment appointment, Instant now) {
        if (appointment.getPaymentExpiresAt() == null) {
            appointment.expire();
            appointmentRepository.saveAndFlush(appointment);
            return;
        }
        appointmentService.expireIfDue(appointment, now);
    }

    private PaymentCallbackResponse approveAndRefundLate(Payment payment, Appointment appointment,
                                                         String gatewayReference, Instant now,
                                                         String reason) {
        payment.approve(null, gatewayReference, now);
        paymentRepository.save(payment);
        cancellationFinancialService.refundLateCollection(payment, appointment, now);
        writeLog(payment, PaymentLogEvent.APPROVED, "SYSTEM",
                "Gateway collection verified after " + reason + "; full refund queued.",
                "{\"lateCollection\":true,\"refundMode\":\"SIMULATED\"}");
        return new PaymentCallbackResponse(true,
                "Payment was approved and a simulated refund was queued.");
    }

    private void approveVerifiedCapture(Payment payment, User approvedBy, String gatewayReference,
                                        String actor, String message) {
        payment.approve(approvedBy, gatewayReference, clock.instant());
        paymentRepository.save(payment);
        if (payment.getPurpose() == PaymentPurpose.APPOINTMENT) {
            appointmentAllocationService.allocate(payment);
        } else {
            walletService.credit(payment.getUser().getId(), payment.getAmount(), PAYMENT_REFERENCE,
                    payment.getId(), "Wallet credit from approved payment " + payment.getId());
        }
        writeLog(payment, PaymentLogEvent.APPROVED, actor, message, "{}");
    }

    private static void requirePending(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw ConflictException.invalidState("فقط پرداخت در انتظار قابل تغییر است");
        }
    }

    private User requireAdmin(Long adminId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("مدیر کاربر یافت نشد"));
        if (admin.getRole() == null || admin.getRole().getName() != RoleName.ADMIN) {
            throw new ForbiddenOperationException("این عملیات فقط برای مدیر مجاز است");
        }
        return admin;
    }

    private void writeLog(Payment payment, PaymentLogEvent event, String actor,
                          String message, String metadata) {
        logRepository.save(new PaymentLog(payment, event, actor, message, metadata));
    }

    private PageResponse<PaymentResponse> toPaymentPage(Page<Payment> page) {
        return PageMapper.toPageResponse(page, paymentMapper::toResponse);
    }

    private static String actor(Long userId, RoleName role) {
        return role.name() + ":" + userId;
    }

    private static void validateInit(PaymentInitResult init) {
        if (init == null || init.authority() == null || init.authority().isBlank()
                || init.authority().length() > 120
                || (init.gatewayReference() != null && init.gatewayReference().length() > 120)
                || init.gatewayUrl() == null || init.gatewayUrl().isBlank()) {
            throw new IntegrationUnavailableException("درگاه پرداخت پاسخ معتبر ارائه نکرد");
        }
    }

    /**
     * Reads the immutable booking-time appointment financial snapshot. Appointments booked before
     * the add-on commission model have no snapshot; they are never repriced retroactively and
     * cannot be paid under the new rules. The patient must cancel/rebook the appointment.
     */
    private static AppointmentFinancials requireAppointmentFinancials(Appointment appointment) {
        if (!appointment.hasFinancialSnapshot()
                || !"IRT".equals(appointment.getPriceCurrency())) {
            throw new BusinessRuleViolationException(
                    "این نوبت با مدل مالی قدیمی ثبت شده است و امکان پرداخت آن وجود ندارد؛ لطفاً نوبت را لغو و دوباره رزرو کنید");
        }
        BigDecimal gross = appointment.getPriceAmount();
        BigDecimal doctorNet = appointment.getDoctorNetAmount();
        BigDecimal commission = appointment.getCommissionAmount();
        BigDecimal rate = appointment.getCommissionRate();
        if (gross == null || gross.signum() <= 0 || doctorNet == null || doctorNet.signum() <= 0
                || commission == null || commission.signum() < 0
                || rate == null || rate.signum() < 0 || rate.compareTo(new BigDecimal("100")) >= 0
                || gross.compareTo(doctorNet.add(commission)) != 0
                || doctorNet.scale() > 2 || commission.scale() > 2) {
            throw new BusinessRuleViolationException(
                    "قیمت معتبر برای این نوبت در زمان رزرو ثبت نشده است");
        }
        return new AppointmentFinancials(gross, doctorNet, commission, rate,
                appointment.getCommissionPolicy());
    }

    /** Immutable appointment financial terms copied into a payment record. */
    private record AppointmentFinancials(BigDecimal gross, BigDecimal doctorNet, BigDecimal commission,
                                          BigDecimal rate, CommissionPolicy policy) {
    }

    private static BigDecimal requirePositiveToman(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleViolationException("مبلغ باید بیشتر از صفر تومان باشد");
        }
        try {
            BigDecimal normalized = amount.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 19) {
                throw new BusinessRuleViolationException("مبلغ از سقف مجاز پرداخت بیشتر است");
            }
            return normalized;
        } catch (ArithmeticException exception) {
            throw new BusinessRuleViolationException("مبلغ باید حداکثر دو رقم اعشار داشته باشد");
        }
    }
}
