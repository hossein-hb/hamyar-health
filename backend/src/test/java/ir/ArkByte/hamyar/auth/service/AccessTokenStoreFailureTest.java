package ir.ArkByte.hamyar.auth.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Behaviour of the access-token registry when Redis is unreachable.
 *
 * <p>The registry is what makes a revoked token stop working, so an outage must never be read as
 * "nothing was revoked". The token is refused instead (fail closed).</p>
 */
@ExtendWith(MockitoExtension.class)
class AccessTokenStoreFailureTest {

    @Mock private StringRedisTemplate redis;

    private AccessTokenStore store;

    @BeforeEach
    void setUp() {
        store = new AccessTokenStore(redis);
    }

    @Test
    @DisplayName("an unreachable Redis refuses the token instead of accepting it")
    void redisOutageFailsClosed() {
        when(redis.hasKey(anyString()))
                .thenThrow(new RedisConnectionFailureException("connection refused"));

        assertFalse(store.isActive("any-token"));
    }

    @Test
    @DisplayName("a blank or missing token is never looked up")
    void blankTokenIsNotActive() {
        assertFalse(store.isActive(null));
        assertFalse(store.isActive("   "));
    }
}
