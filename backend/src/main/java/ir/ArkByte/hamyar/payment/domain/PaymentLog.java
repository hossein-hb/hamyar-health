package ir.ArkByte.hamyar.payment.domain;

import java.time.Instant;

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
import org.hibernate.annotations.CreationTimestamp;

/** Append-only payment event record. Metadata is JSON containing only non-secret data. */
@Entity
@Table(name = "payment_logs")
public class PaymentLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, updatable = false)
    private Payment payment;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "event", nullable = false, length = 24, updatable = false)
    private PaymentLogEvent event;

    @NotNull
    @Size(max = 80)
    @Column(name = "actor", nullable = false, length = 80, updatable = false)
    private String actor;

    @Size(max = 500)
    @Column(name = "message", length = 500, updatable = false)
    private String message;

    @NotNull
    @Column(name = "metadata", nullable = false, columnDefinition = "TEXT", updatable = false)
    private String metadata = "{}";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PaymentLog() {
    }

    public PaymentLog(Payment payment, PaymentLogEvent event, String actor, String message,
                      String metadata) {
        this.payment = payment;
        this.event = event;
        this.actor = actor;
        this.message = message;
        this.metadata = metadata == null ? "{}" : metadata;
    }

    public Long getId() { return id; }
    public Payment getPayment() { return payment; }
    public PaymentLogEvent getEvent() { return event; }
    public String getActor() { return actor; }
    public String getMessage() { return message; }
    public String getMetadata() { return metadata; }
    public Instant getCreatedAt() { return createdAt; }
}
