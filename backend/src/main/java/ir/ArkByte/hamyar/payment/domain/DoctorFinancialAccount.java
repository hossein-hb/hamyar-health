package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.doctor.domain.Doctor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** Internal simulated account for doctor entitlements; this is not a bank payout account. */
@Entity
@Table(name = "doctor_financial_accounts")
public class DoctorFinancialAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false, unique = true, updatable = false)
    private Doctor doctor;

    @NotNull
    @Column(name = "available_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal availableBalance = new BigDecimal("0.00");

    @NotNull
    @Column(name = "outstanding_debt", nullable = false, precision = 19, scale = 2)
    private BigDecimal outstandingDebt = new BigDecimal("0.00");

    @NotNull
    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "IRT";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DoctorFinancialAccount() {
    }

    public DoctorFinancialAccount(Doctor doctor) { this.doctor = doctor; }

    public Long getId() { return id; }
    public Doctor getDoctor() { return doctor; }
    public BigDecimal getAvailableBalance() { return availableBalance; }
    public BigDecimal getOutstandingDebt() { return outstandingDebt; }
    public String getCurrency() { return currency; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void applyBalances(BigDecimal availableBalance, BigDecimal outstandingDebt) {
        this.availableBalance = availableBalance;
        this.outstandingDebt = outstandingDebt;
    }
}
