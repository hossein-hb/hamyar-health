package ir.ArkByte.hamyar.payment.service;

import java.time.Duration;

/** Bounded retry policy for the simulated gateway refund outbox. */
public final class RefundRetryPolicy {

    /** Total provider claims, including the initial attempt. */
    public static final int MAX_ATTEMPTS = 5;

    private RefundRetryPolicy() { }

    public static boolean exhausted(int attemptCount) {
        return attemptCount >= MAX_ATTEMPTS;
    }

    /** Delay after failed attempt 1–4; attempt 5 has no subsequent retry. */
    public static Duration delayAfterFailedAttempt(int attemptCount) {
        return switch (attemptCount) {
            case 1 -> Duration.ofSeconds(30);
            case 2 -> Duration.ofMinutes(2);
            case 3 -> Duration.ofMinutes(10);
            case 4 -> Duration.ofMinutes(30);
            default -> throw new IllegalArgumentException(
                    "Only failed attempts before the maximum can be rescheduled");
        };
    }
}
