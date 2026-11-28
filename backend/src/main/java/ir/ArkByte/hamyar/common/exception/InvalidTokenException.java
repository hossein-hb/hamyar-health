package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 401 AUTH-002: a missing, invalid, expired or revoked token. */
public class InvalidTokenException extends ApiException {

    public InvalidTokenException(String message) {
        super(HttpStatus.UNAUTHORIZED, ErrorCodes.INVALID_TOKEN, message);
    }
}
