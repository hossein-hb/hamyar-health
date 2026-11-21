package ir.ArkByte.hamyar.notification.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.notification.domain.NotificationSetting;

/**
 * Persistence access for the 1:1 consent and delivery {@link NotificationSetting} of a contact.
 */
@Repository
public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, Long> {

    /**
     * API 3.3.6: read the settings of one contact before applying a consent change
     * ({@code uq_notif_settings_contact} guarantees a single row).
     */
    Optional<NotificationSetting> findByFamilyContactId(Long familyContactId);

    /** API 3.3.5: load the settings of all contacts of a user in one query. */
    @EntityGraph(attributePaths = "familyContact")
    List<NotificationSetting> findByFamilyContactIdIn(Collection<Long> familyContactIds);
}
