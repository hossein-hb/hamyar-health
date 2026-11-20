package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatusCode;

/**
 * Base class of every expected business failure. Subclasses fix the HTTP status and the API v2
 * error code, so a service only has to describe what went wrong.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatusCode status;
    private final String code;

    protected ApiException(HttpStatusCode status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatusCode getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}