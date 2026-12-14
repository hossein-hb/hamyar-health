package ir.ArkByte.hamyar.payment.repository;

import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.CancellationPolicy;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CancellationPolicyRepository extends JpaRepository<CancellationPolicy, Long> {
    Optional<CancellationPolicy> findFirstByActiveTrueOrderByVersionDesc();

    @Query("select coalesce(max(p.version), 0) from CancellationPolicy p")
    Long findLatestVersion();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from CancellationPolicy p where p.id = :id")
    Optional<CancellationPolicy> findByIdForUpdate(@Param("id") Long id);
}
