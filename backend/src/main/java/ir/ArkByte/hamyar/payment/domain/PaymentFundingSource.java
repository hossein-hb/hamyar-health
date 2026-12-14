package ir.ArkByte.hamyar.payment.domain;

/** How funds for a payment were provided. Wallet appointment payments never use a gateway. */
public enum PaymentFundingSource {
    GATEWAY,
    WALLET
}
