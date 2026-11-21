package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 401 AUTH-001: wrong e-mail or password. */
public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        this("ایمیل یا رمز عبور نادرست است");
    }

    public InvalidCredentialsException(String message) {
        super(HttpStatus.UNAUTHORIZED, ErrorCodes.BAD_CREDENTIALS, message);
    }
}
