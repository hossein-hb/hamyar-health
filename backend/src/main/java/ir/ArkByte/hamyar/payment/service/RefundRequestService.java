package ir.ArkByte.hamyar.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.AdminRefundRequestDetailResponse;
import ir.ArkByte.hamyar.payment.api.dto.AdminRefundRequestResponse;
import ir.ArkByte.hamyar.payment.api.dto.PatientRefundRequestResponse;
import ir.ArkByte.hamyar.payment.api.dto.RefundRequestEventResponse;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.RefundRequest;
import ir.ArkByte.hamyar.payment.domain.RefundRequestEvent;
import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundRequestEventRepository;
import ir.ArkByte.hamyar.payment.repository.RefundRequestRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Patient refund request registration, admin review and controlled execution. */
@Service
public class RefundRequestService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final List<RefundRequestStatus> OPEN_STATUSES = List.of(
            RefundRequestStatus.PENDING_REVIEW, RefundRequestStatus.APPROVED,
            RefundRequestStatus.PROCESSING, RefundRequestStatus.FAILED,
            RefundRequestStatus.EXHAUSTED, RefundRequestStatus.MANUAL_PROCESSING);

    private final PaymentRepository payments;
    private final RefundTransactionRepository refunds;
    private final RefundRequestRepository requests;
    private final RefundRequestEventRepository events;
    private final UserRepository users;
    private final WalletService walletService;
    private final CancellationFinancialLedgerService financialLedgers;
    private final PaymentGateway gateway;
    private final RefundRequestStateService states;
    private final Clock clock;

    public RefundRequestService(PaymentRepository payments, RefundTransactionRepository refunds,
                                RefundRequestRepository requests,
                                RefundRequestEventRepository events, UserRepository users,
                                WalletService walletService,
                                CancellationFinancialLedgerService financialLedgers,
                                PaymentGateway gateway, RefundRequestStateService states,
                                Clock clock) {
        this.payments = payments;
        this.refunds = refunds;
        this.requests = requests;
        this.events = events;
        this.users = users;
        this.walletService = walletService;
        this.financialLedgers = financialLedgers;
        this.gateway = gateway;
        this.states = states;
        this.clock = clock;
    }

    @Transactional
    public PatientRefundRequestResponse create(Long requesterId, Long paymentId, BigDecimal rawAmount,
                                               String rawReason, String rawIdempotencyKey) {
        String idempotencyKey = requireIdempotencyKey(rawIdempotencyKey);
        String reason = requireReason(rawReason);
        BigDecimal amount = requireAmount(rawAmount);

        Payment payment = payments.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        if (payment.getUser() == null || !requesterId.equals(payment.getUser().getId())) {
            throw new ResourceNotFoundException("پرداخت یافت نشد");
        }

        var replay = requests.findByRequesterIdAndIdempotencyKey(requesterId, idempotencyKey);
        if (replay.isPresent()) {
            RefundRequest existing = replay.get();
            if (!existing.getPayment().getId().equals(paymentId)
                    || existing.getAmount().compareTo(amount) != 0
                    || !existing.getReason().equals(reason)) {
                throw ConflictException.invalidState(
                        "کلید Idempotency-Key قبلاً برای درخواست دیگری استفاده شده است");
            }
            return toPatient(existing);
        }

        requireRefundablePayment(payment, amount);
        if (requests.existsByPaymentIdAndStatusIn(paymentId, OPEN_STATUSES)) {
            throw ConflictException.invalidState("برای این پرداخت یک درخواست استرداد باز وجود دارد");
        }

        Instant now = clock.instant();
        User requester = payment.getUser();
        RefundRequest request = requests.saveAndFlush(
                new RefundRequest(payment, requester, amount, reason, idempotencyKey));
        states.recordEvent(request, null, RefundRequestStatus.PENDING_REVIEW, requester,
                "PATIENT:" + requester.getId(), reason,
                "{\"amount\":" + amount.toPlainString() + ",\"paymentId\":" + paymentId + "}",
                now);
        return toPatient(request);
    }

    @Transactional(readOnly = true)
    public PageResponse<PatientRefundRequestResponse> listPatient(Long requesterId, Long paymentId,
                                                                  Pageable pageable) {
        Pageable bounded = bounded(pageable);
        Page<RefundRequest> page = paymentId == null
                ? requests.findByRequesterIdOrderByCreatedAtDescIdDesc(requesterId, bounded)
                : requests.findByRequesterIdAndPaymentIdOrderByCreatedAtDescIdDesc(
                        requesterId, paymentId, bounded);
        return PageMapper.toPageResponse(page, this::toPatient);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminRefundRequestResponse> listAdmin(RefundRequestStatus status,
                                                              Pageable pageable) {
        Pageable bounded = bounded(pageable);
        Page<RefundRequest> page = status == null
                ? requests.findAllByOrderByCreatedAtDescIdDesc(bounded)
                : requests.findByStatusOrderByCreatedAtDescIdDesc(status, bounded);
        return PageMapper.toPageResponse(page, this::toAdmin);
    }

    @Transactional(readOnly = true)
    public AdminRefundRequestDetailResponse detailAdmin(Long requestId) {
        RefundRequest request = requests.findWithRelationsById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("درخواست استرداد یافت نشد"));
        List<RefundRequestEventResponse> history = events
                .findByRefundRequestIdOrderByCreatedAtAscIdAsc(requestId).stream()
                .map(RefundRequestService::toEvent).toList();
        return new AdminRefundRequestDetailResponse(toAdmin(request), history);
    }

    @Transactional
    public AdminRefundRequestResponse approve(Long adminId, Long requestId, String rawReason) {
        String reason = requireReason(rawReason);
        RefundRequest snapshot = requests.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("درخواست استرداد یافت نشد"));
        Long paymentId = snapshot.getPayment().getId();

        Payment payment = payments.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        RefundRequest request = requests.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("درخواست استرداد یافت نشد"));
        if (request.getStatus() != RefundRequestStatus.PENDING_REVIEW) {
            throw ConflictException.invalidState("این درخواست استرداد قبلاً بررسی شده است");
        }
        User admin = requireAdmin(adminId);
        requireRefundablePayment(payment, request.getAmount());

        Instant now = clock.instant();
        String adminLabel = "ADMIN:" + admin.getId();
        if (payment.getFundingSource() == PaymentFundingSource.WALLET) {
            walletService.lockWalletForUpdate(payment.getUser().getId());
            request.approve(admin, reason, "WALLET", now);
            payment.reserveRefund(request.getAmount());
            payments.save(payment);
            RefundTransaction refund = refunds.saveAndFlush(new RefundTransaction(payment, request,
                    request.getAmount(), "REFUND-REQ-" + request.getId(), now, "WALLET"));
            payment.completeRefund(request.getAmount());
            refund.markWalletSucceeded(now);
            payments.save(payment);
            refunds.save(refund);
            walletService.credit(payment.getUser().getId(), request.getAmount(), "REFUND_REQUEST",
                    request.getId(), "Wallet refund for refund request " + request.getId());
            requests.save(request);
            states.recordEvent(request, RefundRequestStatus.PENDING_REVIEW,
                    RefundRequestStatus.APPROVED, admin, adminLabel, reason,
                    "{\"executionMode\":\"WALLET\",\"refundId\":" + refund.getId() + "}", now);
            financialLedgers.finalizeRefundRequest(payment, request);
            request.transitionTo(RefundRequestStatus.SUCCEEDED, now);
            requests.save(request);
            states.recordEvent(request, RefundRequestStatus.APPROVED,
                    RefundRequestStatus.SUCCEEDED, admin, adminLabel,
                    "بازپرداخت داخلی کیف پول تکمیل شد",
                    "{\"executionMode\":\"WALLET\",\"refundId\":" + refund.getId() + "}", now);
            return toAdmin(request);
        }

        String mode = gateway.supportsAutomatedRefunds() ? "SIMULATED" : "MANUAL";
        request.approve(admin, reason, mode, now);
        payment.reserveRefund(request.getAmount());
        payments.save(payment);
        RefundTransaction refund = refunds.saveAndFlush(new RefundTransaction(payment, request,
                request.getAmount(), "REFUND-REQ-" + request.getId(), now, mode));
        requests.save(request);
        states.recordEvent(request, RefundRequestStatus.PENDING_REVIEW,
                RefundRequestStatus.APPROVED, admin, adminLabel, reason,
                "{\"executionMode\":\"" + mode + "\",\"refundId\":" + refund.getId() + "}", now);
        if ("MANUAL".equals(mode)) {
            request.transitionTo(RefundRequestStatus.MANUAL_PROCESSING, now);
            requests.save(request);
            states.recordEvent(request, RefundRequestStatus.APPROVED,
                    RefundRequestStatus.MANUAL_PROCESSING, null, "SYSTEM",
                    "درگاه پرداخت از بازپرداخت خودکار پشتیبانی نمی‌کند؛ پردازش دستی لازم است",
                    "{\"refundId\":" + refund.getId() + "}", now);
        }
        return toAdmin(request);
    }

    @Transactional
    public AdminRefundRequestResponse reject(Long adminId, Long requestId, String rawReason) {
        String reason = requireReason(rawReason);
        RefundRequest request = requests.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("درخواست استرداد یافت نشد"));
        if (request.getStatus() != RefundRequestStatus.PENDING_REVIEW) {
            throw ConflictException.invalidState("این درخواست استرداد قبلاً بررسی شده است");
        }
        User admin = requireAdmin(adminId);
        Instant now = clock.instant();
        request.reject(admin, reason, now);
        requests.save(request);
        states.recordEvent(request, RefundRequestStatus.PENDING_REVIEW,
                RefundRequestStatus.REJECTED, admin, "ADMIN:" + admin.getId(), reason, "{}", now);
        return toAdmin(request);
    }

    @Transactional
    public AdminRefundRequestResponse completeManual(Long adminId, Long requestId,
                                                     String rawReference, String rawNote) {
        String reference = requireReference(rawReference);
        String note = rawNote == null || rawNote.isBlank() ? null : rawNote.trim();
        if (note != null && note.length() > 500) {
            throw new BusinessRuleViolationException("توضیح حداکثر ۵۰۰ نویسه است");
        }
        RefundRequest snapshot = requests.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("درخواست استرداد یافت نشد"));
        Long paymentId = snapshot.getPayment().getId();

        Payment payment = payments.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("پرداخت یافت نشد"));
        RefundTransaction refund = refunds.findByRefundRequestIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("بازپرداخت یافت نشد"));
        RefundRequest request = requests.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("درخواست استرداد یافت نشد"));
        User admin = requireAdmin(adminId);
        if (request.getStatus() != RefundRequestStatus.MANUAL_PROCESSING
                || !"MANUAL".equals(request.getExecutionMode())
                || refund.getStatus() != ir.ArkByte.hamyar.payment.domain.RefundStatus.PENDING) {
            throw ConflictException.invalidState("این درخواست در وضعیت پردازش دستی قابل تکمیل نیست");
        }
        if (!request.getPayment().getId().equals(payment.getId())) {
            throw new IllegalStateException("Refund request payment mismatch");
        }

        Instant now = clock.instant();
        payment.completeRefund(request.getAmount());
        refund.markSucceeded(reference, now);
        payments.save(payment);
        refunds.save(refund);
        financialLedgers.finalizeRefundRequest(payment, request);

        request.transitionTo(RefundRequestStatus.SUCCEEDED, now);
        requests.save(request);
        String eventReason = note == null ? "بازپرداخت دستی توسط پشتیبانی تأیید و ثبت شد" : note;
        states.recordEvent(request, RefundRequestStatus.MANUAL_PROCESSING,
                RefundRequestStatus.SUCCEEDED, admin, "ADMIN:" + admin.getId(), eventReason,
                "{\"refundId\":" + refund.getId() + ",\"reference\":\""
                        + RefundRequestStateService.escapeJson(reference) + "\"}", now);
        return toAdmin(request);
    }

    public static String statusMessage(RefundRequestStatus status, String executionMode) {
        return switch (status) {
            case PENDING_REVIEW -> "درخواست استرداد ثبت شد و در انتظار بررسی پشتیبانی است.";
            case APPROVED -> "درخواست استرداد تأیید شد و در صف پردازش قرار دارد.";
            case PROCESSING -> "بازپرداخت در حال پردازش توسط درگاه است.";
            case SUCCEEDED -> {
                if ("WALLET".equals(executionMode)) {
                    yield "مبلغ به کیف پول داخلی شما بازگردانده شد.";
                }
                if ("MANUAL".equals(executionMode)) {
                    yield "بازپرداخت دستی توسط پشتیبانی تأیید و ثبت شد.";
                }
                yield "بازپرداخت در محیط شبیه‌سازی تأیید شد؛ انتقال بانکی انجام نشده است.";
            }
            case FAILED -> "بازپرداخت توسط درگاه تأیید نشد و برای تلاش مجدد برنامه‌ریزی شده است.";
            case EXHAUSTED -> "تلاش‌های خودکار بازپرداخت پایان یافته و نیاز به بررسی دستی دارد.";
            case MANUAL_PROCESSING ->
                    "درخواست تأیید شد؛ درگاه بازپرداخت خودکار ندارد و بازپرداخت دستی توسط پشتیبانی در حال انجام است.";
            case REJECTED -> "درخواست استرداد توسط پشتیبانی رد شد.";
        };
    }

    private PatientRefundRequestResponse toPatient(RefundRequest request) {
        RefundTransaction refund = refunds.findByRefundRequestId(request.getId()).orElse(null);
        return new PatientRefundRequestResponse(
                request.getId(),
                request.getPayment().getId(),
                request.getAppointment() == null ? null : request.getAppointment().getId(),
                request.getAmount(),
                request.getCurrency(),
                request.getReason(),
                request.getStatus(),
                statusMessage(request.getStatus(), request.getExecutionMode()),
                request.getExecutionMode(),
                request.getDecisionReason(),
                request.getDecidedAt(),
                refund == null ? null : refund.getId(),
                refund == null ? null : refund.getStatus(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                request.getCompletedAt());
    }

    private AdminRefundRequestResponse toAdmin(RefundRequest request) {
        Payment payment = request.getPayment();
        RefundTransaction refund = refunds.findByRefundRequestId(request.getId()).orElse(null);
        User requester = request.getRequester();
        User reviewer = request.getReviewer();
        return new AdminRefundRequestResponse(
                request.getId(),
                payment.getId(),
                request.getAppointment() == null ? null : request.getAppointment().getId(),
                requester.getId(),
                requester.getFullName(),
                requester.getEmail(),
                request.getAmount(),
                request.getCurrency(),
                request.getReason(),
                request.getStatus(),
                statusMessage(request.getStatus(), request.getExecutionMode()),
                reviewer == null ? null : reviewer.getId(),
                reviewer == null ? null : reviewer.getFullName(),
                request.getDecisionReason(),
                request.getDecidedAt(),
                request.getExecutionMode(),
                refund == null ? null : refund.getId(),
                refund == null ? null : refund.getStatus(),
                refund == null ? null : refund.getAttemptCount(),
                refund == null ? null : refund.getGatewayReference(),
                refund == null ? null : refund.getFailureCode(),
                refund == null ? null : refund.getFailureMessage(),
                payment.getStatus(),
                payment.getPurpose(),
                payment.getFundingSource(),
                payment.getAmount(),
                payment.getCapturedAmount(),
                payment.getAmountRefunded(),
                payment.getRefundReservedAmount(),
                payment.getRefundableAmount(),
                payment.getGateway(),
                payment.getGatewayReference(),
                request.getAppointment() == null ? null : request.getAppointment().getStatus(),
                payment.getDoctor() == null ? null : payment.getDoctor().getId(),
                payment.getDoctor() == null || payment.getDoctor().getUser() == null
                        ? null : payment.getDoctor().getUser().getFullName(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                request.getCompletedAt());
    }

    private static RefundRequestEventResponse toEvent(RefundRequestEvent event) {
        return new RefundRequestEventResponse(
                event.getId(),
                event.getFromStatus(),
                event.getToStatus(),
                event.getActorUser() == null ? null : event.getActorUser().getId(),
                event.getActorLabel(),
                event.getReason(),
                event.getMetadata(),
                event.getCreatedAt());
    }

    private void requireRefundablePayment(Payment payment, BigDecimal amount) {
        if (payment.getPurpose() != PaymentPurpose.APPOINTMENT) {
            throw new BusinessRuleViolationException("درخواست استرداد فقط برای پرداخت نوبت ممکن است");
        }
        if (payment.getAppointment() == null) {
            throw new BusinessRuleViolationException("پرداخت به نوبت متصل نیست");
        }
        if (payment.getAppointment().getStatus() == AppointmentStatus.CANCELLED
                || payment.getAppointment().getStatus() == AppointmentStatus.EXPIRED) {
            throw ConflictException.invalidState(
                    "برای نوبت لغوشده یا منقضی‌شده درخواست استرداد جدید ثبت نمی‌شود");
        }
        if (payment.getStatus() != PaymentStatus.APPROVED
                && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw ConflictException.invalidState("این پرداخت در وضعیت قابل استرداد نیست");
        }
        if (payment.getCapturedAmount() == null || payment.getCapturedAmount().signum() <= 0) {
            throw new BusinessRuleViolationException("مبلغی برای این پرداخت وصول نشده است");
        }
        if (amount.compareTo(payment.getRefundableAmount()) > 0) {
            throw new BusinessRuleViolationException(
                    "مبلغ درخواستی از مبلغ قابل استرداد این پرداخت بیشتر است");
        }
    }

    private User requireAdmin(Long adminId) {
        User admin = users.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));
        if (admin.getRole() == null || admin.getRole().getName() != RoleName.ADMIN) {
            throw new ForbiddenOperationException("بررسی درخواست استرداد فقط برای مدیر مجاز است");
        }
        return admin;
    }

    private static String requireIdempotencyKey(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolationException("هدر Idempotency-Key الزامی است");
        }
        String key = value.trim();
        if (key.length() > 80) {
            throw new BusinessRuleViolationException("طول Idempotency-Key حداکثر ۸۰ نویسه است");
        }
        return key;
    }

    private static String requireReason(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolationException("دلیل الزامی است");
        }
        String reason = value.trim();
        if (reason.length() > 500) {
            throw new BusinessRuleViolationException("دلیل حداکثر ۵۰۰ نویسه است");
        }
        return reason;
    }

    private static String requireReference(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolationException("شناسه مرجع بازپرداخت دستی الزامی است");
        }
        String reference = value.trim();
        if (reference.length() > 120) {
            throw new BusinessRuleViolationException("شناسه مرجع حداکثر ۱۲۰ نویسه است");
        }
        return reference;
    }

    private static BigDecimal requireAmount(BigDecimal value) {
        if (value == null || value.signum() <= 0) {
            throw new BusinessRuleViolationException("مبلغ درخواست استرداد باید بیشتر از صفر باشد");
        }
        BigDecimal normalized;
        try {
            normalized = value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new BusinessRuleViolationException("مبلغ باید حداکثر دو رقم اعشار داشته باشد");
        }
        if (normalized.precision() > 19) {
            throw new BusinessRuleViolationException("مبلغ از سقف مجاز بیشتر است");
        }
        return normalized;
    }

    private static Pageable bounded(Pageable pageable) {
        int page = Math.max(0, pageable == null ? 0 : pageable.getPageNumber());
        int size = Math.max(1, Math.min(MAX_PAGE_SIZE,
                pageable == null ? 20 : pageable.getPageSize()));
        return PageRequest.of(page, size);
    }
}
