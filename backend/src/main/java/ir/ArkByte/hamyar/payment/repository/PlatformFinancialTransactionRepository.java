package ir.ArkByte.hamyar.payment.repository;

import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PlatformFinancialTransactionRepository extends JpaRepository<PlatformFinancialTransaction, Long> {
    Page<PlatformFinancialTransaction> findAllByOrderByCreatedAtDesc(Pageable pageable);

    java.util.Optional<PlatformFinancialTransaction> findByReferenceTypeAndReferenceIdAndTransactionType(
            String referenceType, Long referenceId, PlatformFinancialTransaction.Type transactionType);
}
