package ir.ArkByte.hamyar.user.repository;

import java.util.Optional;


import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.user.domain.User;

/**
 * Persistence access for {@link User} rows.
 *
 * <p>Email is the natural login key ({@code uq_users_email}) and the national id is unique
 * ({@code uq_users_national_id}, ERD D15), so both are looked up as single values.</p>
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    /** API 2.1.2 login and API 3.1.1 doctor registration duplicate check. */
    Optional<User> findByEmail(String email);

    /** API 2.1.1 / 3.1.1: {@code 409 BIZ-001} when the e-mail is already registered. */
    boolean existsByEmail(String email);

    /** API 2.1.1 / 3.1.1: {@code 409 BIZ-001} when the national id is already registered. */
    boolean existsByNationalId(String nationalId);

    /** Phase 5: an access token may only act for an account that is still enabled. */
    boolean existsByIdAndIsActiveTrue(Long id);

    /**
     * Serializes financial capture with account-status updates while remaining compatible with
     * foreign-key key-share locks held by appointment cancellation.
     */
    @Query(value = "select is_active from users where id = :id for no key update", nativeQuery = true)
    Optional<Boolean> findActiveByIdForUpdate(@Param("id") Long id);
}
