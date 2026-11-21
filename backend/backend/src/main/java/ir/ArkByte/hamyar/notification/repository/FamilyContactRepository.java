package ir.ArkByte.hamyar.notification.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.notification.domain.FamilyContact;

/**
 * Persistence access for {@link FamilyContact} records owned by a user.
 */
@Repository
public interface FamilyContactRepository extends JpaRepository<FamilyContact, Long> {

    /** API 3.3.5: contacts of the caller with their settings. */
    List<FamilyContact> findByUserIdOrderByCreatedAtAsc(Long userId);

    /** API 3.3.6 / 3.3.7 / 3.3.8: update, delete or test a contact the caller owns. */
    Optional<FamilyContact> findByIdAndUserId(Long id, Long userId);

    /** API 4.3.1: the contact section of the personal data export. */
    List<FamilyContact> findByUserId(Long userId);

    /** Phase 4: duplicate guard on the normalised email of one owner ({@code uq_family_contact_email}). */
    boolean existsByUserIdAndEmailIgnoreCase(Long userId, String email);

    /** Phase 4: duplicate guard that ignores the row being edited. */
    boolean existsByUserIdAndEmailIgnoreCaseAndIdNot(Long userId, String email, Long id);

    /** Phase 4: per-user cap of contacts. */
    long countByUserId(Long userId);

    /** Phase 4: public verification endpoint resolves the contact from the emailed token hash. */
    Optional<FamilyContact> findByVerificationTokenHash(String tokenHash);

    /** Phase 4: public opt-out endpoint resolves the contact from its opt-out token hash. */
    Optional<FamilyContact> findByOptOutTokenHash(String tokenHash);
}
