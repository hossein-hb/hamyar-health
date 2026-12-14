package ir.ArkByte.hamyar.payment.repository;

import ir.ArkByte.hamyar.payment.domain.PaymentAllocation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocation, Long> {
    java.util.List<PaymentAllocation> findByPaymentId(Long paymentId);
    boolean existsByPaymentId(Long paymentId);
    Page<PaymentAllocation> findByDoctorId(Long doctorId, Pageable pageable);
    Page<PaymentAllocation> findByAppointmentId(Long appointmentId, Pageable pageable);
}
