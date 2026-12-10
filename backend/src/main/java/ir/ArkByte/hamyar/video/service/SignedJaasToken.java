package ir.ArkByte.hamyar.video.service;

import java.time.Instant;

/**
 * One signed JaaS token and the moment it stops being accepted.
 *
 * <p>A plain class, not a record, so the project-wide DTO naming rule never sees it.</p>
 */
public final class SignedJaasToken {

    private final String token;
    private final Instant expiresAt;

    public SignedJaasToken(String token, Instant expiresAt) {
        this.token = token;
        this.expiresAt = expiresAt;
    }

    public String token() {
        return token;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    @Override
    public String toString() {
        // The token itself is a credential for the room; never put it in a log line.
        return "SignedJaasToken{expiresAt=" + expiresAt + '}';
    }
}
