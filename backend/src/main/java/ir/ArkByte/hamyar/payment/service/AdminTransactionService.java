package ir.ArkByte.hamyar.payment.service;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.api.dto.AdminTransactionResponse;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentSpecifications;

/**
 * Read-only administrator transaction search over existing payment records. It never writes or
 * changes payment state, balances or ledger rows.
 */
@Service
@Transactional(readOnly = true)
public class AdminTransactionService {

    private static final int MAX_PAGE_SIZE = 100;

    private final PaymentRepository paymentRepository;

    public AdminTransactionService(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    public PageResponse<AdminTransactionResponse> list(PaymentPurpose purpose, PaymentStatus status,
                                                       Instant from, Instant to, Long userId,
                                                       Long doctorId, Long appointmentId, String q,
                                                       Pageable pageable) {
        Pageable bounded = pageable.getPageSize() > MAX_PAGE_SIZE
                ? org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(),
                        MAX_PAGE_SIZE, pageable.getSort())
                : pageable;
        Page<Payment> page = paymentRepository.findAll(
                PaymentSpecifications.forAdmin(purpose, status, from, to, userId, doctorId,
                        appointmentId, q),
                bounded);
        return PageMapper.toPageResponse(page, AdminTransactionService::toResponse);
    }

    private static AdminTransactionResponse toResponse(Payment payment) {
        return new AdminTransactionResponse(
                payment.getId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getPurpose(),
                payment.getFundingSource(),
                payment.getUser() == null ? null : payment.getUser().getId(),
                payment.getUser() == null ? null : payment.getUser().getFullName(),
                payment.getDoctor() == null ? null : payment.getDoctor().getId(),
                payment.getDoctor() == null || payment.getDoctor().getUser() == null
                        ? null : payment.getDoctor().getUser().getFullName(),
                payment.getAppointment() == null ? null : payment.getAppointment().getId(),
                payment.getAppointment() == null ? null : payment.getAppointment().getStatus(),
                payment.getGateway(),
                payment.getGatewayReference(),
                payment.getDescription(),
                payment.getCreatedAt(),
                payment.getPaidAt());
    }
}
