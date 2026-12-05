package ir.ArkByte.hamyar.auth.otp;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import ir.ArkByte.hamyar.auth.api.dto.OtpTokenResponse;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.InvalidTokenException;
import ir.ArkByte.hamyar.common.exception.NotificationDeliveryException;
import ir.ArkByte.hamyar.notification.service.NotificationService;

/**
 * Short-lived verification codes and the tokens that follow them, all in Redis.
 *
 * <p>Every flow has three states: a code is stored under the e-mail (together with the token of the
 * request and a two-minute send cooldown), the code is exchanged for a token, and that token unlocks
 * the next step once. All state changes run as Lua scripts, so two concurrent requests cannot both
 * consume the same code or race past the cooldown.</p>
 *
 * <p>Wrong codes are counted per address; the fifth one blocks the address for fifteen minutes.
 * The code is handed to {@link NotificationService}, which owns the e-mail channel: this service
 * never talks to a mail provider itself, and the code never appears in a response body.</p>
 */
@Service
public class OtpService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64_URL = Base64.getUrlEncoder().withoutPadding();

    /** Reserves the cooldown and stores the request token and the code in one atomic step. */
    private static final RedisScript<Long> OTP_SAVER = new DefaultRedisScript<>(
            "local locked = redis.call('SET', KEYS[1], ARGV[4], 'NX', 'PX', ARGV[1]) "
                    + "if not locked then "
                    + "    return 0 "
                    + "end "
                    + "redis.call('SET', KEYS[2], ARGV[2], 'PX', ARGV[3]) "
                    + "return 1",
            Long.class);

    /** 1 on a match (the code is deleted), 0 on a mismatch, -1 when no code is stored. */
    private static final RedisScript<Long> OTP_CONSUMER = new DefaultRedisScript<>(
            "local stored_otp = redis.call('GET', KEYS[1]) "
                    + "if stored_otp == false then "
                    + "    return -1 "
                    + "elseif stored_otp == ARGV[1] then "
                    + "    redis.call('DEL', KEYS[1]) "
                    + "    return 1 "
                    + "else "
                    + "    return 0 "
                    + "end",
            Long.class);

    /** 1 on a match (the token is deleted), 0 on a mismatch, -1 when the token expired. */
    private static final RedisScript<Long> TOKEN_CONSUMER = new DefaultRedisScript<>(
            "local stored_token = redis.call('GET', KEYS[1]) "
                    + "if stored_token == false then "
                    + "    return -1 "
                    + "end "
                    + "if stored_token ~= ARGV[1] then "
                    + "    return 0 "
                    + "end "
                    + "redis.call('DEL', KEYS[1]) "
                    + "return 1",
            Long.class);

    private final StringRedisTemplate redis;
    private final NotificationService notificationService;

    public OtpService(StringRedisTemplate redis, NotificationService notificationService) {
        this.redis = redis;
        this.notificationService = notificationService;
    }

    /**
     * Issues one code for the address and mails it.
     *
     * @return the token of this request, which the verification step must present again
     */
    public OtpTokenResponse sendCode(String email, OtpScope scope) {
        String requestToken = newToken();
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));

        Long result = redis.execute(OTP_SAVER,
                List.of(scope.sendLockKey(email), scope.otpKey(email)),
                String.valueOf(scope.sendCooldown().toMillis()), code,
                String.valueOf(scope.otpTtl().toMillis()), requestToken);

        if (result == null || result == 0L) {
            long remaining = remainingSeconds(scope.sendLockKey(email));
            throw ConflictException.invalidState("کد تایید قبلاً ارسال شده است؛ "
                    + (remaining > 0 ? remaining : scope.sendCooldown().toSeconds())
                    + " ثانیه دیگر دوباره تلاش کنید");
        }

        try {
            notificationService.sendOtp(email, code);
        } catch (NotificationDeliveryException exception) {
            // The code exists but never reached the mailbox; release the cooldown so a retry works.
            redis.delete(List.of(scope.sendLockKey(email), scope.otpKey(email)));
            throw new NotificationDeliveryException(
                    "ارسال ایمیل تایید ناموفق بود؛ دوباره تلاش کنید", exception);
        }

        return new OtpTokenResponse(requestToken, "کد تایید به ایمیل شما ارسال شد");
    }

    /**
     * Checks the code and exchanges it for a token of the next step.
     *
     * @param requestToken the token returned by {@link #sendCode(String, OtpScope)}
     * @return the token that unlocks the following step
     */
    public String verifyCode(String email, String code, String requestToken, OtpScope scope) {
        if (Boolean.TRUE.equals(redis.hasKey(scope.enterLockKey(email)))) {
            throw ConflictException.invalidState(
                    "تلاش‌های ناموفق زیاد بوده است؛ بعداً دوباره تلاش کنید");
        }
        if (attempts(email, scope) >= scope.maxAttempts()) {
            redis.opsForValue().set(scope.enterLockKey(email), "1", scope.enterLockTtl());
            throw ConflictException.invalidState(
                    "تلاش‌های ناموفق زیاد بوده است؛ کد تازه بگیرید");
        }

        String openRequest = redis.opsForValue().get(scope.sendLockKey(email));
        if (openRequest == null || !openRequest.equals(requestToken)) {
            throw new InvalidTokenException("درخواست تایید منقضی شده است؛ کد تازه بگیرید");
        }

        Long result = redis.execute(OTP_CONSUMER, List.of(scope.otpKey(email)), code);

        if (result == null || result == -1L) {
            incrementAttempts(email, scope);
            throw new InvalidTokenException("کد تایید منقضی شده است؛ کد تازه بگیرید");
        }
        if (result == 0L) {
            incrementAttempts(email, scope);
            throw new InvalidTokenException("کد تایید نادرست است");
        }

        redis.delete(scope.attemptKey(email));
        return issueToken(email, scope);
    }

    /** Fails unless {@code token} is the live token of this address for this flow. */
    public void requireToken(String email, String token, OtpScope scope) {
        String stored = token == null ? null : redis.opsForValue().get(scope.tokenKey(email));
        if (stored == null || !stored.equals(token)) {
            throw new InvalidTokenException("توکن معتبر نیست یا منقضی شده است");
        }
    }

    /** Consumes the token so the completed step cannot be replayed. */
    public void consumeToken(String email, String token, OtpScope scope) {
        Long result = redis.execute(TOKEN_CONSUMER, List.of(scope.tokenKey(email)), token);
        if (result == null || result != 1L) {
            throw new InvalidTokenException("توکن معتبر نیست یا منقضی شده است");
        }
    }

    private String issueToken(String email, OtpScope scope) {
        String token = newToken();
        redis.opsForValue().set(scope.tokenKey(email), token, scope.tokenTtl());
        return token;
    }

    private int attempts(String email, OtpScope scope) {
        String value = redis.opsForValue().get(scope.attemptKey(email));
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private void incrementAttempts(String email, OtpScope scope) {
        Long current = redis.opsForValue().increment(scope.attemptKey(email));
        if (current != null && current == 1L) {
            redis.expire(scope.attemptKey(email), scope.attemptTtl());
        }
    }

    private long remainingSeconds(String key) {
        Long expire = redis.getExpire(key, TimeUnit.SECONDS);
        return expire == null ? 0L : expire;
    }

    private static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return BASE64_URL.encodeToString(bytes);
    }
}
