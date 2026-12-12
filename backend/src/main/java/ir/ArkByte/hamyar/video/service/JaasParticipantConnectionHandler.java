package ir.ArkByte.hamyar.video.service;

import java.util.Map;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Stores the connection edges of {@code PARTICIPANT_JOINED} and {@code PARTICIPANT_LEFT}.
 *
 * <p>The room binding is the P2-03 decision, taken by {@link JaasRoomBindingResolver}: an event that
 * names no exact current room stays unbound and writes no connection. When the room resolves, the
 * binding is recorded on the event and the participant identifiers are read from the verified body
 * stored at intake.</p>
 *
 * <p>Which identifiers identify a connection? JaaS documents {@code data.participantJid} as the
 * participant's XMPP jid, which addresses one client connection, and {@code data.participantId} as
 * the short participant identifier that is its first part. {@code data.id} is the {@code userId} of
 * the JWT, so it names a person who may join several times; it is passed on for identity resolution
 * (P2-06) but never takes part in the connection identity. The identity of a connection is
 * therefore the visit, the JaaS meeting {@code sessionId}, the participant id and the jid. The same
 * person in a second meeting of the same room gets a new {@code sessionId}, and a reconnect that
 * carries a new jid gets its own row. Two connections are never merged on {@code data.id}, the
 * e-mail or the display name.</p>
 *
 * <p>The documentation does not promise that the jid changes on every reconnect. If JaaS ever reuses
 * one jid for two connections in one meeting session, those two connections share a row; this task
 * reports that ambiguity instead of inventing an identifier. The stored event keeps the whole body,
 * so a later task can still reconcile.</p>
 *
 * <p>An event without the meeting session, the participant id or the participant jid is not guessed
 * into a connection: it ends as {@code IGNORED} and stays in the inbox.</p>
 */
@Component
public class JaasParticipantConnectionHandler implements JaasWebhookHandler {

    private static final String PARTICIPANT_JOINED = "PARTICIPANT_JOINED";
    private static final String PARTICIPANT_LEFT = "PARTICIPANT_LEFT";

    /** Column widths of the connection table; a longer value is not stored as a shorter one. */
    private static final int MAX_SESSION_ID = 100;
    private static final int MAX_PARTICIPANT_ID = 100;
    private static final int MAX_PARTICIPANT_JID = 255;
    private static final int MAX_JAAS_USER_ID = 100;
    private static final int MAX_DISCONNECT_REASON = 50;

    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {
    };

    private final JaasRoomBindingResolver bindingResolver;
    private final JaasParticipantConnectionService connectionService;
    private final ObjectMapper objectMapper;

    public JaasParticipantConnectionHandler(JaasRoomBindingResolver bindingResolver,
                                            JaasParticipantConnectionService connectionService,
                                            ObjectMapper objectMapper) {
        this.bindingResolver = bindingResolver;
        this.connectionService = connectionService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(String eventType) {
        return PARTICIPANT_JOINED.equals(eventType) || PARTICIPANT_LEFT.equals(eventType);
    }

    /**
     * Applies one JOIN or LEAVE edge of the connection that the event names.
     *
     * @return {@code PROCESSED} when the binding was found and the edge applied or already recorded;
     *         {@code IGNORED} when the room is not bound, an identifier is missing, or the edge
     *         contradicts the recorded state of its connection
     */
    @Override
    public JaasWebhookEventStatus handle(JaasWebhookEvent event) {
        Long virtualSessionId = bindingResolver.resolveSessionId(event);
        if (virtualSessionId == null) {
            return JaasWebhookEventStatus.IGNORED;
        }
        // The room is identified, so the binding is a fact even when the connection is not stored.
        event.setVirtualSessionId(virtualSessionId);

        JaasParticipantEdge edge = edgeOf(event);
        if (edge == null) {
            return JaasWebhookEventStatus.IGNORED;
        }
        return connectionService.record(virtualSessionId, edge)
                ? JaasWebhookEventStatus.PROCESSED
                : JaasWebhookEventStatus.IGNORED;
    }

    /** The identifiers of the connection, or {@code null} when the body does not carry them all. */
    private JaasParticipantEdge edgeOf(JaasWebhookEvent event) {
        String meetingSessionId = text(event.getSessionId(), MAX_SESSION_ID);
        if (meetingSessionId == null || event.getEventTs() == null) {
            return null;
        }
        Map<String, Object> payload = parse(event.getRawBody());
        if (payload == null || !(payload.get("data") instanceof Map<?, ?> data)) {
            return null;
        }
        String participantId = text(data.get("participantId"), MAX_PARTICIPANT_ID);
        String participantJid = text(data.get("participantJid"), MAX_PARTICIPANT_JID);
        if (participantId == null || participantJid == null) {
            return null;
        }
        return new JaasParticipantEdge(meetingSessionId, participantId, participantJid,
                text(data.get("id"), MAX_JAAS_USER_ID),
                text(data.get("disconnectReason"), MAX_DISCONNECT_REASON),
                PARTICIPANT_JOINED.equals(event.getEventType()), event.getEventTs());
    }

    /** The verified body as an object, or {@code null} when it is not readable as one. */
    private Map<String, Object> parse(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(rawBody, JSON_OBJECT);
        } catch (JacksonException exception) {
            // Intake stored a body that was valid JSON; a stored body that is not cannot be applied.
            return null;
        }
    }

    /** A trimmed identifier of at most {@code maxLength} characters, or {@code null}. */
    private static String text(Object value, int maxLength) {
        if (!(value instanceof String text)) {
            return null;
        }
        String trimmed = text.strip();
        return trimmed.isEmpty() || trimmed.length() > maxLength ? null : trimmed;
    }
}
