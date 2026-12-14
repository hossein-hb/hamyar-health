package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.CreationTimestamp;

/** Versioned immutable commission terms; changing terms creates a new version. */
@Entity
@Table(name = "commission_policies")
public class CommissionPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long version;

    @NotNull
    @Column(nullable = false, precision = 5, scale = 2, updatable = false)
    private BigDecimal rate;

    @Column(nullable = false)
    private boolean active;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CommissionPolicy() {
    }

    public CommissionPolicy(Long version, BigDecimal rate, User createdBy) {
        this.version = version;
        this.rate = rate;
        this.createdBy = createdBy;
        this.active = true;
    }

    public Long getId() { return id; }
    public Long getVersion() { return version; }
    public BigDecimal getRate() { return rate; }
    public boolean isActive() { return active; }
    public User getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }

    public void deactivate() { this.active = false; }
}
