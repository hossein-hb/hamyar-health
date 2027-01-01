package ir.ArkByte.hamyar.payment.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefundTransactionRepository extends JpaRepository<RefundTransaction, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RefundTransaction r where r.id = :id")
    Optional<RefundTransaction> findByIdForUpdate(@Param("id") Long id);

    Optional<RefundTransaction> findByRefundRequestId(Long refundRequestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RefundTransaction r where r.refundRequest.id = :requestId")
    Optional<RefundTransaction> findByRefundRequestIdForUpdate(@Param("requestId") Long requestId);

    Page<RefundTransaction> findByPaymentUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Page<RefundTransaction> findByPaymentUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    long countByPaymentUserId(Long userId);

    @Query("""
            select coalesce(sum(r.amount), 0)
              from RefundTransaction r
             where r.status = ir.ArkByte.hamyar.payment.domain.RefundStatus.SUCCEEDED
               and r.completedAt is not null
               and r.completedAt >= :from
               and r.completedAt < :to
            """)
    BigDecimal sumSucceededRefundsBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query(value = """
            select id from refund_transactions
             where execution_mode = 'SIMULATED'
               and ((status in ('PENDING', 'FAILED') and next_attempt_at <= :now)
                 or (status = 'PROCESSING' and claimed_at < :staleBefore))
             order by next_attempt_at, id limit :batchSize
            """, nativeQuery = true)
    List<Long> findDueIds(@Param("now") Instant now, @Param("staleBefore") Instant staleBefore,
                          @Param("batchSize") int batchSize);

    @Modifying
    @Query(value = """
            update refund_transactions
               set status = case when attempt_count >= :maxAttempts then 'EXHAUSTED' else 'PROCESSING' end,
                   attempt_count = case when attempt_count >= :maxAttempts then attempt_count else attempt_count + 1 end,
                   claimed_at = case when attempt_count >= :maxAttempts then null::timestamptz else :now end,
                   claim_token = case when attempt_count >= :maxAttempts then null::uuid else :claimToken end,
                   failure_code = case when attempt_count >= :maxAttempts
                       then coalesce(failure_code, 'REFUND_RETRY_EXHAUSTED') else failure_code end,
                   failure_message = case when attempt_count >= :maxAttempts
                       then coalesce(failure_message, 'Automatic refund attempts were exhausted.') else failure_message end,
                   completed_at = case when attempt_count >= :maxAttempts
                       then coalesce(completed_at, :now) else completed_at end,
                   updated_at = :now
             where id = :id and execution_mode = 'SIMULATED' and (
                   (status in ('PENDING', 'FAILED') and next_attempt_at <= :now)
                or (status = 'PROCESSING' and claimed_at < :staleBefore))
            """, nativeQuery = true)
    int claim(@Param("id") Long id, @Param("now") Instant now,
              @Param("staleBefore") Instant staleBefore, @Param("claimToken") UUID claimToken,
              @Param("maxAttempts") int maxAttempts);

    Page<RefundTransaction> findByPaymentIdAndPaymentUserIdOrderByCreatedAtDesc(
            Long paymentId, Long userId, Pageable pageable);

    Page<RefundTransaction> findByPaymentIdOrderByCreatedAtDesc(Long paymentId, Pageable pageable);

    Page<RefundTransaction> findByCancellationAppointmentPatientIdOrderByCreatedAtDesc(
            Long patientId, Pageable pageable);

    Page<RefundTransaction> findByCancellationAppointmentDoctorUserIdOrderByCreatedAtDesc(
            Long doctorUserId, Pageable pageable);
}
