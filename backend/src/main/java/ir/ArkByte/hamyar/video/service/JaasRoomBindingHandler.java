package ir.ArkByte.hamyar.video.service;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.VirtualSessionStatus;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEvent;
import ir.ArkByte.hamyar.video.domain.JaasWebhookEventStatus;

/**
 * Binds a verified JaaS event to the virtual session whose current room it names.
 *
 * <p>The room is the only identity that is used. The stored room of an appointment is the meeting
 * link of its slot, so the lookup compares the whole managed URL, built from the event's {@code fqn}
 * room part under the configured App ID, with the stored link. There is no prefix match, no
 * substring match and no similarity: a room that is not byte-for-byte the current room of exactly
 * one session stays unbound.</p>
 *
 * <p>The event's own envelope is checked first. The {@code appId} field must equal the configured
 * App ID, and {@code fqn}, documented as {@code <AppID>/<room name>}, must carry that same App ID.
 * An event of another tenant is therefore never bound, even when the room name is identical.</p>
 *
 * <p>Nothing is derived from the delivery order. The result depends only on the database state at
 * the moment of the attempt, so a participant event that arrives before {@code ROOM_CREATED}, a
 * {@code ROOM_DESTROYED} that arrives first, a delayed event or a replay all take the same decision.</p>
 *
 * <p>Only a session of a live or finished visit is considered: the appointment must still own its
 * room ({@code PENDING}, {@code CONFIRMED} or {@code COMPLETED}), and its session must not be
 * cancelled. A cancelled or rescheduled visit rotates the stored room, so its old room matches no
 * slot at all; the status check is the second guard for a room that was not rotated.</p>
 *
 * <p>The handler writes no attendance and no appointment state. It only records which session the
 * room belongs to; participant identity, join and leave times, and visit completion stay open for a
 * later task.</p>
 */
@Component
public class JaasRoomBindingHandler implements JaasWebhookHandler {

    /**
     * Event types this layer maps: the room lifecycle and the two participant edges that open and
     * close a meeting session. Every other type keeps the safe P2-02 outcome ({@code IGNORED} with
     * {@code UNSUPPORTED}) and stays available in the inbox for a later task.
     */
    private static final Set<String> SUPPORTED_EVENT_TYPES = Set.of(
            "ROOM_CREATED",
            "ROOM_DESTROYED",
            "PARTICIPANT_JOINED",
            "PARTICIPANT_LEFT");

    /** Appointment states that still own their room; a cancelled appointment does not. */
    private static final Set<AppointmentStatus> BINDABLE_APPOINTMENT_STATUSES = Set.of(
            AppointmentStatus.PENDING,
            AppointmentStatus.CONFIRMED,
            AppointmentStatus.COMPLETED);

    private final JaasProperties properties;
    private final MeetingUrlGenerator meetingUrlGenerator;
    private final VirtualSessionRepository virtualSessionRepository;

    public JaasRoomBindingHandler(JaasProperties properties,
                                  MeetingUrlGenerator meetingUrlGenerator,
                                  VirtualSessionRepository virtualSessionRepository) {
        this.properties = properties;
        this.meetingUrlGenerator = meetingUrlGenerator;
        this.virtualSessionRepository = virtualSessionRepository;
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
        Long sessionId = resolveSessionId(event);
        if (sessionId == null) {
            return JaasWebhookEventStatus.IGNORED;
        }
        event.setVirtualSessionId(sessionId);
        return JaasWebhookEventStatus.PROCESSED;
    }

    /** The id of the single session whose current room this event names, or {@code null}. */
    private Long resolveSessionId(JaasWebhookEvent event) {
        String appId = properties.getAppId();
        if (appId == null || appId.isBlank()) {
            // Without a configured App ID no tenant can be verified, so nothing is bound.
            return null;
        }
        if (!appId.equals(event.getAppId())) {
            return null;
        }
        String room = event.getRoomName();
        String fqn = event.getFqn();
        if (room == null || room.isBlank() || fqn == null || !fqn.equals(appId + "/" + room)) {
            // The documented form is `<AppID>/<room name>`; a mismatch is not an identity we trust.
            return null;
        }

        String meetingUrl = meetingUrlGenerator.url(room);
        List<Long> candidates = virtualSessionRepository.findBindableIdsByMeetingUrl(meetingUrl,
                ConsultationType.VIRTUAL, BINDABLE_APPOINTMENT_STATUSES,
                VirtualSessionStatus.CANCELLED);
        return candidates.size() == 1 ? candidates.get(0) : null;
    }
}
