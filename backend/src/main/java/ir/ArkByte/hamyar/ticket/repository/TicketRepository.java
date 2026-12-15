package ir.ArkByte.hamyar.ticket.repository;

import java.util.Collection;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;

/**
 * Persistence access for {@link Ticket} rows.
 */
@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    Page<Ticket> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<Ticket> findByIdAndUserId(Long id, Long userId);

    Page<Ticket> findByStatusAndCategoryOrderByCreatedAtDesc(TicketStatus status,
                                                            TicketCategory category,
                                                            Pageable pageable);

    Page<Ticket> findByAssignedToIdOrderByCreatedAtDesc(Long assignedToId, Pageable pageable);

    long countByStatus(TicketStatus status);

    long countByAssignedToIsNull();

    /** Anti-spam: the caller already has an active ticket for this appointment. */
    boolean existsByUserIdAndAppointmentIdAndStatusIn(Long userId, Long appointmentId,
                                                     Collection<TicketStatus> statuses);

    /** Anti-spam: the caller already has an active ticket for this wallet transaction. */
    boolean existsByUserIdAndWalletTransactionIdAndStatusIn(Long userId, Long walletTransactionId,
                                                           Collection<TicketStatus> statuses);

    /** Anti-spam: the caller already has an active ticket for this doctor financial transaction. */
    boolean existsByUserIdAndDoctorFinancialTransactionIdAndStatusIn(
            Long userId, Long doctorFinancialTransactionId, Collection<TicketStatus> statuses);
}
