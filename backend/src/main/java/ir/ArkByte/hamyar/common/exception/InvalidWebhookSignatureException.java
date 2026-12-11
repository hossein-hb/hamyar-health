package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 401 AUTH-013: a JaaS webhook delivery whose {@code X-Jaas-Signature} is missing, malformed,
 * expired or does not match the body. The {@code reason} is a short stable token for the log only;
 * the response body stays generic so a caller learns nothing about the secret or the expected
 * signature.
 */
public class InvalidWebhookSignatureException extends ApiException {

    private final String reason;

    public InvalidWebhookSignatureException(String reason) {
        super(HttpStatus.UNAUTHORIZED, ErrorCodes.INVALID_WEBHOOK_SIGNATURE,
                "امضای درخواست وب‌هوک معتبر نیست");
        this.reason = reason;
    }

    /** Short diagnostic token such as {@code missing_header}; never a value from the header. */
    public String getReason() {
        return reason;
    }
}
