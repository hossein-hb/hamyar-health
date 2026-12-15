package ir.ArkByte.hamyar.ticket.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.ticket.domain.TicketMessage;

/**
 * Persistence access for {@link TicketMessage} rows of a ticket thread.
 */
@Repository
public interface TicketMessageRepository extends JpaRepository<TicketMessage, Long> {

    List<TicketMessage> findByTicketIdOrderByCreatedAtAscIdAsc(Long ticketId);

    long countByTicketId(Long ticketId);

    @Query("""
            select m.ticket.id as ticketId, count(m) as total
              from TicketMessage m
             where m.ticket.id in :ticketIds
             group by m.ticket.id
            """)
    List<TicketMessageCount> countByTicketIds(@Param("ticketIds") Collection<Long> ticketIds);

    /** Projection of the message count of one ticket. */
    interface TicketMessageCount {
        Long getTicketId();

        long getTotal();
    }
}
