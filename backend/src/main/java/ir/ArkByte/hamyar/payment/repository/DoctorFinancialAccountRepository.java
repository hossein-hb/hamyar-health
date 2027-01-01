package ir.ArkByte.hamyar.payment.repository;

import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DoctorFinancialAccountRepository extends JpaRepository<DoctorFinancialAccount, Long> {
    Optional<DoctorFinancialAccount> findByDoctorId(Long doctorId);

    long countByDoctorId(Long doctorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from DoctorFinancialAccount a where a.doctor.id = :doctorId")
    Optional<DoctorFinancialAccount> findByDoctorIdForUpdate(@Param("doctorId") Long doctorId);
}
