package ir.ArkByte.hamyar.notification.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.notification.domain.Notification;

/**
 * Persistence access for the append-only in-app notification feed of a user.
 */
@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /**
     * API 3.3.1: the caller's feed, newest first via the pageable sort; {@code unreadOnly} narrows
     * it to unread rows.
     */
    @Query("""
            select n
              from Notification n
             where n.user.id = :userId
               and (:unreadOnly = false or n.isRead = false)
            """)
    Page<Notification> findFeed(@Param("userId") Long userId,
                                @Param("unreadOnly") boolean unreadOnly,
                                Pageable pageable);

    /** API 3.3.2: a notification is visible to its owner only. */
    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    /**
     * API 3.3.3: mark every unread notification of the caller as read in one statement.
     *
     * @return the number of affected rows
     */
    @Modifying(clearAutomatically = true)
    @Query("""
            update Notification n
               set n.isRead = true
             where n.user.id = :userId
               and n.isRead = false
            """)
    int markAllReadByUserId(@Param("userId") Long userId);

    /** API 4.3.1: the notification section of the personal data export. */
    List<Notification> findByUserIdOrderByCreatedAtDesc(Long userId);
}
