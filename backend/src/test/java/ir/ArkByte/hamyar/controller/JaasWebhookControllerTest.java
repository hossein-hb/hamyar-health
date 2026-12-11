package ir.ArkByte.hamyar.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import ir.ArkByte.hamyar.video.api.JaasWebhookController;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.service.JaasSignatureVerifier;
import ir.ArkByte.hamyar.video.service.JaasWebhookIntakeService;

/**
 * HTTP contract of {@code POST /webhooks/jaas}: who is allowed in, which status each failure gets,
 * and what the route must not require (a Hamyar session or a CSRF token).
 *
 * <p>The real security chain and the real verifier run here; only the properties and the inbox are
 * replaced, so the CSRF exemption is exercised for this exact path only.</p>
 */
@WebMvcTest(JaasWebhookController.class)
@Import(JaasSignatureVerifier.class)
class JaasWebhookControllerTest extends WebMvcTestSupport {

    private static final String SECRET = "whsec_test_only_secret_value";
    private static final String PATH = "/webhooks/jaas";
    private static final String BODY = """
            {"idempotencyKey":"9e9e7420-562d-4659-8e22-44b9b22aaa49","customerId":"c-1",
             "appId":"vpaas-magic-cookie-test","eventType":"PARTICIPANT_JOINED",
             "sessionId":"9a441d60-ceaf-4eba-b0a8-a7d940a76e1b","timestamp":1765360800000,
             "fqn":"vpaas-magic-cookie-test/room-a",
             "data":{"id":"user-1","name":"Test User","email":"test.user@example.com"}}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JaasProperties properties;

    @MockitoBean
    private JaasWebhookIntakeService intakeService;

    @BeforeEach
    void webhookSetup() {
        when(properties.isWebhookConfigured()).thenReturn(true);
        when(properties.getWebhookSecret()).thenReturn(SECRET);
        when(properties.getWebhookTimestampToleranceSeconds()).thenReturn(300L);
        when(intakeService.store(any())).thenReturn(true);
    }

    @Test
    @DisplayName("a correctly signed delivery is stored and answered 200 without a session or CSRF token")
    void validDeliveryIsAccepted() throws Exception {
        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER, signatureFor(BODY, NOW.getEpochSecond())))
                .andExpect(status().isOk());

        verify(intakeService).store(argThat((JaasWebhookEvent event) ->
                "PARTICIPANT_JOINED".equals(event.getEventType())
                        && "room-a".equals(event.getRoomName())
                        && "vpaas-magic-cookie-test".equals(event.getAppId())
                        && "9e9e7420-562d-4659-8e22-44b9b22aaa49".equals(event.getIdempotencyKey())));
    }

    @Test
    @DisplayName("an invalid signature is 401 and nothing is stored")
    void invalidSignatureIsUnauthorized() throws Exception {
        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                "t=" + NOW.getEpochSecond() + ",v1=" + Base64.getEncoder()
                                        .encodeToString(new byte[32])))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-013"));

        verify(intakeService, never()).store(any());
    }

    @Test
    @DisplayName("a missing signature header is 401")
    void missingSignatureIsUnauthorized() throws Exception {
        mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-013"));
    }

    @Test
    @DisplayName("without a configured secret the route answers 503 and stores nothing")
    void missingSecretIsServiceUnavailable() throws Exception {
        when(properties.isWebhookConfigured()).thenReturn(false);
        when(properties.getWebhookSecret()).thenReturn("");

        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER, signatureFor(BODY, NOW.getEpochSecond())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SRV-002"));

        verify(intakeService, never()).store(any());
    }

    @Test
    @DisplayName("validly signed but malformed JSON is 400 and stores nothing")
    void malformedJsonIsBadRequest() throws Exception {
        String broken = "{\"idempotencyKey\":\"k-1\",\"eventType\":}";

        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(broken)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER, signatureFor(broken, NOW.getEpochSecond())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"));

        verify(intakeService, never()).store(any());
    }

    @Test
    @DisplayName("a signed body without idempotencyKey is 400")
    void missingIdempotencyKeyIsBadRequest() throws Exception {
        String withoutKey = "{\"eventType\":\"ROOM_CREATED\",\"timestamp\":1765360800000}";

        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withoutKey)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                signatureFor(withoutKey, NOW.getEpochSecond())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL-001"));
    }

    @Test
    @DisplayName("a non-JSON content type is 415")
    void unsupportedContentTypeIsRejected() throws Exception {
        mockMvc.perform(post(PATH)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(BODY)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER, signatureFor(BODY, NOW.getEpochSecond())))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("VAL-002"));
    }

    @Test
    @DisplayName("a body over 100 KB is 413 and is not stored")
    void oversizedBodyIsRejected() throws Exception {
        // The controller accepts 100 KB; this body is a little larger.
        String padding = "x".repeat(100 * 1024);
        String oversized = "{\"idempotencyKey\":\"k-1\",\"eventType\":\"ROOM_CREATED\","
                + "\"timestamp\":1765360800000,\"data\":{\"pad\":\"" + padding + "\"}}";

        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(oversized)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER,
                                signatureFor(oversized, NOW.getEpochSecond())))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("VAL-003"));

        verify(intakeService, never()).store(any());
    }

    @Test
    @DisplayName("a duplicate delivery is answered 200, because the event is already stored")
    void duplicateDeliveryIsOk() throws Exception {
        when(intakeService.store(any())).thenReturn(false);

        mockMvc.perform(post(PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY)
                        .header(JaasSignatureVerifier.SIGNATURE_HEADER, signatureFor(BODY, NOW.getEpochSecond())))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("CSRF is still enforced on the other POST routes")
    void otherPostRoutesStillNeedCsrf() throws Exception {
        mockMvc.perform(post("/notifications/read-all"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH-011"));
    }

    @Test
    @DisplayName("other API routes still need a session")
    void otherRoutesStillNeedAuthentication() throws Exception {
        mockMvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }

    /** {@code t=<seconds>,v1=<base64 HMAC-SHA256 over t + "." + body>}. */
    private static String signatureFor(String body, long timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return "t=" + timestamp + ",v1=" + Base64.getEncoder().encodeToString(digest);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
