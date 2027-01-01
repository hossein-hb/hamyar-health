package ir.ArkByte.hamyar.payment.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long>,
        JpaSpecificationExecutor<Payment> {

    @EntityGraph(attributePaths = {"user", "approvedBy", "appointment"})
    Optional<Payment> findByIdAndUserId(Long id, Long userId);

    @EntityGraph(attributePaths = {"user", "approvedBy", "appointment"})
    Page<Payment> findByUserId(Long userId, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "approvedBy", "appointment"})
    Page<Payment> findByUserIdAndPurpose(Long userId, PaymentPurpose purpose, Pageable pageable);

    long countByUserIdAndPurpose(Long userId, PaymentPurpose purpose);

    @EntityGraph(attributePaths = {"user", "approvedBy", "appointment"})
    Page<Payment> findByStatus(PaymentStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"user", "approvedBy", "appointment"})
    Page<Payment> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"user", "doctor", "doctor.user", "appointment"})
    Page<Payment> findAll(Specification<Payment> spec, Pageable pageable);

    @Query("""
            select coalesce(sum(p.capturedAmount), 0)
              from Payment p
             where p.purpose = ir.ArkByte.hamyar.payment.domain.PaymentPurpose.APPOINTMENT
               and p.status in :statuses
               and p.capturedAmount > 0
               and p.paidAt is not null
               and p.paidAt >= :from
               and p.paidAt < :to
            """)
    BigDecimal sumCapturedAppointmentPaymentsBetween(
            @Param("statuses") Collection<PaymentStatus> statuses,
            @Param("from") Instant from, @Param("to") Instant to);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    /** Latest payment attempt linked to one appointment for a specific purpose. */
    Optional<Payment> findFirstByAppointment_IdAndPurposeOrderByCreatedAtDescIdDesc(
            Long appointmentId, PaymentPurpose purpose);

    /** Latest collected payment linked to one appointment for a specific purpose. */
    Optional<Payment> findFirstByAppointment_IdAndPurposeAndStatusInOrderByCreatedAtDescIdDesc(
            Long appointmentId, PaymentPurpose purpose, Collection<PaymentStatus> statuses);

    @EntityGraph(attributePaths = {"user", "approvedBy", "appointment"})
    Optional<Payment> findWithRelationsById(Long id);

    @EntityGraph(attributePaths = {"appointment"})
    Optional<Payment> findForCallbackById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.appointment.id = :appointmentId and p.purpose = :purpose and p.status in :statuses order by p.createdAt desc")
    java.util.List<Payment> findAppointmentPaymentsForUpdate(
            @Param("appointmentId") Long appointmentId,
            @Param("purpose") ir.ArkByte.hamyar.payment.domain.PaymentPurpose purpose,
            @Param("statuses") java.util.Collection<PaymentStatus> statuses);

    boolean existsByAppointmentIdAndPurposeAndStatus(
            Long appointmentId, ir.ArkByte.hamyar.payment.domain.PaymentPurpose purpose,
            PaymentStatus status);

    boolean existsByAppointmentIdAndPurposeAndStatusIn(
            Long appointmentId, ir.ArkByte.hamyar.payment.domain.PaymentPurpose purpose,
            java.util.Collection<PaymentStatus> statuses);

    @Query("select case when count(p) > 0 then true else false end from Payment p "
            + "where p.appointment.id = :appointmentId and p.purpose = "
            + "ir.ArkByte.hamyar.payment.domain.PaymentPurpose.APPOINTMENT "
            + "and p.id <> :paymentId and p.capturedAmount > 0")
    boolean existsOtherCapturedAppointmentPayment(@Param("appointmentId") Long appointmentId,
                                                  @Param("paymentId") Long paymentId);

    /**
     * Pending gateway attempts that can no longer be paid because their appointment is closed
     * (expired or cancelled). Each id is expired in its own transaction by the expiry scheduler.
     */
    @Query("""
            select p.id
              from Payment p
              join p.appointment a
             where p.status = ir.ArkByte.hamyar.payment.domain.PaymentStatus.PENDING
               and p.purpose = ir.ArkByte.hamyar.payment.domain.PaymentPurpose.APPOINTMENT
               and p.fundingSource = ir.ArkByte.hamyar.payment.domain.PaymentFundingSource.GATEWAY
               and a.status in (ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED,
                                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CANCELLED)
             order by p.id asc
            """)
    java.util.List<Long> findPendingGatewayPaymentIdsForClosedAppointments(Pageable pageable);
}
