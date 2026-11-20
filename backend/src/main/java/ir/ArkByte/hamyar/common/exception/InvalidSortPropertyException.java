package ir.ArkByte.hamyar.common.exception;

import java.util.List;

import org.springframework.http.HttpStatus;

/**
 * A {@code sort} query parameter named a property the endpoint does not expose.
 *
 * <p>Invalid input, so the answer is 400 {@code VAL-001} and not the 500 an unknown sort property
 * used to produce deep inside Spring Data.</p>
 */
public class InvalidSortPropertyException extends ApiException {

    public InvalidSortPropertyException(List<String> properties) {
        super(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION,
                "مرتب‌سازی با «" + String.join("، ", properties) + "» مجاز نیست");
    }
}
