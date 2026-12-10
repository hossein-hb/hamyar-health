package ir.ArkByte.hamyar.payment.gateway;

/** Result of server-side gateway callback verification. */
public final class PaymentVerifyResult {

    private final boolean authorityValid;
    private final boolean successful;
    private final String gatewayReference;
    private final String message;

    public PaymentVerifyResult(boolean authorityValid, boolean successful,
                               String gatewayReference, String message) {
        this.authorityValid = authorityValid;
        this.successful = successful;
        this.gatewayReference = gatewayReference;
        this.message = message;
    }

    public boolean authorityValid() { return authorityValid; }
    public boolean successful() { return successful; }
    public String gatewayReference() { return gatewayReference; }
    public String message() { return message; }
}
