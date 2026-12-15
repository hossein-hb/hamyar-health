package ir.ArkByte.hamyar.ticket.mapper;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.ticket.api.dto.TicketAppointmentSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketCategoryMetaResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketDoctorFinancialTransactionSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketIssueOptionResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketMessageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketMetaResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketWalletTransactionSummaryResponse;
import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssuePolicy;
import ir.ArkByte.hamyar.ticket.domain.TicketMessage;
import ir.ArkByte.hamyar.ticket.domain.TicketSenderType;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.wallet.domain.WalletTransaction;

/**
 * Stateless mapping of ticket responses.
 *
 * <p>Requires fetched: the ticket's linked transaction or appointment (including appointment
 * patient and doctor user) must be loadable inside the service transaction. Admin sender identity
 * is never mapped; a non-owner sender is always shown as "پشتیبان همیار".</p>
 */
@Component
public class TicketMapper {

    public static final String SUPPORT_LABEL = "پشتیبان همیار";
    public static final String USER_LABEL = "کاربر";

    public TicketSummaryResponse toSummary(Ticket ticket, long messageCount) {
        return new TicketSummaryResponse(
                ticket.getId(),
                ticket.getCategory(),
                ticket.getIssueType(),
                ticket.getSubject(),
                ticket.getStatus(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                messageCount);
    }

    public TicketDetailResponse toDetail(Ticket ticket, List<TicketMessage> messages) {
        Long ownerId = ticket.getUser() == null ? null : ticket.getUser().getId();
        List<TicketMessageResponse> mapped = messages.stream()
                .map(message -> toMessage(message, ownerId))
                .toList();
        return new TicketDetailResponse(
                ticket.getId(),
                ticket.getCategory(),
                ticket.getIssueType(),
                ticket.getSubject(),
                ticket.getDescription(),
                ticket.getStatus(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                mapped.size(),
                toTransactionSummary(ticket.getWalletTransaction()),
                toDoctorFinancialTransactionSummary(ticket.getDoctorFinancialTransaction()),
                toAppointmentSummary(ticket.getAppointment()),
                ticket.getResolvedAt(),
                mapped);
    }

    public TicketMessageResponse toMessage(TicketMessage message, Long ownerId) {
        Long senderId = message.getSender() == null ? null : message.getSender().getId();
        boolean support = !Objects.equals(senderId, ownerId);
        return new TicketMessageResponse(
                message.getId(),
                message.getMessage(),
                message.getCreatedAt(),
                support ? TicketSenderType.SUPPORT : TicketSenderType.USER,
                support ? SUPPORT_LABEL : USER_LABEL);
    }

    public TicketMetaResponse toMeta(RoleName role) {
        List<TicketCategoryMetaResponse> categories = Arrays.stream(TicketCategory.values())
                .map(category -> new TicketCategoryMetaResponse(
                        category,
                        category.label(),
                        TicketIssuePolicy.allowedIssueTypes(role, category).stream()
                                .map(issue -> new TicketIssueOptionResponse(issue, issue.label()))
                                .toList()))
                .filter(category -> !category.issueTypes().isEmpty())
                .toList();
        return new TicketMetaResponse(categories);
    }

    public TicketWalletTransactionSummaryResponse toTransactionSummary(WalletTransaction transaction) {
        if (transaction == null) {
            return null;
        }
        return new TicketWalletTransactionSummaryResponse(
                transaction.getId(),
                transaction.getType(),
                transaction.getAmount(),
                transaction.getBalanceAfter(),
                transaction.getReferenceType(),
                transaction.getReferenceId(),
                transaction.getDescription(),
                transaction.getCreatedAt());
    }

    public TicketDoctorFinancialTransactionSummaryResponse toDoctorFinancialTransactionSummary(
            DoctorFinancialTransaction transaction) {
        if (transaction == null) {
            return null;
        }
        return new TicketDoctorFinancialTransactionSummaryResponse(
                transaction.getId(),
                transaction.getTransactionType() == null ? null : transaction.getTransactionType().name(),
                transaction.getAmount(),
                transaction.getAvailableBalanceAfter(),
                transaction.getOutstandingDebtAfter(),
                transaction.getCurrency(),
                transaction.getReferenceType(),
                transaction.getReferenceId(),
                transaction.getAppointment() == null ? null : transaction.getAppointment().getId(),
                transaction.getPayment() == null ? null : transaction.getPayment().getId(),
                transaction.getCreatedAt());
    }

    public TicketAppointmentSummaryResponse toAppointmentSummary(Appointment appointment) {
        if (appointment == null) {
            return null;
        }
        String doctorName = appointment.getDoctor() == null || appointment.getDoctor().getUser() == null
                ? null : appointment.getDoctor().getUser().getFullName();
        String patientName = appointment.getPatient() == null
                ? null : appointment.getPatient().getFullName();
        return new TicketAppointmentSummaryResponse(
                appointment.getId(),
                appointment.getStartAt(),
                appointment.getEndAt(),
                appointment.getSessionType(),
                appointment.getStatus(),
                doctorName,
                patientName);
    }
}
