package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 503 SRV-002: an external integration is not configured. Used by the speech-to-text port, which
 * has no provider in the MVP; the assessment and reminder parsers fall back to their rule-based
 * implementations instead of failing (see the AI feasibility study).
 */
public class IntegrationUnavailableException extends ApiException {

    public IntegrationUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.INTEGRATION_UNAVAILABLE, message);
    }
}
