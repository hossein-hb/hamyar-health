package ir.ArkByte.hamyar.appointment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the appointment payment-expiry scheduler; prefix
 * {@code hamyar.appointment.payment-expiry}.
 *
 * <p>The scheduler is enabled by default. When {@code enabled=false} its component is not created,
 * so no scheduled job runs at all. The scan interval and batch size must be positive; an invalid
 * value fails startup.</p>
 */
@ConfigurationProperties(prefix = "hamyar.appointment.payment-expiry")
public class AppointmentPaymentExpiryProperties {

    public static final boolean DEFAULT_ENABLED = true;
    public static final long DEFAULT_SCAN_INTERVAL_MS = 30_000L;
    public static final int DEFAULT_BATCH_SIZE = 50;

    private boolean enabled = DEFAULT_ENABLED;
    private long scanIntervalMs = DEFAULT_SCAN_INTERVAL_MS;
    private int batchSize = DEFAULT_BATCH_SIZE;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long getScanIntervalMs() {
        return scanIntervalMs;
    }

    public void setScanIntervalMs(long scanIntervalMs) {
        if (scanIntervalMs <= 0) {
            throw new IllegalArgumentException(
                    "hamyar.appointment.payment-expiry.scan-interval-ms must be positive");
        }
        this.scanIntervalMs = scanIntervalMs;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException(
                    "hamyar.appointment.payment-expiry.batch-size must be positive");
        }
        this.batchSize = batchSize;
    }
}
