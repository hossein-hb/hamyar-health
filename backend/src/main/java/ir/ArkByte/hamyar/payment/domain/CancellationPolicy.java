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

/** Immutable cancellation terms; activation changes only which version applies to future cancellations. */
@Entity
@Table(name = "cancellation_policies")
public class CancellationPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private Long version;

    @Column(nullable = false)
    private boolean active;

    @NotNull
    @Column(name = "hamyar_penalty_share_rate", nullable = false, precision = 5, scale = 2, updatable = false)
    private BigDecimal hamyarPenaltyShareRate = new BigDecimal("30.00");

    @NotNull
    @Column(name = "doctor_penalty_share_rate", nullable = false, precision = 5, scale = 2, updatable = false)
    private BigDecimal doctorPenaltyShareRate = new BigDecimal("70.00");

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CancellationPolicy() { }

    public CancellationPolicy(Long version, BigDecimal hamyarShare, BigDecimal doctorShare, User createdBy) {
        this.version = version;
        this.hamyarPenaltyShareRate = hamyarShare;
        this.doctorPenaltyShareRate = doctorShare;
        this.createdBy = createdBy;
        this.active = true;
    }

    public void deactivate() { active = false; }
    public Long getId() { return id; }
    public Long getVersion() { return version; }
    public boolean isActive() { return active; }
    public BigDecimal getHamyarPenaltyShareRate() { return hamyarPenaltyShareRate; }
    public BigDecimal getDoctorPenaltyShareRate() { return doctorPenaltyShareRate; }
    public User getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
