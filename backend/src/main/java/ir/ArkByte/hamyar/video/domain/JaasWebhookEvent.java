package ir.ArkByte.hamyar.video.domain;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * One verified JaaS webhook delivery; table {@code jaas_webhook_events}.
 *
 * <p>The row is a faithful copy of what JaaS signed: the unique {@code idempotencyKey}, the event
 * envelope and the raw JSON body. Nothing is exposed by an API, so a later task can replay the
 * mapping without asking JaaS for the events again.</p>
 *
 * <p>The one derived value is {@link #virtualSessionId}: it records which existing virtual session
 * the event was bound to at processing time, and stays {@code null} when no exact room match was
 * found. It is decided once and never recomputed on a read.</p>
 */
@Entity
@Table(name = "jaas_webhook_events")
@Getter
@Setter
public class JaasWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    /** Documented {@code idempotencyKey}; the unique constraint on the column is the dedupe. */
    @Column(name = "idempotency_key", nullable = false, length = 100, unique = true)
    private String idempotencyKey;

    @Column(name = "customer_id", length = 100)
    private String customerId;

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Column(name = "session_id", length = 100)
    private String sessionId;

    /** Documented {@code timestamp}: Unix epoch milliseconds, the source of truth for ordering. */
    @Column(name = "event_ts", nullable = false)
    private Long eventTs;

    /** Documented {@code fqn}: {@code <AppID>/<room name>}. */
    @Column(name = "fqn", length = 400)
    private String fqn;

    @Column(name = "app_id", length = 200)
    private String appId;

    /** Room part of {@code fqn}, split at intake so mapping does not parse the string again. */
    @Column(name = "room_name", length = 300)
    private String roomName;

    /** The signed JSON body, byte-for-byte as received. Private: never put in a response. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_body", nullable = false)
    private String rawBody;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private JaasWebhookEventStatus status = JaasWebhookEventStatus.PENDING;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @CreationTimestamp
    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    /** Token of the worker that owns this row while it is {@code PROCESSING}; fenced updates. */
    @Column(name = "claim_token", length = 64)
    private String claimToken;

    @Column(name = "claimed_at")
    private Instant claimedAt;

    /** Earliest moment a PENDING row may be claimed again; {@code null} means immediately. */
    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "error_code", length = 20)
    private String errorCode;

    /**
     * The session whose current room this event names, or {@code null} when it maps to none.
     *
     * <p>A plain id, not an association: the inbox needs the reference and never the entity, so this
     * row cannot load or modify a visit. The binding is decided at the end of an attempt (database
     * constraint {@code ck_jaas_events_binding}), never while the row is queued or owned.</p>
     */
    @Column(name = "virtual_session_id")
    private Long virtualSessionId;

    protected JaasWebhookEvent() {
    }

    public JaasWebhookEvent(String idempotencyKey, String eventType, Long eventTs, String rawBody) {
        this.idempotencyKey = idempotencyKey;
        this.eventType = eventType;
        this.eventTs = eventTs;
        this.rawBody = rawBody;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof JaasWebhookEvent other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    /** Never includes the body: it carries participant e-mail and display name. */
    @Override
    public String toString() {
        return "JaasWebhookEvent{id=" + id + ", eventType=" + eventType + ", status=" + status + "}";
    }
}
