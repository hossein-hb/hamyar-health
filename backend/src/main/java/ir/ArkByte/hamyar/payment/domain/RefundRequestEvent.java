package ir.ArkByte.hamyar.payment.domain;

import java.time.Instant;

import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Append-only audit record of each refund-request state transition. */
@Entity
@Table(name = "refund_request_events")
public class RefundRequestEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "refund_request_id", nullable = false, updatable = false)
    private RefundRequest refundRequest;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 24, updatable = false)
    private RefundRequestStatus fromStatus;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 24, updatable = false)
    private RefundRequestStatus toStatus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", updatable = false)
    private User actorUser;

    @NotNull
    @Size(max = 80)
    @Column(name = "actor_label", nullable = false, length = 80, updatable = false)
    private String actorLabel;

    @Size(max = 500)
    @Column(length = 500, updatable = false)
    private String reason;

    @NotNull
    @Column(nullable = false, columnDefinition = "TEXT", updatable = false)
    private String metadata = "{}";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RefundRequestEvent() { }

    public RefundRequestEvent(RefundRequest refundRequest, RefundRequestStatus fromStatus,
                              RefundRequestStatus toStatus, User actorUser, String actorLabel,
                              String reason, String metadata, Instant createdAt) {
        this.refundRequest = refundRequest;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.actorUser = actorUser;
        this.actorLabel = actorLabel;
        this.reason = reason;
        this.metadata = metadata == null || metadata.isBlank() ? "{}" : metadata;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public RefundRequest getRefundRequest() { return refundRequest; }
    public RefundRequestStatus getFromStatus() { return fromStatus; }
    public RefundRequestStatus getToStatus() { return toStatus; }
    public User getActorUser() { return actorUser; }
    public String getActorLabel() { return actorLabel; }
    public String getReason() { return reason; }
    public String getMetadata() { return metadata; }
    public Instant getCreatedAt() { return createdAt; }
}
