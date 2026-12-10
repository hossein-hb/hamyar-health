package ir.ArkByte.hamyar.payment.repository;

import ir.ArkByte.hamyar.payment.domain.PaymentLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentLogRepository extends JpaRepository<PaymentLog, Long> {

    Page<PaymentLog> findByPaymentId(Long paymentId, Pageable pageable);
}
