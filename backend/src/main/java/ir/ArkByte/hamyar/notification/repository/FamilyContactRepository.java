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
}
