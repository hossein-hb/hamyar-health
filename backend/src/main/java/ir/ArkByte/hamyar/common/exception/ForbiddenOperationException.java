package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 403 AUTH-011: authenticated, but not the owner, not a party, or the wrong role. */
public class ForbiddenOperationException extends ApiException {

    public ForbiddenOperationException(String message) {
        super(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, message);
    }
}
