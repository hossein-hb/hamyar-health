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

/**
 * Finds the virtual session whose current room a verified event names.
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
 * {@code ROOM_DESTROYED} that arrives first, a delayed event or a replay all take the same
 * decision.</p>
 *
 * <p>Only a session of a live or finished visit is considered: the appointment must still own its
 * room ({@code PENDING}, {@code CONFIRMED} or {@code COMPLETED}), and its session must not be
 * cancelled. A cancelled or rescheduled visit rotates the stored room, so its old room matches no
 * slot at all; the status check is the second guard for a room that was not rotated.</p>
 *
 * <p>The resolver writes nothing: the handler that owns the event type decides what to store.</p>
 */
@Component
public class JaasRoomBindingResolver {

    /** Appointment states that still own their room; a cancelled appointment does not. */
    private static final Set<AppointmentStatus> BINDABLE_APPOINTMENT_STATUSES = Set.of(
            AppointmentStatus.PENDING,
            AppointmentStatus.CONFIRMED,
            AppointmentStatus.COMPLETED);

    private final JaasProperties properties;
    private final MeetingUrlGenerator meetingUrlGenerator;
    private final VirtualSessionRepository virtualSessionRepository;

    public JaasRoomBindingResolver(JaasProperties properties,
                                   MeetingUrlGenerator meetingUrlGenerator,
                                   VirtualSessionRepository virtualSessionRepository) {
        this.properties = properties;
        this.meetingUrlGenerator = meetingUrlGenerator;
        this.virtualSessionRepository = virtualSessionRepository;
    }

    /**
     * Whether this stored link is the exact current room of exactly this one session.
     *
     * <p>The attendance report uses the same rule as a delivery (P2-09), so a queued event of a room
     * is attributed only where the processing itself would bind it: a rotated room, an ambiguous
     * room, a cancelled visit and a link outside the managed tenant all answer {@code false}.</p>
     */
    public boolean isExactRoomOf(String meetingUrl, Long virtualSessionId) {
        if (meetingUrl == null || virtualSessionId == null) {
            return false;
        }
        List<Long> candidates = virtualSessionRepository.findBindableIdsByMeetingUrl(meetingUrl,
                ConsultationType.VIRTUAL, BINDABLE_APPOINTMENT_STATUSES,
                VirtualSessionStatus.CANCELLED);
        return candidates.size() == 1 && virtualSessionId.equals(candidates.get(0));
    }

    /** The id of the single session whose current room this event names, or {@code null}. */
    public Long resolveSessionId(JaasWebhookEvent event) {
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
