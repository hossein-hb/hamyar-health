package ir.ArkByte.hamyar.ticket.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;

/**
 * Persistence access for {@link Ticket} rows.
 */
@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    Page<Ticket> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<Ticket> findByIdAndUserId(Long id, Long userId);

    Page<Ticket> findByStatusAndCategoryOrderByCreatedAtDesc(TicketStatus status,
                                                            TicketCategory category,
                                                            Pageable pageable);

    Page<Ticket> findByAssignedToIdOrderByCreatedAtDesc(Long assignedToId, Pageable pageable);
}
