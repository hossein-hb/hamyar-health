package ir.ArkByte.hamyar.video.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.video.domain.JaasParticipantConnection;
import ir.ArkByte.hamyar.video.repository.JaasParticipantConnectionRepository;

/**
 * Stores the JOIN and LEAVE edges of one participant connection.
 *
 * <p>The service runs inside the processing attempt of the inbox event, so the connection and the
 * {@code PROCESSED} status commit together: a failed write rolls back the status, and the event
 * returns to the queue under the P2-02 rules. It is mandatory that a transaction is already open, so
 * a caller cannot store a connection outside that attempt.</p>
 *
 * <p>Locking is database-side. The owning {@code virtual_sessions} row is locked first, which
 * serialises every JOIN and LEAVE of the same visit; then the connection row is read for update and
 * inserted when it does not exist. Two workers can therefore never both see "no row" and both
 * insert, and the unique constraint on the identity stays the last guard.</p>
 *
 * <p>The state is order-independent. A JOIN moves {@code joined_at} earlier, never later, and is
 * refused when it follows a recorded leave. A LEAVE moves {@code left_at} earlier, never later, and
 * is refused when it precedes a recorded join. The first edge of an unknown connection fills only
 * itself, so a leave never invents a join time. Every timestamp comes from the JaaS
 * {@code timestamp}, so the result does not depend on delivery order.</p>
 *
 * <p>The verified identity (P2-06) is written once, from the appointment of the locked visit, and
 * only while the row is unresolved. A later event can therefore fill a missing identity, but no
 * event can replace one: a reused JaaS identifier, a stale attempt or a duplicate delivery cannot
 * move a connection to another person. The visit lock serialises the writes of one visit, so two
 * workers cannot both see an unresolved row and both fill it with different values.</p>
 */
@Service
public class JaasParticipantConnectionService {

    private final VirtualSessionRepository sessionRepository;
    private final JaasParticipantConnectionRepository connectionRepository;
    private final JaasParticipantIdentityResolver identityResolver;

    public JaasParticipantConnectionService(VirtualSessionRepository sessionRepository,
                                            JaasParticipantConnectionRepository connectionRepository,
                                            JaasParticipantIdentityResolver identityResolver) {
        this.sessionRepository = sessionRepository;
        this.connectionRepository = connectionRepository;
        this.identityResolver = identityResolver;
    }

    /**
     * Applies one edge of a connection.
     *
     * @return {@code true} when the edge was applied or was already recorded; {@code false} when it
     *         cannot belong to this connection, or when the visit row is gone. The caller ends such
     *         an event as {@code IGNORED} and keeps it in the inbox for a later task
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean record(Long virtualSessionId, JaasParticipantEdge edge) {
        if (sessionRepository.findByIdForUpdate(virtualSessionId).isEmpty()) {
            return false;
        }
        JaasParticipantConnection connection = connectionRepository.findByIdentityForUpdate(
                        virtualSessionId, edge.jaasSessionId(), edge.participantId(),
                        edge.participantJid())
                .orElseGet(() -> new JaasParticipantConnection(virtualSessionId,
                        edge.jaasSessionId(), edge.participantId(), edge.participantJid()));

        boolean applied = edge.join() ? applyJoin(connection, edge) : applyLeave(connection, edge);
        if (!applied) {
            return false;
        }
        applyIdentity(connection, virtualSessionId, edge.jaasUserId());
        connectionRepository.save(connection);
        return true;
    }

    /**
     * Fills the verified identity of the connection, once.
     *
     * <p>An identity that is already stored is never replaced, so a stale attempt, a duplicate
     * delivery or a reused JaaS identifier cannot change who the connection belongs to. An event
     * whose user id names no party of the appointment leaves the row unresolved; the connection
     * itself is still stored, because its timing is valid on its own.</p>
     */
    private void applyIdentity(JaasParticipantConnection connection, Long virtualSessionId,
                               String jaasUserId) {
        if (connection.getParticipantUserId() != null) {
            return;
        }
        JaasParticipantIdentity identity = identityResolver.resolve(virtualSessionId, jaasUserId);
        if (identity == null) {
            return;
        }
        connection.setParticipantUserId(identity.userId());
        connection.setParticipantRole(identity.role());
    }

    /** Keeps the earliest join; refuses a join that is later than the recorded leave. */
    private boolean applyJoin(JaasParticipantConnection connection, JaasParticipantEdge edge) {
        Instant joinedAt = Instant.ofEpochMilli(edge.eventTs());
        if (connection.getLeftAt() != null && joinedAt.isAfter(connection.getLeftAt())) {
            return false;
        }
        if (connection.getJoinedAt() == null || joinedAt.isBefore(connection.getJoinedAt())) {
            connection.setJoinedAt(joinedAt);
        }
        return true;
    }

    /** Keeps the earliest leave and its reason; refuses a leave that precedes the recorded join. */
    private boolean applyLeave(JaasParticipantConnection connection, JaasParticipantEdge edge) {
        Instant leftAt = Instant.ofEpochMilli(edge.eventTs());
        if (connection.getJoinedAt() != null && leftAt.isBefore(connection.getJoinedAt())) {
            return false;
        }
        if (connection.getLeftAt() == null || leftAt.isBefore(connection.getLeftAt())) {
            connection.setLeftAt(leftAt);
            connection.setDisconnectReason(edge.disconnectReason());
        }
        return true;
    }
}
