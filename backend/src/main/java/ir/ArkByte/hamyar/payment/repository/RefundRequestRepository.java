package ir.ArkByte.hamyar.payment.repository;

import java.util.Collection;
import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.RefundRequest;
import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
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
public interface RefundRequestRepository extends JpaRepository<RefundRequest, Long> {

        String RELATIONS = "payment,payment.user,payment.doctor,payment.doctor.user,payment.appointment,"
            + "appointment,requester,reviewer";

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RefundRequest r where r.id = :id")
    Optional<RefundRequest> findByIdForUpdate(@Param("id") Long id);

    Optional<RefundRequest> findByRequesterIdAndIdempotencyKey(Long requesterId,
                                                               String idempotencyKey);

    boolean existsByPaymentIdAndStatusIn(Long paymentId,
                                         Collection<RefundRequestStatus> statuses);

    @EntityGraph(attributePaths = {
            "payment", "payment.user", "payment.doctor", "payment.doctor.user",
            "payment.appointment", "appointment", "requester", "reviewer"
    })
    @Query("select r from RefundRequest r where r.id = :id")
    Optional<RefundRequest> findWithRelationsById(@Param("id") Long id);

    @EntityGraph(attributePaths = {
            "payment", "payment.user", "payment.doctor", "payment.doctor.user",
            "payment.appointment", "appointment", "requester", "reviewer"
    })
    Page<RefundRequest> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {
            "payment", "payment.user", "payment.doctor", "payment.doctor.user",
            "payment.appointment", "appointment", "requester", "reviewer"
    })
    Page<RefundRequest> findByStatusOrderByCreatedAtDescIdDesc(RefundRequestStatus status,
                                                               Pageable pageable);

    @EntityGraph(attributePaths = {
            "payment", "payment.user", "payment.doctor", "payment.doctor.user",
            "payment.appointment", "appointment", "requester", "reviewer"
    })
    Page<RefundRequest> findByRequesterIdOrderByCreatedAtDescIdDesc(Long requesterId,
                                                                   Pageable pageable);

    @EntityGraph(attributePaths = {
            "payment", "payment.user", "payment.doctor", "payment.doctor.user",
            "payment.appointment", "appointment", "requester", "reviewer"
    })
    Page<RefundRequest> findByRequesterIdAndPaymentIdOrderByCreatedAtDescIdDesc(
            Long requesterId, Long paymentId, Pageable pageable);
}
