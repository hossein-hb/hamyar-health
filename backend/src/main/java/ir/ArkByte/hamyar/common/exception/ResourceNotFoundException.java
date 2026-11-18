package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 404 RES-001: the resource does not exist or is not visible to the caller. */
public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, message);
    }
}
