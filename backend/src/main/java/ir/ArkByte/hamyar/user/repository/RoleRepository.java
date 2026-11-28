package ir.ArkByte.hamyar.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * Persistence access for the immutable {@code roles} reference table.
 */
@Repository
public interface RoleRepository extends JpaRepository<Role, Short> {

    /** API 2.1.1 / 3.1.1: resolve the role row assigned at registration. */
    Optional<Role> findByName(RoleName name);
}
