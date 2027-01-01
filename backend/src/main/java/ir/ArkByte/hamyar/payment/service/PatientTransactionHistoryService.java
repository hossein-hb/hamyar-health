package ir.ArkByte.hamyar.payment.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.PatientFinancialTransactionResponse;
import ir.ArkByte.hamyar.payment.domain.AppointmentCancellation;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only patient financial history that merges existing appointment payments and their
 * cancellation refunds. It never writes records; payment, cancellation and refund rows stay the
 * single source of truth.
 */
@Service
@Transactional(readOnly = true)
public class PatientTransactionHistoryService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_MERGE_LIMIT = 1000;

    private final PaymentRepository payments;
    private final RefundTransactionRepository refunds;

    public PatientTransactionHistoryService(PaymentRepository payments,
                                            RefundTransactionRepository refunds) {
        this.payments = payments;
        this.refunds = refunds;
    }

    public PageResponse<PatientFinancialTransactionResponse> history(Long userId, Pageable pageable) {
        int pageNumber = Math.max(0, pageable.getPageNumber());
        int pageSize = Math.max(1, Math.min(MAX_PAGE_SIZE, pageable.getPageSize()));
        int offset = pageNumber * pageSize;
        int limit = Math.min(MAX_MERGE_LIMIT, offset + pageSize);
        if (limit <= 0) {
            return new PageResponse<>(List.of(), pageNumber, pageSize, 0, 0);
        }
        Pageable newestFirst = PageRequest.of(0, limit, Sort.by(
                Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        List<PatientFinancialTransactionResponse> entries = new ArrayList<>();
        Page<Payment> paymentPage = payments.findByUserIdAndPurpose(
                userId, PaymentPurpose.APPOINTMENT, newestFirst);
        for (Payment payment : paymentPage.getContent()) {
            entries.add(paymentEntry(payment));
        }
        Page<RefundTransaction> refundPage = refunds.findByPaymentUserIdOrderByCreatedAtDescIdDesc(
                userId, PageRequest.of(0, limit));
        for (RefundTransaction refund : refundPage.getContent()) {
            entries.add(refundEntry(refund));
        }
        entries.sort(Comparator
                .comparing(PatientFinancialTransactionResponse::createdAt,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(entry -> entry.entryType() + ":" + entry.id(),
                        Comparator.reverseOrder()));
        long total = payments.countByUserIdAndPurpose(userId, PaymentPurpose.APPOINTMENT)
                + refunds.countByPaymentUserId(userId);
        List<PatientFinancialTransactionResponse> content = offset >= entries.size()
                ? List.of()
                : List.copyOf(entries.subList(offset, Math.min(entries.size(), offset + pageSize)));
        return new PageResponse<>(content, pageNumber, pageSize, total,
                total == 0 ? 0 : (int) ((total + pageSize - 1) / pageSize));
    }

    private static PatientFinancialTransactionResponse paymentEntry(Payment payment) {
        return new PatientFinancialTransactionResponse(
                "APPOINTMENT_PAYMENT",
                payment.getId(),
                payment.getId(),
                payment.getAppointment() == null ? null : payment.getAppointment().getId(),
                null,
                payment.getAmount(),
                payment.getCapturedAmount(),
                payment.getCurrency(),
                payment.getStatus().name(),
                null,
                null,
                null,
                payment.getDoctorAllocationAmount(),
                payment.getHamyarCommissionAmount(),
                payment.getCommissionRate(),
                null,
                payment.getCreatedAt(),
                payment.getPaidAt(),
                payment.getDescription());
    }

    private static PatientFinancialTransactionResponse refundEntry(RefundTransaction refund) {
        Payment payment = refund.getPayment();
        AppointmentCancellation cancellation = refund.getCancellation();
        Long appointmentId = cancellation != null && cancellation.getAppointment() != null
                ? cancellation.getAppointment().getId()
                : payment.getAppointment() == null ? null : payment.getAppointment().getId();
        String description = refund.getRefundRequest() != null
                ? "استرداد درخواست #" + refund.getRefundRequest().getId()
                : "بازپرداخت لغو نوبت" + (appointmentId == null ? "" : " #" + appointmentId);
        String destination = switch (refund.getExecutionMode()) {
            case "WALLET" -> "WALLET";
            case "MANUAL" -> "MANUAL";
            default -> "GATEWAY";
        };
        return new PatientFinancialTransactionResponse(
                "APPOINTMENT_REFUND",
                refund.getId(),
                payment.getId(),
                appointmentId,
                refund.getId(),
                refund.getAmount(),
                payment.getCapturedAmount(),
                refund.getCurrency(),
                refund.getStatus().name(),
                RefundQueryService.statusMessage(refund),
                RefundQueryService.publicFailureCode(refund.getStatus()),
                destination,
                payment.getDoctorAllocationAmount(),
                payment.getHamyarCommissionAmount(),
                payment.getCommissionRate(),
                cancellation == null ? null : cancellation.getPatientPenaltyAmount(),
                refund.getCreatedAt(),
                refund.getCompletedAt(),
                description);
    }
}
