package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 413 VAL-003: a request body larger than the endpoint accepts (the JaaS webhook inbox: 100 KB). */
public class PayloadTooLargeException extends ApiException {

    public PayloadTooLargeException(String message) {
        super(HttpStatus.CONTENT_TOO_LARGE, ErrorCodes.UPLOAD_TOO_LARGE, message);
    }
}
