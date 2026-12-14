package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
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
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "cancellation_policy_rules")
public class CancellationPolicyRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_id", nullable = false, updatable = false)
    private CancellationPolicy policy;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 10, updatable = false)
    private CancellationActor actorType;

    @NotNull
    @Column(name = "minimum_minutes_before", nullable = false, updatable = false)
    private Integer minimumMinutesBefore;

    @NotNull
    @Column(name = "penalty_rate", nullable = false, precision = 5, scale = 2, updatable = false)
    private BigDecimal penaltyRate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CancellationPolicyRule() { }

    public CancellationPolicyRule(CancellationPolicy policy, CancellationActor actorType,
                                 Integer minimumMinutesBefore, BigDecimal penaltyRate) {
        this.policy = policy;
        this.actorType = actorType;
        this.minimumMinutesBefore = minimumMinutesBefore;
        this.penaltyRate = penaltyRate;
    }

    public Long getId() { return id; }
    public CancellationPolicy getPolicy() { return policy; }
    public CancellationActor getActorType() { return actorType; }
    public Integer getMinimumMinutesBefore() { return minimumMinutesBefore; }
    public BigDecimal getPenaltyRate() { return penaltyRate; }
    public Instant getCreatedAt() { return createdAt; }
}
