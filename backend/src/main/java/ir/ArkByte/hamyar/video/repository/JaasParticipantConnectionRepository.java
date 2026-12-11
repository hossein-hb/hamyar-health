package ir.ArkByte.hamyar.video.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.video.domain.JaasParticipantConnection;
import jakarta.persistence.LockModeType;

/**
 * Persistence access for the participant connections of one visit (table
 * {@code jaas_participant_connections}).
 *
 * <p>The identity of a connection is the visit, the JaaS meeting session, the participant id and
 * the participant jid. The unique constraint on exactly these columns is what keeps a duplicate
 * JOIN or a repeated LEAVE to one row.</p>
 */
@Repository
public interface JaasParticipantConnectionRepository
        extends JpaRepository<JaasParticipantConnection, Long> {

    /**
     * The one connection of this identity, locked for update.
     *
     * <p>The caller already holds the lock of the owning visit, so a JOIN and a LEAVE of the same
     * identity cannot both read "no row" and both insert.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c
              from JaasParticipantConnection c
             where c.virtualSessionId = :virtualSessionId
               and c.jaasSessionId = :jaasSessionId
               and c.participantId = :participantId
               and c.participantJid = :participantJid
            """)
    Optional<JaasParticipantConnection> findByIdentityForUpdate(
            @Param("virtualSessionId") Long virtualSessionId,
            @Param("jaasSessionId") String jaasSessionId,
            @Param("participantId") String participantId,
            @Param("participantJid") String participantJid);

    /** All connections of one visit, earliest join first; rows without a join come last. */
    List<JaasParticipantConnection> findByVirtualSessionIdOrderByJoinedAtAsc(Long virtualSessionId);
}
