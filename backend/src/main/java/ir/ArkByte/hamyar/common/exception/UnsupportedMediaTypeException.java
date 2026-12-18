package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 415 VAL-002: the uploaded media type is not allowed by the endpoint. */
public class UnsupportedMediaTypeException extends ApiException {

    public UnsupportedMediaTypeException(String message) {
        super(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCodes.UNSUPPORTED_MEDIA, message);
    }
}
