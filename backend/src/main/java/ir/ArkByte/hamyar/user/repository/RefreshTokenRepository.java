package ir.ArkByte.hamyar.user.repository;

import java.time.Instant;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.user.domain.RefreshToken;

/**
 * Persistence access for the append-only {@code refresh_tokens} table.
 *
 * <p>Tokens are stored hashed ({@code token_hash}, unique by design), so lookups always go
 * through the hash and never through the raw token value.</p>
 */
@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /**
     * API 2.1.3 refresh rotation and API 2.1.4 logout: resolve the presented token.
     *
     * <p>The row is locked until the surrounding transaction ends ({@code SELECT ... FOR UPDATE}).
     * Rotation is a read-check-write sequence: without the lock, two concurrent refreshes with the
     * same token both read {@code revoked_at = null`}, both rotate it and both mint a session, so
     * one stolen or doubled request silently becomes two live sessions. With the lock the second
     * request waits for the first commit and then sees the revoked row. Both callers are
     * {@code @Transactional}, which the lock requires.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t where t.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * API 3.1.2: changing the password revokes every live refresh token of the account.
     *
     * @return the number of revoked rows
     */
    @Modifying(clearAutomatically = true)
    @Query("""
            update RefreshToken t
               set t.revokedAt = :revokedAt
             where t.user.id = :userId
               and t.revokedAt is null
            """)
    int revokeAllActiveByUserId(@Param("userId") Long userId, @Param("revokedAt") Instant revokedAt);
}
