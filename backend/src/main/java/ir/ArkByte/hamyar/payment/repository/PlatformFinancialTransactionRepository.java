package ir.ArkByte.hamyar.payment.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;

import ir.ArkByte.hamyar.payment.domain.PlatformFinancialTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PlatformFinancialTransactionRepository extends JpaRepository<PlatformFinancialTransaction, Long> {
    Page<PlatformFinancialTransaction> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("select t from PlatformFinancialTransaction t where t.createdAt >= :from and t.createdAt < :to")
    Page<PlatformFinancialTransaction> findInWindow(@Param("from") Instant from,
                                                    @Param("to") Instant to,
                                                    Pageable pageable);

    @Query("""
            select coalesce(sum(case when t.transactionType in :incomeTypes then t.amount else 0 end), 0)
                 - coalesce(sum(case when t.transactionType in :reversalTypes then t.amount else 0 end), 0)
              from PlatformFinancialTransaction t
             where t.createdAt >= :from
               and t.createdAt < :to
            """)
    BigDecimal sumSignedRevenueBetween(
            @Param("incomeTypes") Collection<PlatformFinancialTransaction.Type> incomeTypes,
            @Param("reversalTypes") Collection<PlatformFinancialTransaction.Type> reversalTypes,
            @Param("from") Instant from, @Param("to") Instant to);

    java.util.Optional<PlatformFinancialTransaction> findByReferenceTypeAndReferenceIdAndTransactionType(
            String referenceType, Long referenceId, PlatformFinancialTransaction.Type transactionType);
}
