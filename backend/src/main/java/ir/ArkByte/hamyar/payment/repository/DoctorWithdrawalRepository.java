package ir.ArkByte.hamyar.payment.repository;

import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.DoctorWithdrawal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DoctorWithdrawalRepository extends JpaRepository<DoctorWithdrawal, Long> {

    Optional<DoctorWithdrawal> findByDoctorIdAndIdempotencyKey(Long doctorId, String idempotencyKey);

    Page<DoctorWithdrawal> findByDoctorUserId(Long userId, Pageable pageable);

    Optional<DoctorWithdrawal> findByIdAndDoctorUserId(Long id, Long userId);
}
