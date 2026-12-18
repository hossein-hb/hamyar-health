package ir.ArkByte.hamyar.common.exception;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import jakarta.validation.ConstraintViolationException;

/**
 * Translates every failure into the error body of API v2 Appendix B.
 *
 * <p>The handler is the only place that knows HTTP status codes; services throw the typed
 * {@link ApiException} subclasses and stay transport-agnostic.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 401, 403, 404, 409, 422 and 503 raised by the services. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException exception) {
        List<FieldErrorResponse> fieldErrors = exception instanceof FieldValidationException validation
                ? validation.getFieldErrors() : List.of();
        return build(exception.getStatus(), exception.getCode(), exception.getMessage(), fieldErrors);
    }

    /** Bean-validation failures on a request body (422 VAL-010). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException exception) {
        List<FieldErrorResponse> fieldErrors = exception.getBindingResult().getFieldErrors().stream()
                .map(this::toFieldError)
                .toList();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.FIELD_VALIDATION,
                "اطلاعات ارسالی معتبر نیست", fieldErrors);
    }

    /**
     * Bean-validation failures on a bound {@code @ModelAttribute} query object (422 VAL-010); in
     * Spring Framework 7 this no longer arrives as a MethodArgumentNotValidException.
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ErrorResponse> handleBind(BindException exception) {
        List<FieldErrorResponse> fieldErrors = exception.getBindingResult().getFieldErrors().stream()
                .map(this::toFieldError)
                .toList();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.FIELD_VALIDATION,
                "اطلاعات ارسالی معتبر نیست", fieldErrors);
    }

    /** Method-level validation of query or path parameters (422 VAL-010). */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleMethodValidation(
            HandlerMethodValidationException exception) {
        List<FieldErrorResponse> fieldErrors = exception.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldErrorResponse(
                                result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())))
                .toList();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.FIELD_VALIDATION,
                "اطلاعات ارسالی معتبر نیست", fieldErrors);
    }

    /** Bean-validation failures on query parameters or path variables (422 VAL-010). */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException exception) {
        List<FieldErrorResponse> fieldErrors = exception.getConstraintViolations().stream()
                .map(violation -> new FieldErrorResponse(
                        violation.getPropertyPath().toString(), violation.getMessage()))
                .toList();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCodes.FIELD_VALIDATION,
                "اطلاعات ارسالی معتبر نیست", fieldErrors);
    }

    /** Malformed JSON or a value of the wrong type (400 VAL-001). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException exception) {
        return build(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION, "بدنه درخواست قابل خواندن نیست", List.of());
    }

    /** A missing query parameter (400 VAL-001). */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParameter(
            MissingServletRequestParameterException exception) {
        return build(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION,
                "پارامتر «" + exception.getParameterName() + "» لازم است", List.of());
    }

    /** A missing required multipart part (400 VAL-001). */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(
            MissingServletRequestPartException exception) {
        return build(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION,
                "بخش «" + exception.getRequestPartName() + "» لازم است", List.of());
    }

    /** A required HTTP header is missing (400 VAL-001). */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ErrorResponse> handleMissingHeader(MissingRequestHeaderException exception) {
        return build(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION,
                "هدر «" + exception.getHeaderName() + "» لازم است", List.of());
    }

    /** A query parameter or path variable of the wrong type (400 VAL-001). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return build(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION,
                "مقدار «" + exception.getName() + "» معتبر نیست", List.of());
    }

    /** The caller authenticated but lacks the required role (403 AUTH-011). */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException exception) {
        return build(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN,
                "شما به این بخش دسترسی ندارید", List.of());
    }

    /** No valid access token was presented (401 AUTH-002). */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException exception) {
        return build(HttpStatus.UNAUTHORIZED, ErrorCodes.INVALID_TOKEN,
                "برای دسترسی به این بخش باید وارد شوید", List.of());
    }

    /** Multipart upload larger than the configured limit (413 VAL-003). */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleTooLarge(MaxUploadSizeExceededException exception) {
        return build(HttpStatus.CONTENT_TOO_LARGE, ErrorCodes.UPLOAD_TOO_LARGE,
                "حجم فایل بیش از حد مجاز است", List.of());
    }

    /** Unsupported upload type (415 VAL-002). */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaType(HttpMediaTypeNotSupportedException exception) {
        return build(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCodes.UNSUPPORTED_MEDIA,
                "نوع فایل پشتیبانی نمی‌شود", List.of());
    }

    /**
     * The path exists but not for this method (405 VAL-001): for example a {@code PUT} on a route
     * that only serves {@code PATCH}. This used to fall through to
     * {@link #handleUnexpected(Exception)} and answer {@code 500 SRV-001}, which reported a client
     * contract mistake as a server fault. The {@code Allow} header names the methods the path
     * really serves.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException exception) {
        HttpStatus status = HttpStatus.METHOD_NOT_ALLOWED;
        ResponseEntity.BodyBuilder response = ResponseEntity.status(status);
        Set<HttpMethod> supported = exception.getSupportedHttpMethods();
        if (supported != null && !supported.isEmpty()) {
            response.allow(supported.toArray(new HttpMethod[0]));
        }
        return response.body(new ErrorResponse(Instant.now(), status.value(),
                ErrorCodes.VALIDATION, "متد درخواست برای این مسیر پشتیبانی نمی‌شود", List.of()));
    }

    /**
     * Two requests changed the same row concurrently (the {@code @Version} columns of doctors,
     * slots and appointments). The client must reload and retry, so this is a 409, not a 500.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(
            ObjectOptimisticLockingFailureException exception) {
        log.info("concurrent modification rejected: {}", exception.getMessage());
        return build(HttpStatus.CONFLICT, ErrorCodes.INVALID_STATE,
                "این اطلاعات هم‌زمان تغییر کرده است؛ دوباره تلاش کنید", List.of());
    }

    /**
     * A database constraint rejected the write (unique index, exclusion constraint or FK). The
     * booking path converts its own conflicts before reaching here, so this is the last resort.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException exception) {
        log.warn("database constraint rejected a write: {}", exception.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT, ErrorCodes.DUPLICATE, "این داده با محدودیت‌های سیستم تناقض دارد", List.of());
    }

    /** Anything unexpected (500 SRV-001); the cause is logged, never returned. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception exception) {
        log.error("unhandled exception", exception);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCodes.SERVER_ERROR,
                "خطای غیرمنتظره در سرور", List.of());
    }

    private FieldErrorResponse toFieldError(FieldError fieldError) {
        String message = fieldError.getDefaultMessage() == null ? "invalid value" : fieldError.getDefaultMessage();
        return new FieldErrorResponse(fieldError.getField(), message);
    }

    private static ResponseEntity<ErrorResponse> build(HttpStatus status, String code, String message,
                                                       List<FieldErrorResponse> fieldErrors) {
        return ResponseEntity.status(status)
                .body(new ErrorResponse(Instant.now(), status.value(), code, message, fieldErrors));
    }
}
