package ir.ArkByte.hamyar.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.user.domain.UserPreference;

/**
 * Persistence access for the 1:1 {@link UserPreference} row of an account.
 */
@Repository
public interface UserPreferenceRepository extends JpaRepository<UserPreference, Long> {

    /** API 2.1.7 / 2.1.8: read and replace the caller's preferences. */
    Optional<UserPreference> findByUserId(Long userId);
}
