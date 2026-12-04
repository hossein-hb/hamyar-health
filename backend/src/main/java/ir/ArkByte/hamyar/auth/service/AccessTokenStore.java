package ir.ArkByte.hamyar.auth.service;

import java.time.Duration;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Server-side registry of every issued access token.
 *
 * <p>The access token is still a signed, self-contained JWT, but its lifetime is bounded twice: by
 * the {@code exp} claim and by this Redis entry. The authentication filter accepts a token only
 * while its entry exists, which makes a session revocable before those fifteen minutes are over
 * (logout of one token, or every token of an account after a password reset).</p>
 *
 * <p>Refresh tokens are <em>not</em> kept here; their SHA-256 hash is stored in the database by
 * {@code refresh_tokens}.</p>
 */
@Component
public class AccessTokenStore {

    private static final Logger log = LoggerFactory.getLogger(AccessTokenStore.class);

    private static final String TOKEN_PREFIX = "hamyar:auth:access:";
    private static final String USER_PREFIX = "hamyar:auth:access:user:";

    private final StringRedisTemplate redis;

    public AccessTokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Records one issued token for the account.
     *
     * @param ttl the token's remaining lifetime, so the entry expires with the JWT itself
     */
    public void store(String token, Long userId, Duration ttl) {
        redis.opsForValue().set(TOKEN_PREFIX + token, String.valueOf(userId), ttl);
        String userKey = USER_PREFIX + userId;
        redis.opsForSet().add(userKey, token);
        redis.expire(userKey, ttl);
    }

    /**
     * Whether this exact token is still live.
     *
     * <p>The registry is the only place that knows a token was revoked, so an unreachable Redis must
     * never be read as "no revocation recorded": the token is refused (fail closed) and the
     * failure is logged. Accepting it instead would turn a Redis outage into a window in which every
     * logged-out or password-changed token works again for its full fifteen minutes.</p>
     */
    public boolean isActive(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redis.hasKey(TOKEN_PREFIX + token));
        } catch (DataAccessException exception) {
            log.warn("access-token registry unavailable; the presented token is refused "
                    + "(fail closed): {}", exception.getMessage());
            return false;
        }
    }

    /** Revokes one token only when it is registered to the authenticated account. */
    public void revokeForUser(Long userId, String token) {
        if (userId == null || token == null || token.isBlank()) {
            return;
        }
        String tokenKey = TOKEN_PREFIX + token;
        if (!String.valueOf(userId).equals(redis.opsForValue().get(tokenKey))) {
            return;
        }
        redis.delete(tokenKey);
        redis.opsForSet().remove(USER_PREFIX + userId, token);
    }

    /** Revokes every live access token of the account, e.g. after a password reset. */
    public void revokeAllForUser(Long userId) {
        if (userId == null) {
            return;
        }
        String userKey = USER_PREFIX + userId;
        Set<String> tokens = redis.opsForSet().members(userKey);
        if (tokens != null && !tokens.isEmpty()) {
            redis.delete(tokens.stream().map(token -> TOKEN_PREFIX + token).toList());
        }
        redis.delete(userKey);
    }
}
