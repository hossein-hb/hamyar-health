package ir.ArkByte.hamyar.common.exception;

import java.time.Instant;
import java.util.List;

/** Standard error body sent by the API (API v2 Appendix B). */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String code,
        String message,
        List<FieldErrorResponse> fieldErrors) {
}
