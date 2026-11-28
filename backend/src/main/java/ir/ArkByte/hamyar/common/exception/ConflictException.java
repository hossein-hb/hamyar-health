package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatus;

/**
 * 409 conflict. The concrete code distinguishes the four cases of Appendix B: uniqueness
 * ({@code BIZ-001}), a slot that is already booked ({@code BIZ-002}), an overlapping window
 * ({@code BIZ-003}) and an invalid state transition ({@code BIZ-004}).
 */
public class ConflictException extends ApiException {

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }

    /** 409 BIZ-001: e-mail, national id, license or a duplicate review. */
    public static ConflictException duplicate(String message) {
        return new ConflictException(ErrorCodes.DUPLICATE, message);
    }

    /** 409 BIZ-002: the slot already holds an active appointment. */
    public static ConflictException slotTaken() {
        return new ConflictException(ErrorCodes.SLOT_TAKEN, "این زمان قبلاً رزرو شده است");
    }

    /** 409 BIZ-003: overlapping slot or appointment. */
    public static ConflictException overlap(String message) {
        return new ConflictException(ErrorCodes.OVERLAP, message);
    }

    /** 409 BIZ-004: the resource is not in a state that allows the operation. */
    public static ConflictException invalidState(String message) {
        return new ConflictException(ErrorCodes.INVALID_STATE, message);
    }
}
