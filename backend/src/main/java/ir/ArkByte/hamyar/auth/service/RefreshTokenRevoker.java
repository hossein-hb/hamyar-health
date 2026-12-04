package ir.ArkByte.hamyar.auth.service;

import java.time.Instant;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.user.repository.RefreshTokenRepository;

/**
 * Ends every session of one account, in a transaction of its own.
 *
 * <p>It exists for the refresh-token reuse path: {@code AuthService#refresh} detects the replay and
 * must answer {@code 401}, and a {@code 401} is thrown as a runtime exception, which rolls its
 * transaction back. Revoking the sessions in the caller's transaction would therefore be undone by
 * the very rejection that follows it. {@link Propagation#REQUIRES_NEW} commits the revocation before
 * the outer transaction is rolled back.</p>
 *
 * <p>Both halves are revoked: the hashed refresh rows in PostgreSQL and the registered access tokens
 * in Redis (see {@link AccessTokenStore}), so a stolen token stops working immediately and not only
 * when its access token expires.</p>
 */
@Component
public class RefreshTokenRevoker {

    private final RefreshTokenRepository refreshTokenRepository;
    private final AccessTokenStore accessTokenStore;

    public RefreshTokenRevoker(RefreshTokenRepository refreshTokenRepository,
                               AccessTokenStore accessTokenStore) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.accessTokenStore = accessTokenStore;
    }

    /**
     * Revokes every live refresh token and every registered access token of the account.
     *
     * @param userId the account whose sessions end; {@code null} is ignored
     * @param now    the instant recorded as the revocation time
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeEverySession(Long userId, Instant now) {
        if (userId == null) {
            return;
        }
        refreshTokenRepository.revokeAllActiveByUserId(userId, now);
        accessTokenStore.revokeAllForUser(userId);
    }
}
