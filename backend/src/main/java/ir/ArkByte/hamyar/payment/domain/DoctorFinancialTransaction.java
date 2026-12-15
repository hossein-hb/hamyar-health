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

/** Append-only simulated doctor entitlement ledger. */
@Entity
@Table(name = "doctor_financial_transactions")
public class DoctorFinancialTransaction {

    public enum Type { APPOINTMENT_EARNING, CANCELLATION_COMPENSATION, CANCELLATION_PENALTY,
        DEBT_CREATED, DEBT_REPAID, EARNING_REVERSAL, WITHDRAWAL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private DoctorFinancialAccount account;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id", updatable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id", updatable = false)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_allocation_id", updatable = false)
    private PaymentAllocation sourceAllocation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "withdrawal_id", updatable = false)
    private DoctorWithdrawal withdrawal;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 32, updatable = false)
    private Type transactionType;

    @NotNull
    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @NotNull
    @Column(name = "available_balance_after", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal availableBalanceAfter;

    @NotNull
    @Column(name = "outstanding_debt_after", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal outstandingDebtAfter;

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

    protected DoctorFinancialTransaction() { }

    public DoctorFinancialTransaction(DoctorFinancialAccount account, Payment payment,
                                      Appointment appointment, Type transactionType, BigDecimal amount,
                                      BigDecimal availableBalanceAfter, BigDecimal outstandingDebtAfter,
                                      String referenceType, Long referenceId) {
        this(account, payment, appointment, transactionType, amount, availableBalanceAfter,
                outstandingDebtAfter, referenceType, referenceId, null, null);
    }

    public DoctorFinancialTransaction(DoctorFinancialAccount account, Payment payment,
                                      Appointment appointment, Type transactionType, BigDecimal amount,
                                      BigDecimal availableBalanceAfter, BigDecimal outstandingDebtAfter,
                                      String referenceType, Long referenceId,
                                      PaymentAllocation sourceAllocation) {
        this(account, payment, appointment, transactionType, amount, availableBalanceAfter,
                outstandingDebtAfter, referenceType, referenceId, sourceAllocation, null);
    }

    public DoctorFinancialTransaction(DoctorFinancialAccount account, DoctorWithdrawal withdrawal,
                                      Type transactionType, BigDecimal amount,
                                      BigDecimal availableBalanceAfter, BigDecimal outstandingDebtAfter,
                                      String referenceType, Long referenceId) {
        this(account, null, null, transactionType, amount, availableBalanceAfter,
                outstandingDebtAfter, referenceType, referenceId, null, withdrawal);
    }

    private DoctorFinancialTransaction(DoctorFinancialAccount account, Payment payment,
                                       Appointment appointment, Type transactionType, BigDecimal amount,
                                       BigDecimal availableBalanceAfter, BigDecimal outstandingDebtAfter,
                                       String referenceType, Long referenceId,
                                       PaymentAllocation sourceAllocation, DoctorWithdrawal withdrawal) {
        this.account = account;
        this.payment = payment;
        this.appointment = appointment;
        this.transactionType = transactionType;
        this.amount = amount;
        this.availableBalanceAfter = availableBalanceAfter;
        this.outstandingDebtAfter = outstandingDebtAfter;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.sourceAllocation = sourceAllocation;
        this.withdrawal = withdrawal;
    }

    public Long getId() { return id; }
    public DoctorFinancialAccount getAccount() { return account; }
    public Payment getPayment() { return payment; }
    public Appointment getAppointment() { return appointment; }
    public PaymentAllocation getSourceAllocation() { return sourceAllocation; }
    public DoctorWithdrawal getWithdrawal() { return withdrawal; }
    public Type getTransactionType() { return transactionType; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getAvailableBalanceAfter() { return availableBalanceAfter; }
    public BigDecimal getOutstandingDebtAfter() { return outstandingDebtAfter; }
    public String getCurrency() { return currency; }
    public String getReferenceType() { return referenceType; }
    public Long getReferenceId() { return referenceId; }
    public Instant getCreatedAt() { return createdAt; }
}
