package ir.ArkByte.hamyar.payment.service;

import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.PatientRefundResponse;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RefundQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final PaymentRepository payments;
    private final RefundTransactionRepository refunds;

    public RefundQueryService(PaymentRepository payments, RefundTransactionRepository refunds) {
        this.payments = payments;
        this.refunds = refunds;
    }

    public PageResponse<PatientRefundResponse> forPayment(Long paymentId, Long callerId,
                                                           RoleName callerRole, Pageable pageable) {
        if (callerRole != RoleName.PATIENT && callerRole != RoleName.ADMIN) {
            throw new ForbiddenOperationException("مشاهده سوابق بازپرداخت برای این نقش مجاز نیست");
        }
        if (callerRole == RoleName.PATIENT) {
            if (payments.findByIdAndUserId(paymentId, callerId).isEmpty()) {
                throw new ResourceNotFoundException("پرداخت یافت نشد");
            }
        } else if (!payments.existsById(paymentId)) {
            throw new ResourceNotFoundException("پرداخت یافت نشد");
        }

        Pageable bounded = PageRequest.of(Math.max(0, pageable.getPageNumber()),
                Math.max(1, Math.min(MAX_PAGE_SIZE, pageable.getPageSize())),
                pageable.getSort().isSorted() ? pageable.getSort()
                        : Sort.by(Sort.Direction.DESC, "createdAt"));
        var page = callerRole == RoleName.ADMIN
                ? refunds.findByPaymentIdOrderByCreatedAtDesc(paymentId, bounded)
                : refunds.findByPaymentIdAndPaymentUserIdOrderByCreatedAtDesc(paymentId, callerId, bounded);
        return PageMapper.toPageResponse(page, refund -> new PatientRefundResponse(
                refund.getId(), refund.getPayment().getId(), refund.getAmount(), refund.getCurrency(),
                refund.getStatus(), publicFailureCode(refund.getStatus()), statusMessage(refund),
                refund.getCreatedAt(), refund.getUpdatedAt(), refund.getCompletedAt()));
    }

    public static String publicFailureCode(RefundStatus status) {
        return switch (status) {
            case FAILED -> "REFUND_RETRY_PENDING";
            case EXHAUSTED -> "REFUND_RETRY_EXHAUSTED";
            default -> null;
        };
    }

    public static String statusMessage(RefundTransaction refund) {
        if ("MANUAL".equals(refund.getExecutionMode())) {
            return switch (refund.getStatus()) {
                case SUCCEEDED -> "بازپرداخت دستی توسط پشتیبانی تأیید و ثبت شد.";
                case EXHAUSTED -> "پردازش دستی بازپرداخت نیاز به بررسی دارد.";
                default -> "بازپرداخت دستی در انتظار تأیید نهایی پشتیبانی است.";
            };
        }
        if (refund.getStatus() == RefundStatus.SUCCEEDED
                && "WALLET".equals(refund.getExecutionMode())) {
            return "مبلغ قابل‌استرداد به کیف پول داخلی شما بازگردانده شد.";
        }
        return switch (refund.getStatus()) {
            case PENDING -> "بازپرداخت در صف پردازش قرار دارد.";
            case PROCESSING -> "بازپرداخت در حال پردازش است.";
            case SUCCEEDED -> "بازپرداخت در محیط شبیه‌سازی تأیید شد؛ انتقال بانکی انجام نشده است.";
            case FAILED -> "بازپرداخت تأیید نشده و برای تلاش مجدد برنامه‌ریزی شده است.";
            case EXHAUSTED -> "تلاش‌های خودکار بازپرداخت پایان یافته و تلاش دیگری برنامه‌ریزی نشده است.";
        };
    }
}
