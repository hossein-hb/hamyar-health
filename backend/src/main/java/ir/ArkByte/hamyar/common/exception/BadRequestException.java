package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 400 VAL-001: the request is malformed or carries an input value that cannot be accepted. */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION, message);
    }
}
