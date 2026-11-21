package ir.ArkByte.hamyar.notification.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.notification.domain.DeliveryStatus;
import ir.ArkByte.hamyar.notification.domain.DeliveryType;
import ir.ArkByte.hamyar.notification.domain.NotificationDelivery;

/**
 * Persistence access for the outbound delivery log in {@code notification_deliveries}.
 */
@Repository
public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {

    /**
     * Retry drain of the delivery worker: pending rows plus previously failed ones whose
     * {@code attempt_count} is still below the retry budget.
     */
    List<NotificationDelivery> findByStatusIn(Collection<DeliveryStatus> statuses);

    /** Phase 4: hourly test-message cap of one contact. */
    long countByFamilyContactIdAndNotificationTypeAndCreatedAtAfter(Long familyContactId,
                                                                    DeliveryType notificationType,
                                                                    Instant since);
}
