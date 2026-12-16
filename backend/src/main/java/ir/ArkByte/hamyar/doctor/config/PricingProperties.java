package ir.ArkByte.hamyar.doctor.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Doctor consultation fee limits in whole Toman; prefix {@code hamyar.pricing}.
 *
 * <p>Every non-null doctor fee must be a whole Toman amount between {@code minFeeToman} and
 * {@code maxFeeToman}. A null fee means that session type cannot be booked.</p>
 */
@ConfigurationProperties(prefix = "hamyar.pricing")
public class PricingProperties {

    public static final BigDecimal DEFAULT_MIN_FEE_TOMAN = new BigDecimal("10000");
    public static final BigDecimal DEFAULT_MAX_FEE_TOMAN = new BigDecimal("10000000");

    private BigDecimal minFeeToman = DEFAULT_MIN_FEE_TOMAN;
    private BigDecimal maxFeeToman = DEFAULT_MAX_FEE_TOMAN;

    public BigDecimal getMinFeeToman() {
        return minFeeToman;
    }

    public void setMinFeeToman(BigDecimal minFeeToman) {
        this.minFeeToman = minFeeToman == null ? DEFAULT_MIN_FEE_TOMAN : minFeeToman;
    }

    public BigDecimal getMaxFeeToman() {
        return maxFeeToman;
    }

    public void setMaxFeeToman(BigDecimal maxFeeToman) {
        this.maxFeeToman = maxFeeToman == null ? DEFAULT_MAX_FEE_TOMAN : maxFeeToman;
    }
}
