package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 400 VAL-001: a verified JaaS webhook body that is not a JSON object, or that misses an envelope
 * field the inbox needs ({@code idempotencyKey}, {@code eventType}, {@code timestamp}).
 */
public class InvalidWebhookPayloadException extends ApiException {

    public InvalidWebhookPayloadException(String message) {
        super(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION, message);
    }
}
