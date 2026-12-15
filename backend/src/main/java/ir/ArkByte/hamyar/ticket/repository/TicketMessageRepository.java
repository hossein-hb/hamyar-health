package ir.ArkByte.hamyar.ticket.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.ticket.domain.TicketMessage;

/**
 * Persistence access for {@link TicketMessage} rows of a ticket thread.
 */
@Repository
public interface TicketMessageRepository extends JpaRepository<TicketMessage, Long> {

    List<TicketMessage> findByTicketIdOrderByCreatedAtAscIdAsc(Long ticketId);
}
