package ir.ArkByte.hamyar.auth.api.dto;

/**
 * Result of the first and the second step of registration and of the password reset: the
 * short-lived token the next step must present, plus a human-readable status.
 */
public record OtpTokenResponse(String token, String message) {
}
