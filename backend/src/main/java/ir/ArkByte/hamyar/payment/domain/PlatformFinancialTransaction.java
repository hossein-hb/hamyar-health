package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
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

/** Append-only simulated platform revenue ledger. */
@Entity
@Table(name = "platform_financial_transactions")
public class PlatformFinancialTransaction {

    public enum Type { APPOINTMENT_COMMISSION, CANCELLATION_PENALTY,
        DOCTOR_CANCELLATION_PENALTY, REFUND_REVERSAL, COMMISSION_REVERSAL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private PlatformFinancialAccount account;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id", updatable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id", updatable = false)
    private Appointment appointment;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 32, updatable = false)
    private Type transactionType;

    @NotNull
    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @NotNull
    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal balanceAfter;

    @NotNull
    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "IRT";

    @NotNull @Size(max = 40)
    @Column(name = "reference_type", nullable = false, length = 40, updatable = false)
    private String referenceType;

    @NotNull
    @Column(name = "reference_id", nullable = false, updatable = false)
    private Long referenceId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PlatformFinancialTransaction() { }

    public PlatformFinancialTransaction(PlatformFinancialAccount account, Payment payment,
                                        Appointment appointment, Type transactionType,
                                        BigDecimal amount, BigDecimal balanceAfter,
                                        String referenceType, Long referenceId) {
        this.account = account;
        this.payment = payment;
        this.appointment = appointment;
        this.transactionType = transactionType;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
    }

    public Long getId() { return id; }
    public PlatformFinancialAccount getAccount() { return account; }
    public Payment getPayment() { return payment; }
    public Appointment getAppointment() { return appointment; }
    public Type getTransactionType() { return transactionType; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public String getCurrency() { return currency; }
    public String getReferenceType() { return referenceType; }
    public Long getReferenceId() { return referenceId; }
    public Instant getCreatedAt() { return createdAt; }
}
