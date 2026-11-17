package ir.ArkByte.hamyar.appointment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.appointment.domain.BookingProposal;

/**
 * Persistence access for resumable voice/text {@link BookingProposal} drafts.
 */
@Repository
public interface BookingProposalRepository extends JpaRepository<BookingProposal, Long> {

    /** API 3.6.2-3.6.5: a proposal is visible to its owner only. */
    Optional<BookingProposal> findByIdAndUserId(Long id, Long userId);

    /** API 4.3.1: the proposal section of the personal data export. */
    List<BookingProposal> findByUserIdOrderByCreatedAtDesc(Long userId);
}
