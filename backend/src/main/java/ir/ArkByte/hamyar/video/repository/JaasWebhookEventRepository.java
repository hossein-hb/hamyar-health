package ir.ArkByte.hamyar.video.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import jakarta.persistence.LockModeType;

/**
 * Persistence access for the verified JaaS webhook inbox (table {@code jaas_webhook_events}).
 *
 * <p>The processing methods follow one rule: a row changes only through a conditional update that
 * carries what the caller already knows (the status it expects, the claim token it holds). The
 * database decides the race, so no method needs a read-then-write sequence.</p>
 */
@Repository
public interface JaasWebhookEventRepository extends JpaRepository<JaasWebhookEvent, Long> {

    /** The row of one delivery ({@code uq_jaas_events_idempotency} guarantees a single one). */
    Optional<JaasWebhookEvent> findByIdempotencyKey(String idempotencyKey);

    boolean existsByIdempotencyKey(String idempotencyKey);

    long countByIdempotencyKey(String idempotencyKey);

    /**
     * The processing attempt holds the row until its transaction ends, so a claim cannot be recovered
     * mid-flight and the status update commits together with the handler's work.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from JaasWebhookEvent e where e.id = :id")
    Optional<JaasWebhookEvent> findByIdForUpdate(@Param("id") Long id);

    /**
     * Status of the events that already carry this session's binding (P2-09).
     *
     * <p>Only a final row can be bound ({@code ck_jaas_events_binding}), so this list describes what
     * the visit already applied. The body and its identifiers are not read.</p>
     */
    @Query("""
            select e.status, e.attempts, count(e)
              from JaasWebhookEvent e
             where e.virtualSessionId = :sessionId
             group by e.status, e.attempts
            """)
    List<Object[]> countBoundByStatus(@Param("sessionId") Long sessionId);

    /**
     * Status of the queued events of one exact room that carry no binding yet (P2-09).
     *
     * <p>A queued row cannot name a session, so the room identity that intake stored is used: the App
     * ID, the room part and the whole {@code fqn} must equal the given values. The caller passes only
     * a room it has already confirmed as the current room of one session, so these rows belong to it.
     */
    @Query("""
            select e.status, e.attempts, count(e)
              from JaasWebhookEvent e
             where e.virtualSessionId is null
               and e.appId = :appId
               and e.roomName = :room
               and e.fqn = :fqn
             group by e.status, e.attempts
            """)
    List<Object[]> countUnboundByStatusForRoom(@Param("appId") String appId,
                                               @Param("room") String room,
                                               @Param("fqn") String fqn);

    /**
     * Due events, oldest JaaS timestamp first.
     *
     * <p>Ordering uses {@code event_ts}, the timestamp JaaS signed, never {@code received_at} or the
     * identity column: delivery order is not guaranteed, so insertion order is not chronology.</p>
     */
    @Query("""
            select e.id
              from JaasWebhookEvent e
             where e.status = :pending
               and (e.nextAttemptAt is null or e.nextAttemptAt <= :now)
             order by e.eventTs asc, e.id asc
            """)
    List<Long> findDueIds(@Param("pending") JaasWebhookEventStatus pending,
                          @Param("now") Instant now,
                          Pageable pageable);

    /**
     * Takes one due PENDING row for one attempt and counts the attempt.
     *
     * <p>A single conditional statement: the first worker to run it sees {@code PENDING} and wins; any
     * later worker sees {@code PROCESSING} and updates nothing, so two workers cannot own one event.</p>
     *
     * @return {@code 1} when this call took the row, {@code 0} when it was already taken or not due
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update JaasWebhookEvent e
               set e.status = :processing,
                   e.claimToken = :token,
                   e.claimedAt = :now,
                   e.attempts = e.attempts + 1
             where e.id = :id
               and e.status = :pending
               and (e.nextAttemptAt is null or e.nextAttemptAt <= :now)
            """)
    int claim(@Param("id") Long id,
              @Param("token") String token,
              @Param("now") Instant now,
              @Param("pending") JaasWebhookEventStatus pending,
              @Param("processing") JaasWebhookEventStatus processing);

    /** Returns stale claims with attempts left to the queue, immediately claimable again. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update JaasWebhookEvent e
               set e.status = :pending,
                   e.claimToken = null,
                   e.claimedAt = null,
                   e.nextAttemptAt = :now
             where e.status = :processing
               and e.claimedAt < :staleBefore
            """)
    int releaseAbandoned(@Param("staleBefore") Instant staleBefore,
                         @Param("now") Instant now,
                         @Param("processing") JaasWebhookEventStatus processing,
                         @Param("pending") JaasWebhookEventStatus pending);

    /** Closes stale claims whose attempt budget is spent; terminal, so a poison event stops. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update JaasWebhookEvent e
               set e.status = :failed,
                   e.claimToken = null,
                   e.claimedAt = null,
                   e.processedAt = :now,
                   e.errorCode = :code
             where e.status = :processing
               and e.claimedAt < :staleBefore
               and e.attempts >= :maxAttempts
            """)
    int failAbandoned(@Param("staleBefore") Instant staleBefore,
                      @Param("now") Instant now,
                      @Param("maxAttempts") int maxAttempts,
                      @Param("processing") JaasWebhookEventStatus processing,
                      @Param("failed") JaasWebhookEventStatus failed,
                      @Param("code") String code);

    /** Puts a failed attempt back on the queue with a back-off; only the claim owner can do it. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update JaasWebhookEvent e
               set e.status = :pending,
                   e.claimToken = null,
                   e.claimedAt = null,
                   e.nextAttemptAt = :nextAttemptAt,
                   e.errorCode = :code
             where e.id = :id
               and e.status = :processing
               and e.claimToken = :token
            """)
    int reschedule(@Param("id") Long id,
                   @Param("token") String token,
                   @Param("code") String code,
                   @Param("nextAttemptAt") Instant nextAttemptAt,
                   @Param("processing") JaasWebhookEventStatus processing,
                   @Param("pending") JaasWebhookEventStatus pending);

    /** Ends a failed attempt as {@code FAILED} when no attempts are left; only the owner can do it. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update JaasWebhookEvent e
               set e.status = :failed,
                   e.claimToken = null,
                   e.claimedAt = null,
                   e.processedAt = :now,
                   e.errorCode = :code
             where e.id = :id
               and e.status = :processing
               and e.claimToken = :token
            """)
    int markFailed(@Param("id") Long id,
                   @Param("token") String token,
                   @Param("code") String code,
                   @Param("now") Instant now,
                   @Param("processing") JaasWebhookEventStatus processing,
                   @Param("failed") JaasWebhookEventStatus failed);
}
