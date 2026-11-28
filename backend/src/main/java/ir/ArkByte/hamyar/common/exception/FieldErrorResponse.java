package ir.ArkByte.hamyar.common.exception;

/**
 * Per-field validation error. The rejected value is deliberately absent: it could echo a password
 * or a national ID into logs and responses (ERD D15).
 */
public record FieldErrorResponse(String field, String message) {
}
