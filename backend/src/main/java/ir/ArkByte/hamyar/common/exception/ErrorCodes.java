package ir.ArkByte.hamyar.common.exception;

/**
 * Standard error codes of API v2 Appendix B, plus {@link #INTEGRATION_UNAVAILABLE} for the AI and
 * speech-to-text ports that are not wired in the MVP.
 */
public final class ErrorCodes {

    /** 400: malformed request; also the 405 of a method the path does not serve. */
    public static final String VALIDATION = "VAL-001";
    /** 422: field validation failed. */
    public static final String FIELD_VALIDATION = "VAL-010";
    /** 415: unsupported media type. */
    public static final String UNSUPPORTED_MEDIA = "VAL-002";
    /** 413: upload too large. */
    public static final String UPLOAD_TOO_LARGE = "VAL-003";

    /** 401: wrong e-mail or password. */
    public static final String BAD_CREDENTIALS = "AUTH-001";
    /** 401: missing, invalid or expired token. */
    public static final String INVALID_TOKEN = "AUTH-002";
    /** 401: account temporarily locked. */
    public static final String ACCOUNT_LOCKED = "AUTH-003";
    /** 401: account disabled. */
    public static final String ACCOUNT_DISABLED = "AUTH-004";
    /** 403: authenticated but not allowed. */
    public static final String FORBIDDEN = "AUTH-011";
    /** 403: session link requested outside its window. */
    public static final String SESSION_WINDOW = "AUTH-012";
    /** 401: JaaS webhook signature missing, malformed, stale or not matching the body. */
    public static final String INVALID_WEBHOOK_SIGNATURE = "AUTH-013";

    /** 404: not found or not visible to this user. */
    public static final String NOT_FOUND = "RES-001";

    /** 409: uniqueness conflict. */
    public static final String DUPLICATE = "BIZ-001";
    /** 409: slot already booked. */
    public static final String SLOT_TAKEN = "BIZ-002";
    /** 409: overlapping slot or appointment. */
    public static final String OVERLAP = "BIZ-003";
    /** 409: invalid state transition. */
    public static final String INVALID_STATE = "BIZ-004";

    /** 422: business rule violated. */
    public static final String BUSINESS_RULE = "BIZ-010";

    /** 500: unexpected server error. */
    public static final String SERVER_ERROR = "SRV-001";
    /** 503: an external integration (LLM, speech-to-text) is not available. */
    public static final String INTEGRATION_UNAVAILABLE = "SRV-002";
    /** 503: the e-mail provider rejected a message the caller depends on (a one-time code). */
    public static final String NOTIFICATION_FAILED = "SRV-003";

    private ErrorCodes() {
    }
}
