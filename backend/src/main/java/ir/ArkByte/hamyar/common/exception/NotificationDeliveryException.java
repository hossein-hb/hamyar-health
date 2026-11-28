package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 503 SRV-003: the e-mail provider rejected a message the caller cannot continue without (a
 * one-time code). Best-effort notifications never use it; they keep the in-app row and only log
 * the delivery failure.
 */
public class NotificationDeliveryException extends ApiException {

    public NotificationDeliveryException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.NOTIFICATION_FAILED, message);
    }

    public NotificationDeliveryException(String message, Throwable cause) {
        this(message);
        if (cause != null) {
            initCause(cause);
        }
    }
}
