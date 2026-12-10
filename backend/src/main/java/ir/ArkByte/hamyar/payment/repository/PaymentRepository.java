package ir.ArkByte.hamyar.payment.repository;

import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @EntityGraph(attributePaths = {"user", "approvedBy"})
    Optional<Payment> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"user", "approvedBy"})
    Page<Payment> findByUserId(Long userId, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "approvedBy"})
    Page<Payment> findByStatus(PaymentStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "approvedBy"})
    Page<Payment> findAll(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"user", "approvedBy"})
    Optional<Payment> findWithRelationsById(Long id);
}
