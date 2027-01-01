package ir.ArkByte.hamyar.payment.api.dto;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;

/** Admin/support view of a refund request plus its original payment and appointment context. */
public record AdminRefundRequestResponse(
        Long id,
        Long paymentId,
        Long appointmentId,
        Long requesterId,
        String requesterName,
        String requesterEmail,
        BigDecimal amount,
        String currency,
        String reason,
        RefundRequestStatus status,
        String statusMessage,
        Long reviewerId,
        String reviewerName,
        String decisionReason,
        Instant decidedAt,
        String executionMode,
        Long refundId,
        RefundStatus refundStatus,
        Integer refundAttemptCount,
        String providerReference,
        String failureCode,
        String failureMessage,
        PaymentStatus paymentStatus,
        PaymentPurpose paymentPurpose,
        PaymentFundingSource fundingSource,
        BigDecimal paymentAmount,
        BigDecimal capturedAmount,
        BigDecimal amountRefunded,
        BigDecimal refundReservedAmount,
        BigDecimal refundableAmount,
        String paymentGateway,
        String paymentGatewayReference,
        AppointmentStatus appointmentStatus,
        Long doctorId,
        String doctorName,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt) {
}
