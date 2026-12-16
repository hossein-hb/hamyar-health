package ir.ArkByte.hamyar.common.exception;

import java.util.List;

import org.springframework.http.HttpStatus;

/**
 * 422 VAL-010: a field or a combination of input fields failed validation. The body carries the
 * same envelope and error code as the bean-validation failures of the request DTOs.
 */
public class FieldValidationException extends ApiException {

    private final List<FieldErrorResponse> fieldErrors;

    public FieldValidationException(String field, String message) {
        this(List.of(new FieldErrorResponse(field, message)));
    }

    public FieldValidationException(List<FieldErrorResponse> fieldErrors) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.FIELD_VALIDATION,
                "اطلاعات ارسالی معتبر نیست");
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    public List<FieldErrorResponse> getFieldErrors() {
        return fieldErrors;
    }
}
