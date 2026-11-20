package ir.ArkByte.hamyar.auth.otp;

import java.time.Duration;

/**
 * One OTP flow: the Redis namespace of its keys and its lifetimes.
 *
 * <p>Registration and password reset are separate flows on purpose, so a code obtained for one
 * can never be replayed on the other. Keys are namespaced per e-mail address; the address itself is
 * already normalised by the service that calls in.</p>
 */
public enum OtpScope {

    /** Three-step registration of a patient, an elderly user or a doctor. */
    REGISTRATION("hamyar:auth:signup:"),

    /** Three-step reset of a forgotten password. */
    PASSWORD_RESET("hamyar:auth:password:");

    /** A second code cannot be requested before this window ends. */
    private static final Duration SEND_COOLDOWN = Duration.ofMinutes(2);
    /** Lifetime of one six-digit code. */
    private static final Duration OTP_TTL = Duration.ofMinutes(2);
    /** Lifetime of the token that unlocks the next step. */
    private static final Duration TOKEN_TTL = Duration.ofMinutes(10);
    /** Window in which wrong codes are counted. */
    private static final Duration ATTEMPT_TTL = Duration.ofMinutes(5);
    /** How long a client is blocked after too many wrong codes. */
    private static final Duration ENTER_LOCK_TTL = Duration.ofMinutes(15);
    /** Wrong codes tolerated inside one attempt window. */
    private static final int MAX_ATTEMPTS = 5;

    private final String prefix;

    OtpScope(String prefix) {
        this.prefix = prefix;
    }

    /** Holds the send cooldown and the token of the open request. */
    public String sendLockKey(String email) {
        return prefix + "lock:" + email;
    }

    public String otpKey(String email) {
        return prefix + "otp:" + email;
    }

    /** Token issued after a matching code, required by the next step. */
    public String tokenKey(String email) {
        return prefix + "token:" + email;
    }

    public String attemptKey(String email) {
        return prefix + "attempt:" + email;
    }

    /** Present while wrong codes have blocked the address. */
    public String enterLockKey(String email) {
        return prefix + "lock:enter:" + email;
    }

    public Duration sendCooldown() {
        return SEND_COOLDOWN;
    }

    public Duration otpTtl() {
        return OTP_TTL;
    }

    public Duration tokenTtl() {
        return TOKEN_TTL;
    }

    public Duration attemptTtl() {
        return ATTEMPT_TTL;
    }

    public Duration enterLockTtl() {
        return ENTER_LOCK_TTL;
    }

    public int maxAttempts() {
        return MAX_ATTEMPTS;
    }
}
