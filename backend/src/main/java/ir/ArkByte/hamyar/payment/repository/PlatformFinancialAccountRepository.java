package ir.ArkByte.hamyar.payment.repository;

import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.PlatformFinancialAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PlatformFinancialAccountRepository extends JpaRepository<PlatformFinancialAccount, Short> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from PlatformFinancialAccount a where a.id = :id")
    Optional<PlatformFinancialAccount> findByIdForUpdate(@Param("id") Short id);
}
