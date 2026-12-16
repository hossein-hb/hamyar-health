package ir.ArkByte.hamyar.payment.mapper;

import ir.ArkByte.hamyar.payment.api.dto.PaymentInitiateResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentLogResponse;
import ir.ArkByte.hamyar.payment.api.dto.PaymentResponse;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentLog;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

    public PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(payment.getId(), payment.getUser().getId(), payment.getAmount(),
                payment.getCurrency(), payment.getStatus(), payment.getGateway(),
                payment.getGatewayReference(), payment.getDescription(), payment.getCreatedAt(),
                payment.getUpdatedAt(), payment.getPaidAt(),
                payment.getApprovedBy() == null ? null : payment.getApprovedBy().getId(),
                payment.getRejectionReason(), payment.getPurpose(), payment.getFundingSource(),
                payment.getAppointment() == null ? null : payment.getAppointment().getId(),
                payment.getAppointment() == null ? null : payment.getAppointment().getStatus(),
                payment.getDoctor() == null ? null : payment.getDoctor().getId(),
                payment.getDoctorAllocationAmount(), payment.getHamyarCommissionAmount(),
                payment.getCommissionRate());
    }

    public PaymentInitiateResponse toInitiateResponse(Payment payment, String gatewayUrl) {
        return new PaymentInitiateResponse(payment.getId(), payment.getStatus(), payment.getAmount(),
                payment.getCurrency(), gatewayUrl);
    }

    public PaymentLogResponse toLogResponse(PaymentLog log) {
        return new PaymentLogResponse(log.getId(), log.getEvent(), log.getActor(), log.getMessage(),
                log.getMetadata(), log.getCreatedAt());
    }
}
