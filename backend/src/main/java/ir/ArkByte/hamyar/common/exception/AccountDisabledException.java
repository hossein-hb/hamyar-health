package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/** 401 AUTH-004: the account is disabled. */
public class AccountDisabledException extends ApiException {

    public AccountDisabledException() {
        super(HttpStatus.UNAUTHORIZED, ErrorCodes.ACCOUNT_DISABLED, "این حساب کاربری غیرفعال است");
    }
}
