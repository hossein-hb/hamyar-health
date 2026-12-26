package ir.ArkByte.hamyar.appointment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Field;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Mapping and field contract of the shared fallback link on {@link VirtualSession}. */
class VirtualSessionFallbackLinkTest {

    @Test
    @DisplayName("a new session has no fallback link and no expiration")
    void initialStateIsNull() {
        VirtualSession session = new VirtualSession(null);

        assertNull(session.getFallbackLinkUrl());
        assertNull(session.getFallbackLinkExpiresAt());
    }

    @Test
    @DisplayName("the fallback URL maps to fallback_link_url with length 500")
    void fallbackUrlMapping() throws Exception {
        Field field = VirtualSession.class.getDeclaredField("fallbackLinkUrl");
        Column column = field.getAnnotation(Column.class);
        Size size = field.getAnnotation(Size.class);

        assertEquals(String.class, field.getType());
        assertNotNull(column);
        assertEquals("fallback_link_url", column.name());
        assertEquals(500, column.length());
        assertNotNull(size);
        assertEquals(500, size.max());
    }

    @Test
    @DisplayName("the fallback expiration maps to fallback_link_expires_at as an Instant")
    void fallbackExpirationMapping() throws Exception {
        Field field = VirtualSession.class.getDeclaredField("fallbackLinkExpiresAt");
        Column column = field.getAnnotation(Column.class);

        assertEquals(Instant.class, field.getType());
        assertNotNull(column);
        assertEquals("fallback_link_expires_at", column.name());
    }

    @Test
    @DisplayName("the setters store the URL and the expiration together")
    void settersRoundTrip() {
        VirtualSession session = new VirtualSession(null);
        Instant expiresAt = Instant.parse("2035-06-01T10:40:00Z");

        session.setFallbackLinkUrl("https://meet.google.com/abc-defg-hij");
        session.setFallbackLinkExpiresAt(expiresAt);

        assertEquals("https://meet.google.com/abc-defg-hij", session.getFallbackLinkUrl());
        assertEquals(expiresAt, session.getFallbackLinkExpiresAt());
    }
}
