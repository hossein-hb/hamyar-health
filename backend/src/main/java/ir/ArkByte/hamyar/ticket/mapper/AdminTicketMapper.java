package ir.ArkByte.hamyar.ticket.mapper;

import java.util.List;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketMessageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketAssigneeSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketRequesterSummaryResponse;
import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketMessage;
import ir.ArkByte.hamyar.ticket.domain.TicketSenderType;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;

/** Stateless mapping of administrator ticket responses, including requester and assignee identity. */
@Component
public class AdminTicketMapper {

    private final TicketMapper ticketMapper;

    public AdminTicketMapper(TicketMapper ticketMapper) {
        this.ticketMapper = ticketMapper;
    }

    public AdminTicketSummaryResponse toSummary(Ticket ticket, long messageCount) {
        return new AdminTicketSummaryResponse(
                ticket.getId(),
                ticket.getCategory(),
                ticket.getIssueType(),
                ticket.getSubject(),
                ticket.getStatus(),
                ticket.getPriority(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                messageCount,
                toRequester(ticket.getUser()),
                toAssignee(ticket.getAssignedTo()));
    }

    public AdminTicketDetailResponse toDetail(Ticket ticket, List<TicketMessage> messages) {
        List<AdminTicketMessageResponse> mapped = messages.stream()
                .map(this::toMessage)
                .toList();
        User requester = ticket.getUser();
        return new AdminTicketDetailResponse(
                ticket.getId(),
                ticket.getCategory(),
                ticket.getIssueType(),
                ticket.getSubject(),
                ticket.getDescription(),
                ticket.getStatus(),
                ticket.getPriority(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                mapped.size(),
                toRequester(requester),
                requester == null ? null : requester.getEmail(),
                requester == null ? null : requester.getPhone(),
                toAssignee(ticket.getAssignedTo()),
                ticketMapper.toTransactionSummary(ticket.getWalletTransaction()),
                ticketMapper.toDoctorFinancialTransactionSummary(ticket.getDoctorFinancialTransaction()),
                ticketMapper.toAppointmentSummary(ticket.getAppointment()),
                ticket.getResolvedAt(),
                mapped);
    }

    public AdminTicketMessageResponse toMessage(TicketMessage message) {
        User sender = message.getSender();
        RoleName senderRole = sender == null || sender.getRole() == null
                ? null : sender.getRole().getName();
        TicketSenderType senderType = senderRole == RoleName.ADMIN
                ? TicketSenderType.SUPPORT : TicketSenderType.USER;
        return new AdminTicketMessageResponse(
                message.getId(),
                message.getMessage(),
                message.getCreatedAt(),
                senderType,
                sender == null ? null : sender.getId(),
                sender == null ? null : sender.getFullName(),
                senderRole);
    }

    public TicketRequesterSummaryResponse toRequester(User user) {
        if (user == null) {
            return null;
        }
        RoleName role = user.getRole() == null ? null : user.getRole().getName();
        return new TicketRequesterSummaryResponse(user.getId(), user.getFullName(), role);
    }

    public TicketAssigneeSummaryResponse toAssignee(User admin) {
        if (admin == null) {
            return null;
        }
        return new TicketAssigneeSummaryResponse(admin.getId(), admin.getFullName());
    }
}
