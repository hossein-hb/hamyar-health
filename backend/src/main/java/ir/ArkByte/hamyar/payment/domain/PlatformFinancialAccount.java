package ir.ArkByte.hamyar.payment.domain;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.UpdateTimestamp;

/** Hamyar's dedicated accounting account; it is not associated with an ADMIN user. */
@Entity
@Table(name = "platform_financial_accounts")
public class PlatformFinancialAccount {

    @Id
    @Column(nullable = false)
    private Short id = 1;

    @NotNull
    @Column(nullable = false, length = 30, updatable = false)
    private String name = "HAMYAR";

    @NotNull
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance = new BigDecimal("0.00");

    @NotNull
    @Column(nullable = false, length = 3, insertable = false, updatable = false)
    private String currency = "IRT";

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PlatformFinancialAccount() { }

    public Short getId() { return id; }
    public String getName() { return name; }
    public BigDecimal getBalance() { return balance; }
    public String getCurrency() { return currency; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void applyBalance(BigDecimal balance) { this.balance = balance; }
}
