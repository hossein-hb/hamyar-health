package ir.ArkByte.hamyar.common.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Answers "may this token still act?" for the authentication filter (phase 5).
 *
 * <p>A signed token proves who the user was when it was issued, not that the account is still
 * enabled. Deactivating a user must take effect long before the 15-minute token expires, but a
 * database round trip on every request would defeat the point of a stateless token. The lookup is
 * therefore cached for a few seconds: a disabled account loses access almost immediately and normal
 * traffic stays in memory.</p>
 */
@Component
public class ActiveUserDirectory {

    /** How long one "is this account still active?" answer is trusted. */
    private static final Duration CACHE_TTL = Duration.ofSeconds(30);

    private final UserRepository userRepository;
    private final Clock clock;
    private final Map<Long, Entry> cache = new ConcurrentHashMap<>();

    public ActiveUserDirectory(UserRepository userRepository, Clock clock) {
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public boolean isActive(Long userId) {
        if (userId == null) {
            return false;
        }
        Instant now = clock.instant();
        Entry cached = cache.get(userId);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return cached.active();
        }
        boolean active = userRepository.existsByIdAndIsActiveTrue(userId);
        cache.put(userId, new Entry(active, now.plus(CACHE_TTL)));
        return active;
    }

    /** Drops the cached answer, e.g. after an account is disabled in the same process. */
    public void invalidate(Long userId) {
        if (userId != null) {
            cache.remove(userId);
        }
    }

    /** Cached answer; a class rather than a record because the DTO naming rule covers every record. */
    private static final class Entry {

        private final boolean active;
        private final Instant expiresAt;

        private Entry(boolean active, Instant expiresAt) {
            this.active = active;
            this.expiresAt = expiresAt;
        }

        private boolean active() {
            return active;
        }

        private Instant expiresAt() {
            return expiresAt;
        }
    }
}
