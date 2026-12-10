package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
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
    private static final String CALLBACK_URL = "/payments/callback";

    private final PaymentRepository paymentRepository;
    private final PaymentLogRepository logRepository;
    private final UserRepository userRepository;
    private final WalletService walletService;
    private final PaymentMapper paymentMapper;
    private final PaymentGateway gateway;
    private final Clock clock;

    public PaymentService(PaymentRepository paymentRepository, PaymentLogRepository logRepository,
                          UserRepository userRepository, WalletService walletService,
                          PaymentMapper paymentMapper, PaymentGateway gateway, Clock clock) {
        this.paymentRepository = paymentRepository;
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.walletService = walletService;
        this.paymentMapper = paymentMapper;
        this.gateway = gateway;
        this.clock = clock;
    }

    @Transactional
    public PaymentInitiateResponse initiate(Long userId, BigDecimal rawAmount, String description) {
        BigDecimal amount = requirePositiveToman(rawAmount);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        Payment payment = paymentRepository.saveAndFlush(
                new Payment(user, amount, description, gateway.gatewayName()));
        RoleName callerRole = user.getRole() == null ? RoleName.PATIENT : user.getRole().getName();
        writeLog(payment, PaymentLogEvent.INITIATED, actor(userId, callerRole),
                "Payment initiated in Toman (IRT).", "{}");

        PaymentInitResult init = gateway.initiate(payment);
        if (init == null || init.authority() == null || init.authority().isBlank()
                || init.authority().length() > 120
                || (init.gatewayReference() != null && init.gatewayReference().length() > 120)
                || init.gatewayUrl() == null || init.gatewayUrl().isBlank()) {
            throw new IntegrationUnavailableException("درگاه پرداخت پاسخ معتبر ارائه نکرد");
        }
        payment.applyGatewayInit(init.authority(), init.gatewayReference(), CALLBACK_URL);
        paymentRepository.save(payment);
        return paymentMapper.toInitiateResponse(payment, init.gatewayUrl());
    }

    /** Processes only a gateway-authenticated callback; the response deliberately reveals no payment. */
    @Transactional
    public PaymentCallbackResponse processCallback(Long paymentId, Map<String, String> callbackParams) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElse(null);
        if (payment == null) {
            return new PaymentCallbackResponse(false, "Callback verification failed.");
        }
        PaymentVerifyResult verification = gateway.verify(payment,
                callbackParams == null ? Map.of() : Map.copyOf(callbackParams));
        if (verification == null) {
            throw new IntegrationUnavailableException("درگاه پرداخت پاسخ قابل بررسی ارائه نکرد");
        }
        if (!verification.authorityValid()) {
            // Do not persist attacker-controlled callback attempts: payment IDs are enumerable.
            return new PaymentCallbackResponse(false, "Callback verification failed.");
        }
        if (payment.getStatus() == PaymentStatus.APPROVED) {
            return new PaymentCallbackResponse(true, "Payment was already processed.");
        }
        writeLog(payment, PaymentLogEvent.CALLBACK_RECEIVED, "SYSTEM",
                "Gateway callback received.", "{}");
        writeLog(payment, PaymentLogEvent.VERIFIED, "SYSTEM", "Gateway verification completed.",
                "{\"authorityValid\":true,\"successful\":" + verification.successful() + "}");
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return new PaymentCallbackResponse(false, "Payment is no longer pending.");
        }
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
        approvePending(payment, null, verification.gatewayReference(), "SYSTEM", "Gateway payment verified.");
        return new PaymentCallbackResponse(true, "Payment was approved.");
    }

    @Transactional
    public PaymentResponse approveManually(Long paymentId, Long adminId) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        User admin = requireAdmin(adminId);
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
    public void expirePending(Long paymentId) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return;
        }
        payment.expire();
        paymentRepository.save(payment);
        writeLog(payment, PaymentLogEvent.EXPIRED, "SYSTEM", "Pending payment expired.", "{}");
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
        payment.approve(approvedBy, gatewayReference, clock.instant());
        paymentRepository.save(payment);
        walletService.credit(payment.getUser().getId(), payment.getAmount(), PAYMENT_REFERENCE,
                payment.getId(), "Wallet credit from approved payment " + payment.getId());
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
