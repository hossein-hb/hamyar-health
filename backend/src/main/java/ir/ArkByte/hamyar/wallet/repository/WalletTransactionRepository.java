package ir.ArkByte.hamyar.wallet.repository;

import java.util.Optional;

import ir.ArkByte.hamyar.wallet.domain.WalletTransaction;
import ir.ArkByte.hamyar.wallet.domain.WalletTransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Long> {

    Page<WalletTransaction> findByWalletId(Long walletId, Pageable pageable);

    Optional<WalletTransaction> findByReferenceTypeAndReferenceIdAndType(
            String referenceType, Long referenceId, WalletTransactionType type);
}
