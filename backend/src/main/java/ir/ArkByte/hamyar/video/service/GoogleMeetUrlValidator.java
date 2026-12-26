package ir.ArkByte.hamyar.video.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.common.exception.FieldValidationException;

/**
 * Validates a doctor-entered Google Meet URL before it is stored as the shared fallback link.
 *
 * <p>Only one structure is accepted: {@code https://meet.google.com/abc-defg-hij}. The check uses
 * {@link java.net.URI} parsing and exact raw-component comparison, never a prefix or substring
 * match. The submitted URL is never included in an error message or a log line.</p>
 */
@Component
public class GoogleMeetUrlValidator {

    /** Maximum accepted URL length, matching the persisted column. */
    public static final int MAX_LENGTH = 500;

    /** The exact accepted hostname. */
    public static final String HOST = "meet.google.com";

    /** Exact room-code path: three lowercase letters, four, three. */
    private static final Pattern ROOM_PATH = Pattern.compile("^/[a-z]{3}-[a-z]{4}-[a-z]{3}$");

    private static final String INVALID_MESSAGE = "نشانی جلسه باید یک لینک معتبر Google Meet باشد";

    /**
     * Rejects any input that does not match the approved Google Meet URL format.
     *
     * @param url the doctor-submitted URL; returned unchanged by the caller when valid
     * @throws FieldValidationException 422 VAL-010 on field {@code url}
     */
    public void validate(String url) {
        if (url == null || url.isBlank()) {
            throw invalid();
        }
        if (url.length() > MAX_LENGTH) {
            throw invalid();
        }
        // Printable ASCII only: this rejects whitespace, control characters and all non-ASCII input.
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                throw invalid();
            }
        }
        if (!url.startsWith("https://")) {
            throw invalid();
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException exception) {
            throw invalid();
        }
        if (uri.isOpaque() || !"https".equals(uri.getScheme())) {
            throw invalid();
        }
        String rawAuthority = uri.getRawAuthority();
        if (rawAuthority == null || !HOST.equalsIgnoreCase(rawAuthority)) {
            throw invalid();
        }
        if (uri.getRawUserInfo() != null || rawAuthority.contains("@")) {
            throw invalid();
        }
        if (uri.getPort() != -1 || rawAuthority.contains(":")) {
            throw invalid();
        }
        String host = uri.getHost();
        if (host == null || host.endsWith(".") || !HOST.equalsIgnoreCase(host)) {
            throw invalid();
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw invalid();
        }
        String rawPath = uri.getRawPath();
        if (rawPath == null || !ROOM_PATH.matcher(rawPath).matches()) {
            throw invalid();
        }
    }

    private static FieldValidationException invalid() {
        return new FieldValidationException("url", INVALID_MESSAGE);
    }
}
