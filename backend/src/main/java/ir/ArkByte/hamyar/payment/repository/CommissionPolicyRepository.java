package ir.ArkByte.hamyar.payment.repository;

import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

@Repository
public interface CommissionPolicyRepository extends JpaRepository<CommissionPolicy, Long> {

    Optional<CommissionPolicy> findFirstByActiveTrueOrderByVersionDesc();

    @Query("select coalesce(max(p.version), 0) from CommissionPolicy p")
    Long findLatestVersion();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from CommissionPolicy p where p.id = :id")
    Optional<CommissionPolicy> findByIdForUpdate(@Param("id") Long id);
}
