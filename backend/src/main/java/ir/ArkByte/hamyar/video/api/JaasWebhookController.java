package ir.ArkByte.hamyar.video.api;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ir.ArkByte.hamyar.common.exception.IntegrationUnavailableException;
import ir.ArkByte.hamyar.common.exception.InvalidWebhookPayloadException;
import ir.ArkByte.hamyar.common.exception.PayloadTooLargeException;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.service.JaasSignatureVerifier;
import ir.ArkByte.hamyar.video.service.JaasWebhookIntakeService;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Receives the JaaS (Jitsi as a Service) webhook deliveries; API path {@code POST /webhooks/jaas}.
 *
 * <p>JaaS calls this endpoint with a signed JSON body and expects a {@code 2xx}, otherwise it retries
 * with an exponential back-off. It has no Hamyar account, so the route is public and CSRF-free while
 * every other route keeps its session and CSRF rules. The signature is what authenticates the
 * caller: the body is read as raw bytes, verified first, and only then parsed.</p>
 *
 * <p>This endpoint only stores what it verified, as {@code PENDING}. It maps nothing to an
 * appointment and writes no attendance: a {@code 200} means "received", not "understood". A
 * duplicate delivery is also {@code 200}, because the event is already stored.</p>
 */
@RestController
@RequestMapping("/webhooks")
public class JaasWebhookController {

    /** Largest body accepted: JaaS events are a few kilobytes; 100 KB leaves ample headroom. */
    static final int MAX_BODY_BYTES = 100 * 1024;

    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {
    };

    private final JaasSignatureVerifier signatureVerifier;
    private final JaasWebhookIntakeService intakeService;
    private final JaasProperties properties;
    private final ObjectMapper objectMapper;

    public JaasWebhookController(JaasSignatureVerifier signatureVerifier,
                                 JaasWebhookIntakeService intakeService,
                                 JaasProperties properties,
                                 ObjectMapper objectMapper) {
        this.signatureVerifier = signatureVerifier;
        this.intakeService = intakeService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * Verifies one delivery and stores it.
     *
     * <p>Status contract: {@code 200} accepted or already stored; {@code 400} malformed or
     * unreadable body; {@code 401} missing or invalid signature; {@code 413} body too large;
     * {@code 415} not JSON; {@code 503} no webhook secret configured.</p>
     */
    @PostMapping(path = "/jaas", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> receive(HttpServletRequest request) throws IOException {
        if (!properties.isWebhookConfigured() || !signatureVerifier.isConfigured()) {
            // Nothing is trusted while there is no secret to check a signature against.
            throw new IntegrationUnavailableException(
                    "سرویس ویدیو برای دریافت رویدادها تنظیم نشده است");
        }

        byte[] rawBody = readBounded(request.getInputStream());
        // Verify before parsing: the signature covers these exact bytes, not a re-serialised copy.
        signatureVerifier.verify(request.getHeader(JaasSignatureVerifier.SIGNATURE_HEADER), rawBody);

        Map<String, Object> payload = parse(rawBody);
        JaasWebhookEvent event = toEvent(payload, rawBody);
        intakeService.store(event);
        return ResponseEntity.ok().build();
    }

    /** Reads at most {@link #MAX_BODY_BYTES}; a longer body is refused without buffering it whole. */
    private static byte[] readBounded(InputStream input) throws IOException {
        byte[] buffer = new byte[MAX_BODY_BYTES + 1];
        int read = 0;
        int chunk;
        while (read < buffer.length && (chunk = input.read(buffer, read, buffer.length - read)) != -1) {
            read += chunk;
        }
        if (read > MAX_BODY_BYTES) {
            throw new PayloadTooLargeException("حجم بدنهٔ درخواست بیش از حد مجاز است");
        }
        byte[] body = new byte[read];
        System.arraycopy(buffer, 0, body, 0, read);
        return body;
    }

    private Map<String, Object> parse(byte[] rawBody) {
        try {
            Map<String, Object> payload = objectMapper.readValue(rawBody, JSON_OBJECT);
            if (payload == null) {
                throw new InvalidWebhookPayloadException("بدنهٔ رویداد خالی است");
            }
            return payload;
        } catch (JacksonException exception) {
            throw new InvalidWebhookPayloadException("بدنهٔ رویداد قابل خواندن نیست");
        }
    }

    /**
     * Builds the inbox row. Only the envelope is used: {@code data} stays inside {@code raw_body},
     * because it carries the participant's name and e-mail and needs no column of its own.
     */
    private static JaasWebhookEvent toEvent(Map<String, Object> payload, byte[] rawBody) {
        String idempotencyKey = requiredText(payload, "idempotencyKey", 100);
        String eventType = requiredText(payload, "eventType", 60);
        Object timestamp = payload.get("timestamp");
        if (!(timestamp instanceof Number number)) {
            throw new InvalidWebhookPayloadException("رویداد زمان‌بندی timestamp ندارد");
        }
        Long eventTs = number.longValue();

        JaasWebhookEvent event = new JaasWebhookEvent(idempotencyKey, eventType, eventTs,
                new String(rawBody, java.nio.charset.StandardCharsets.UTF_8));
        event.setCustomerId(optionalText(payload, "customerId", 100));
        event.setSessionId(optionalText(payload, "sessionId", 100));
        event.setAppId(optionalText(payload, "appId", 200));
        String fqn = optionalText(payload, "fqn", 400);
        event.setFqn(fqn);
        event.setRoomName(roomName(fqn));
        return event;
    }

    /** {@code fqn} is {@code <AppID>/<room name>}; the room part is what the mapping will match. */
    private static String roomName(String fqn) {
        if (fqn == null) {
            return null;
        }
        int separator = fqn.indexOf('/');
        if (separator < 0 || separator == fqn.length() - 1) {
            return null;
        }
        String room = fqn.substring(separator + 1);
        return room.length() <= 300 ? room : null;
    }

    private static String requiredText(Map<String, Object> payload, String field, int maxLength) {
        Object value = payload.get(field);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new InvalidWebhookPayloadException("فیلد «" + field + "» در رویداد لازم است");
        }
        String trimmed = text.strip();
        if (trimmed.length() > maxLength) {
            throw new InvalidWebhookPayloadException("فیلد «" + field + "» بیش از حد بلند است");
        }
        return trimmed;
    }

    /** Optional envelope field: absent, null or too long is stored as {@code null}. */
    private static String optionalText(Map<String, Object> payload, String field, int maxLength) {
        Object value = payload.get(field);
        if (!(value instanceof String text) || text.isBlank()) {
            return null;
        }
        String trimmed = text.strip();
        return trimmed.length() <= maxLength ? trimmed : null;
    }
}
