package ir.ArkByte.hamyar.auth.service;

import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Collection;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class AccessTokenStoreTest {

    private static final String TOKEN_PREFIX = "hamyar:auth:access:";
    private static final String USER_PREFIX = "hamyar:auth:access:user:";

    @Mock private StringRedisTemplate redis;
    @Mock private ValueOperations<String, String> values;
    @Mock private SetOperations<String, String> sets;

    private AccessTokenStore store;

    @BeforeEach
    void setUp() {
        store = new AccessTokenStore(redis);
    }

    @Test
    void revokeForUserDeletesOnlyTheOwnedAccessToken() {
        String token = "access-token";
        when(redis.opsForValue()).thenReturn(values);
        when(redis.opsForSet()).thenReturn(sets);
        when(values.get(TOKEN_PREFIX + token)).thenReturn("17");

        store.revokeForUser(17L, token);

        verify(redis).delete(TOKEN_PREFIX + token);
        verify(sets).remove(USER_PREFIX + "17", token);
    }

    @Test
    void revokeForUserDoesNotDeleteAnotherUsersToken() {
        String token = "access-token";
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(TOKEN_PREFIX + token)).thenReturn("18");

        store.revokeForUser(17L, token);

        verify(redis, never()).delete(TOKEN_PREFIX + token);
        verify(redis, never()).opsForSet();
    }

    @Test
    void revokeAllForUserDeletesEveryRegisteredAccessToken() {
        when(redis.opsForSet()).thenReturn(sets);
        when(sets.members(USER_PREFIX + "17")).thenReturn(Set.of("first", "second"));

        store.revokeAllForUser(17L);

        verify(redis).delete(argThat((Collection<String> keys) -> Set.copyOf(keys)
            .equals(Set.of(TOKEN_PREFIX + "first", TOKEN_PREFIX + "second"))));
        verify(redis).delete(USER_PREFIX + "17");
    }
}