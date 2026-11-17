package ir.ArkByte.hamyar.user.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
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

    /** API 2.1.3 refresh rotation and API 2.1.4 logout: resolve the presented token. */
    Optional<RefreshToken> findByTokenHash(String tokenHash);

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
