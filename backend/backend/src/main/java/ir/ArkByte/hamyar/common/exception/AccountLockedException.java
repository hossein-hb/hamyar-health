package ir.ArkByte.hamyar.common.exception;

import java.time.Instant;

import org.springframework.http.HttpStatus;

/** 401 AUTH-003: five consecutive failures locked the account for 15 minutes (ERD D16). */
public class AccountLockedException extends ApiException {

    private final Instant lockedUntil;

    public AccountLockedException(Instant lockedUntil) {
        super(HttpStatus.UNAUTHORIZED, ErrorCodes.ACCOUNT_LOCKED,
                "حساب کاربری موقتاً قفل شده است؛ دوباره تلاش کنید");
        this.lockedUntil = lockedUntil;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }
}
