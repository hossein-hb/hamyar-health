package ir.ArkByte.hamyar.payment.repository;

import java.util.List;

import ir.ArkByte.hamyar.payment.domain.RefundRequestEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RefundRequestEventRepository extends JpaRepository<RefundRequestEvent, Long> {

    List<RefundRequestEvent> findByRefundRequestIdOrderByCreatedAtAscIdAsc(Long refundRequestId);
}
