package ir.ArkByte.hamyar.wallet.mapper;

import ir.ArkByte.hamyar.wallet.api.dto.WalletResponse;
import ir.ArkByte.hamyar.wallet.api.dto.WalletTransactionResponse;
import ir.ArkByte.hamyar.wallet.domain.Wallet;
import ir.ArkByte.hamyar.wallet.domain.WalletTransaction;
import org.springframework.stereotype.Component;

@Component
public class WalletMapper {

    public WalletResponse toResponse(Wallet wallet) {
        return new WalletResponse(wallet.getId(), wallet.getBalance(), "IRT",
                wallet.getCreatedAt(), wallet.getUpdatedAt());
    }

    public WalletTransactionResponse toResponse(WalletTransaction transaction) {
        return new WalletTransactionResponse(transaction.getId(), transaction.getType(),
                transaction.getAmount(), transaction.getBalanceAfter(), transaction.getReferenceType(),
                transaction.getReferenceId(), transaction.getDescription(), transaction.getCreatedAt());
    }
}
