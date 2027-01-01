package ir.ArkByte.hamyar.payment.repository;

import java.math.BigDecimal;

import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.domain.PaymentAllocation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DoctorFinancialTransactionRepository extends JpaRepository<DoctorFinancialTransaction, Long> {
    Page<DoctorFinancialTransaction> findByAccountDoctorUserId(Long userId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query("select t from DoctorFinancialTransaction t "
            + "where t.id = :id and t.account.doctor.user.id = :userId")
    java.util.Optional<DoctorFinancialTransaction> findByIdAndDoctorUserId(
            @org.springframework.data.repository.query.Param("id") Long id,
            @org.springframework.data.repository.query.Param("userId") Long userId);

    java.util.Optional<DoctorFinancialTransaction> findByReferenceTypeAndReferenceIdAndTransactionType(
            String referenceType, Long referenceId, DoctorFinancialTransaction.Type transactionType);

    @org.springframework.data.jpa.repository.Query("select coalesce(sum(t.amount), 0) from DoctorFinancialTransaction t "
            + "where t.sourceAllocation = :allocation and t.transactionType = :type")
    BigDecimal sumBySourceAllocationAndType(
            @org.springframework.data.repository.query.Param("allocation") PaymentAllocation allocation,
            @org.springframework.data.repository.query.Param("type") DoctorFinancialTransaction.Type type);

    @org.springframework.data.jpa.repository.Query("select coalesce(sum(t.amount), 0) from DoctorFinancialTransaction t "
            + "where t.payment.id = :paymentId and t.referenceType = 'PAYMENT' "
            + "and t.transactionType = :type and t.sourceAllocation is null")
    BigDecimal sumLegacyPaymentDebtRecovery(
            @org.springframework.data.repository.query.Param("paymentId") Long paymentId,
            @org.springframework.data.repository.query.Param("type") DoctorFinancialTransaction.Type type);

    @org.springframework.data.jpa.repository.Query("select coalesce(sum(t.amount), 0) from DoctorFinancialTransaction t "
            + "where t.payment.id = :paymentId and t.transactionType = :type")
    BigDecimal sumAmountByPaymentIdAndType(
            @org.springframework.data.repository.query.Param("paymentId") Long paymentId,
            @org.springframework.data.repository.query.Param("type") DoctorFinancialTransaction.Type type);
}
