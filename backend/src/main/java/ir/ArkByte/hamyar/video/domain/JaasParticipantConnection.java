package ir.ArkByte.hamyar.video.domain;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import ir.ArkByte.hamyar.user.domain.RoleName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * One participant connection of a JaaS meeting; table {@code jaas_participant_connections}.
 *
 * <p>A row belongs to the virtual session that the room binding selected, and to nothing else. The
 * connection is identified by the JaaS identifiers of the payload: the participant's jid, the
 * participant id and the meeting session. {@code data.id} is the user id of the JWT; it names a
 * person, not a connection, so it never takes part in the connection identity.</p>
 *
 * <p>{@code joinedAt} and {@code leftAt} are the JaaS event timestamps. Either may be {@code null}
 * while the other is known: a leave can arrive before its join, and a join can arrive after a later
 * leave. The row never invents the missing edge.</p>
 *
 * <p>{@code participantUserId} and {@code participantRole} are the verified Hamyar identity of the
 * connection (P2-06). They are {@code null} together while the identity is unresolved, and they are
 * filled once from the appointment of the bound session: the doctor or the patient. A verified
 * identity is never replaced, so a reused JaaS identifier cannot move a row to another person.</p>
 */
@Entity
@Table(name = "jaas_participant_connections",
        uniqueConstraints = @UniqueConstraint(name = "uq_jaas_connections_identity",
                columnNames = {"virtual_session_id", "jaas_session_id", "participant_id",
                        "participant_jid"}))
@Getter
@Setter
public class JaasParticipantConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    /** The bound virtual session; a plain id, so this row can never load or modify the visit. */
    @Column(name = "virtual_session_id", nullable = false)
    private Long virtualSessionId;

    /** Documented top-level {@code sessionId}: one meeting session of the room. */
    @Column(name = "jaas_session_id", nullable = false, length = 100)
    private String jaasSessionId;

    /** Documented {@code data.participantId}; short, so it never identifies a row on its own. */
    @Column(name = "participant_id", nullable = false, length = 100)
    private String participantId;

    /** Documented {@code data.participantJid}: the XMPP address of one client connection. */
    @Column(name = "participant_jid", nullable = false, length = 255)
    private String participantJid;

    @Column(name = "joined_at")
    private Instant joinedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    /** Documented {@code data.disconnectReason} of the leave, when JaaS sent one. */
    @Column(name = "disconnect_reason", length = 50)
    private String disconnectReason;

    /**
     * The verified Hamyar user of this connection, or {@code null} while it is unresolved.
     *
     * <p>A plain id, like {@code virtualSessionId}: the row can never load or modify the account. The
     * database keeps the foreign key to {@code users}.</p>
     */
    @Column(name = "participant_user_id")
    private Long participantUserId;

    /** The role in the appointment, {@code DOCTOR} or {@code PATIENT}; null exactly when the user is. */
    @Enumerated(EnumType.STRING)
    @Column(name = "participant_role", length = 10)
    private RoleName participantRole;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected JaasParticipantConnection() {
    }

    public JaasParticipantConnection(Long virtualSessionId, String jaasSessionId,
                                     String participantId, String participantJid) {
        this.virtualSessionId = virtualSessionId;
        this.jaasSessionId = jaasSessionId;
        this.participantId = participantId;
        this.participantJid = participantJid;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof JaasParticipantConnection other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    /** No participant value: the jid and the id address a client and are not logged. */
    @Override
    public String toString() {
        return "JaasParticipantConnection{id=" + id + ", virtualSessionId=" + virtualSessionId + "}";
    }
}
