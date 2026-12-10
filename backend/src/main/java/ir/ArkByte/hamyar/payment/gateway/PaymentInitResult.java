package ir.ArkByte.hamyar.payment.gateway;

/** Value returned by a gateway initialization attempt. */
public final class PaymentInitResult {

    private final String authority;
    private final String gatewayReference;
    private final String gatewayUrl;

    public PaymentInitResult(String authority, String gatewayReference, String gatewayUrl) {
        this.authority = authority;
        this.gatewayReference = gatewayReference;
        this.gatewayUrl = gatewayUrl;
    }

    public String authority() { return authority; }
    public String gatewayReference() { return gatewayReference; }
    public String gatewayUrl() { return gatewayUrl; }
}
