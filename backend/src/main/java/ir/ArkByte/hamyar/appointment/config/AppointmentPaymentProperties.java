package ir.ArkByte.hamyar.appointment.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Payment-hold settings of appointment booking; prefix {@code hamyar.appointment}.
 *
 * <p>A new booking stays {@code PENDING_PAYMENT} for {@code paymentTimeoutMinutes} minutes before
 * it is considered expired. The value must be positive; an invalid value fails startup.</p>
 */
@ConfigurationProperties(prefix = "hamyar.appointment")
public class AppointmentPaymentProperties {

    public static final int DEFAULT_PAYMENT_TIMEOUT_MINUTES = 15;

    private int paymentTimeoutMinutes = DEFAULT_PAYMENT_TIMEOUT_MINUTES;

    public int getPaymentTimeoutMinutes() {
        return paymentTimeoutMinutes;
    }

    public void setPaymentTimeoutMinutes(int paymentTimeoutMinutes) {
        if (paymentTimeoutMinutes <= 0) {
            throw new IllegalArgumentException(
                    "hamyar.appointment.payment-timeout-minutes must be positive");
        }
        this.paymentTimeoutMinutes = paymentTimeoutMinutes;
    }

    /** Duration form of {@link #getPaymentTimeoutMinutes()} used by the booking hold. */
    public Duration paymentTimeout() {
        return Duration.ofMinutes(paymentTimeoutMinutes);
    }
}
