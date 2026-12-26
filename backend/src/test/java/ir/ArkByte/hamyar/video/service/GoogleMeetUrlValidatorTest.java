package ir.ArkByte.hamyar.video.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ir.ArkByte.hamyar.common.exception.FieldValidationException;

/** Validation policy of the doctor-entered Google Meet fallback URL. */
class GoogleMeetUrlValidatorTest {

    private static final String VALID = "https://meet.google.com/abc-defg-hij";

    private final GoogleMeetUrlValidator validator = new GoogleMeetUrlValidator();

    @Test
    @DisplayName("the standard Meet URL is accepted")
    void standardUrlAccepted() {
        assertDoesNotThrow(() -> validator.validate(VALID));
    }

    @Test
    @DisplayName("the host comparison is case-insensitive")
    void hostIsCaseInsensitive() {
        assertDoesNotThrow(() -> validator.validate("https://MEET.GOOGLE.COM/abc-defg-hij"));
        assertDoesNotThrow(() -> validator.validate("https://Meet.Google.Com/abc-defg-hij"));
    }

    @Test
    @DisplayName("non-https schemes are rejected")
    void nonHttpsRejected() {
        assertInvalid("http://meet.google.com/abc-defg-hij");
        assertInvalid("ftp://meet.google.com/abc-defg-hij");
        assertInvalid("https:/meet.google.com/abc-defg-hij");
        assertInvalid("HTTPS://meet.google.com/abc-defg-hij");
    }

    @Test
    @DisplayName("wrong hosts, subdomains, suffix tricks and trailing dots are rejected")
    void hostTricksRejected() {
        assertInvalid("https://meet.google.com.evil.example/abc-defg-hij");
        assertInvalid("https://meet.google.com-evil.example/abc-defg-hij");
        assertInvalid("https://abc.meet.google.com/abc-defg-hij");
        assertInvalid("https://meet.google.com./abc-defg-hij");
        assertInvalid("https://google.com/abc-defg-hij");
        assertInvalid("https://meet.google.co/abc-defg-hij");
        assertInvalid("https://meet.googleapis.com/abc-defg-hij");
    }

    @Test
    @DisplayName("user-info, explicit ports, queries and fragments are rejected")
    void uriPartsRejected() {
        assertInvalid("https://user@meet.google.com/abc-defg-hij");
        assertInvalid("https://user:pass@meet.google.com/abc-defg-hij");
        assertInvalid("https://meet.google.com:443/abc-defg-hij");
        assertInvalid("https://meet.google.com/abc-defg-hij?authuser=0");
        assertInvalid("https://meet.google.com/abc-defg-hij?");
        assertInvalid("https://meet.google.com/abc-defg-hij#section");
        assertInvalid("https://meet.google.com/abc-defg-hij#");
    }

    @Test
    @DisplayName("extra, encoded and malformed paths are rejected")
    void pathRejected() {
        assertInvalid("https://meet.google.com/abc-defg-hij/extra");
        assertInvalid("https://meet.google.com/abc-defg-hij-");
        assertInvalid("https://meet.google.com/abc%2Ddefg-hij");
        assertInvalid("https://meet.google.com/%61bc-defg-hij");
        assertInvalid("https://meet.google.com/");
        assertInvalid("https://meet.google.com");
        assertInvalid("https://meet.google.com/ABC-defg-hij");
        assertInvalid("https://meet.google.com/ab-defg-hij");
        assertInvalid("https://meet.google.com/abcd-defg-hij");
        assertInvalid("https://meet.google.com/abc-def-hij");
        assertInvalid("https://meet.google.com/abc-defgh-hij");
    }

    @Test
    @DisplayName("malformed URI syntax is rejected")
    void malformedUriRejected() {
        assertInvalid("https://meet.google.com/abc-defg-hij\\");
        assertInvalid("https://meet.google.com/abc-defg-hij%ZZ");
        assertInvalid("https://");
        assertInvalid("https:///abc-defg-hij");
    }

    @Test
    @DisplayName("null, blank, whitespace, control and non-ASCII input is rejected")
    void badCharactersRejected() {
        assertInvalid(null);
        assertInvalid("");
        assertInvalid("   ");
        assertInvalid(" https://meet.google.com/abc-defg-hij");
        assertInvalid("https://meet.google.com/abc-defg-hij ");
        assertInvalid("https://meet.google.com/abc defg hij");
        assertInvalid("https://meet.google.com/abc-defg-hij\n");
        assertInvalid("https://meet.google.com/abc-defg-h\u0000ij");
        assertInvalid("https://meet.google.com/abc-defg-h\u007Fij");
        assertInvalid("https://meet.google.com/abc-defg-\u062dij");
        assertInvalid("https://meet.google.com/abc-defg-h\u00EFj");
    }

    @Test
    @DisplayName("a URL longer than 500 characters is rejected")
    void tooLongRejected() {
        String tooLong = "https://meet.google.com/abc-defg-hij" + "a".repeat(470);
        assertInvalid(tooLong);
    }

    @Test
    @DisplayName("the error is 422 VAL-010 on field url and never echoes the submitted URL")
    void errorDoesNotEchoInput() {
        String secret = "https://meet.google.com.evil.example/secret-patient-token";
        FieldValidationException exception = assertInvalid(secret);

        assertEquals(422, exception.getStatus().value());
        assertEquals("VAL-010", exception.getCode());
        assertEquals(1, exception.getFieldErrors().size());
        assertEquals("url", exception.getFieldErrors().getFirst().field());
        assertFalse(exception.getMessage().contains(secret));
        assertFalse(exception.getFieldErrors().getFirst().message().contains(secret));
        assertFalse(exception.getFieldErrors().getFirst().message().contains("evil.example"));
    }

    private FieldValidationException assertInvalid(String url) {
        FieldValidationException exception =
                assertThrows(FieldValidationException.class, () -> validator.validate(url));
        assertEquals(422, exception.getStatus().value());
        assertEquals("VAL-010", exception.getCode());
        assertEquals("url", exception.getFieldErrors().getFirst().field());
        return exception;
    }
}
