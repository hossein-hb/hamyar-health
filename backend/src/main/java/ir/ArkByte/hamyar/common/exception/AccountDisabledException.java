package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 401 AUTH-004: the account is disabled. */
public class AccountDisabledException extends ApiException {

    public AccountDisabledException() {
        this("این حساب کاربری غیرفعال است");
    }

    /** Same 401 AUTH-004, with the reason the account may not sign in (e.g. pending approval). */
    public AccountDisabledException(String message) {
        super(HttpStatus.UNAUTHORIZED, ErrorCodes.ACCOUNT_DISABLED, message);
    }
}
