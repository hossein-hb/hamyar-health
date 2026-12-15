package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.doctor.domain.Doctor;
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

/** Immutable record of a completed simulated doctor withdrawal. */
@Entity
@Table(name = "doctor_withdrawals")
public class DoctorWithdrawal {

    public enum Status { COMPLETED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false, updatable = false)
    private Doctor doctor;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private DoctorFinancialAccount account;

    @NotNull
    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @NotNull
    @Column(name = "available_balance_before", nullable = false, precision = 19, scale = 2,
            updatable = false)
    private BigDecimal availableBalanceBefore;

    @NotNull
    @Column(name = "available_balance_after", nullable = false, precision = 19, scale = 2,
            updatable = false)
    private BigDecimal availableBalanceAfter;

    @NotNull
    @Column(name = "outstanding_debt_before", nullable = false, precision = 19, scale = 2,
            updatable = false)
    private BigDecimal outstandingDebtBefore;

    @NotNull
    @Column(name = "outstanding_debt_after", nullable = false, precision = 19, scale = 2,
            updatable = false)
    private BigDecimal outstandingDebtAfter;

    @NotNull
    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "IRT";

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, updatable = false)
    private Status status = Status.COMPLETED;

    @NotNull
    @Column(name = "execution_mode", nullable = false, length = 12, updatable = false)
    private String executionMode = "SIMULATED";

    @NotNull
    @Column(name = "masked_card_number", nullable = false, length = 16, updatable = false)
    private String maskedCardNumber;

    @NotNull
    @Column(name = "masked_iban", nullable = false, length = 26, updatable = false)
    private String maskedIban;

    @NotNull
    @Column(name = "idempotency_key", nullable = false, length = 80, updatable = false)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", length = 64, updatable = false)
    private String requestFingerprint;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @NotNull
    @Column(name = "completed_at", nullable = false, updatable = false)
    private Instant completedAt;

    protected DoctorWithdrawal() { }

    public DoctorWithdrawal(Doctor doctor, DoctorFinancialAccount account, BigDecimal amount,
                            BigDecimal availableBalanceBefore, BigDecimal availableBalanceAfter,
                            BigDecimal outstandingDebtBefore, BigDecimal outstandingDebtAfter,
                            String maskedCardNumber, String maskedIban, String idempotencyKey,
                            String requestFingerprint, Instant completedAt) {
        this.doctor = doctor;
        this.account = account;
        this.amount = amount;
        this.availableBalanceBefore = availableBalanceBefore;
        this.availableBalanceAfter = availableBalanceAfter;
        this.outstandingDebtBefore = outstandingDebtBefore;
        this.outstandingDebtAfter = outstandingDebtAfter;
        this.maskedCardNumber = maskedCardNumber;
        this.maskedIban = maskedIban;
        this.idempotencyKey = idempotencyKey;
        this.requestFingerprint = requestFingerprint;
        this.completedAt = completedAt;
    }

    public Long getId() { return id; }
    public Doctor getDoctor() { return doctor; }
    public DoctorFinancialAccount getAccount() { return account; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getAvailableBalanceBefore() { return availableBalanceBefore; }
    public BigDecimal getAvailableBalanceAfter() { return availableBalanceAfter; }
    public BigDecimal getOutstandingDebtBefore() { return outstandingDebtBefore; }
    public BigDecimal getOutstandingDebtAfter() { return outstandingDebtAfter; }
    public String getCurrency() { return currency; }
    public Status getStatus() { return status; }
    public String getExecutionMode() { return executionMode; }
    public String getMaskedCardNumber() { return maskedCardNumber; }
    public String getMaskedIban() { return maskedIban; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
}
