package ir.ArkByte.hamyar.video.service;

import java.util.Set;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;

/**
 * Binds a verified room event to the virtual session whose current room it names.
 *
 * <p>This handler owns the room lifecycle only: {@code ROOM_CREATED} and {@code ROOM_DESTROYED}. It
 * records the binding in {@code jaas_webhook_events.virtual_session_id} and writes nothing else. The
 * participant events are owned by {@link JaasParticipantConnectionHandler}, which takes the same
 * binding decision from {@link JaasRoomBindingResolver} and then stores the connection.</p>
 *
 * <p>Every other event type keeps the safe P2-02 outcome: {@code IGNORED} with {@code UNSUPPORTED},
 * and the stored event stays available in the inbox.</p>
 */
@Component
public class JaasRoomBindingHandler implements JaasWebhookHandler {

    /** The room lifecycle events this handler maps. */
    private static final Set<String> SUPPORTED_EVENT_TYPES = Set.of(
            "ROOM_CREATED",
            "ROOM_DESTROYED");

    private final JaasRoomBindingResolver bindingResolver;

    public JaasRoomBindingHandler(JaasRoomBindingResolver bindingResolver) {
        this.bindingResolver = bindingResolver;
    }

    @Override
    public boolean supports(String eventType) {
        return eventType != null && SUPPORTED_EVENT_TYPES.contains(eventType);
    }

    /**
     * Records the binding of the event's room, or leaves the event unbound.
     *
     * @return {@code PROCESSED} when the exact current room of one session was found, otherwise
     *         {@code IGNORED}; an unmapped event is never retried, because the room of a stored
     *         event does not change
     */
    @Override
    public JaasWebhookEventStatus handle(JaasWebhookEvent event) {
        Long sessionId = bindingResolver.resolveSessionId(event);
        if (sessionId == null) {
            return JaasWebhookEventStatus.IGNORED;
        }
        event.setVirtualSessionId(sessionId);
        return JaasWebhookEventStatus.PROCESSED;
    }
}
