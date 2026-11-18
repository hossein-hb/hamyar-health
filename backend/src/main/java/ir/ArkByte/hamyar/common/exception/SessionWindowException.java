package ir.ArkByte.hamyar.common.exception;

import java.time.Instant;

import org.springframework.http.HttpStatus;

/** 403 AUTH-012: the session link was requested outside its availability window (NFR-04). */
public class SessionWindowException extends ApiException {

    private final Instant availableFrom;

    public SessionWindowException(String message, Instant availableFrom) {
        super(HttpStatus.FORBIDDEN, ErrorCodes.SESSION_WINDOW, message);
        this.availableFrom = availableFrom;
    }

    public Instant getAvailableFrom() {
        return availableFrom;
    }
}
