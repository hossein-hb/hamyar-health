package ir.ArkByte.hamyar.video.service;

import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.video.config.SelfHostedJitsiProperties;

/**
 * Owns the room name of one appointment's Self-hosted Jitsi visit.
 *
 * <p>The room lives on the slot, where the project has always stored the meeting link, so no
 * migration and no second meeting domain is needed. A Self-hosted room URL is
 * {@code https://<domain>/<room>}: the host is the configured {@code hamyar.jitsi.domain}, which
 * matches {@code PUBLIC_URL} of the Jitsi stack ({@code infra/jitsi/.env.example}), and Jitsi
 * serves a conference at the root path of that host. Unlike JaaS, the App ID is not part of the
 * URL path.</p>
 *
 * <p>The room name is the prefix {@code jitsi-} followed by 128 random bits in lower-case hex. The
 * prefix is deliberately different from the JaaS {@code hamyar-} rooms, so
 * {@link MeetingUrlGenerator#isGenerated(String)} never mistakes a Self-hosted room for a
 * JaaS-generated one and cancellation or rescheduling cannot replace it with a JaaS URL. The name
 * carries no appointment id, name, e-mail address or phone number and is never the {@code *}
 * wildcard.</p>
 *
 * <p>A stored URL is reused only when it is a managed room of the configured Self-hosted domain.
 * A JaaS room URL or any other link is never replaced silently: the call fails with
 * {@code 409 BIZ-004} and the slot stays unchanged. The slot row is locked through
 * {@link AvailabilitySlotRepository#findByIdForUpdate(Long)} inside the transaction, so two
 * concurrent calls for the same slot serialize and settle on one room.</p>
 */
@Component
public class SelfHostedJitsiRoomService {

    /** Prefix of the Self-hosted rooms; distinct from the JaaS {@code hamyar-} rooms. */
    public static final String ROOM_PREFIX = "jitsi-";

    /** A managed Self-hosted room: the prefix and 128 random bits in lower-case hex. */
    private static final Pattern MANAGED_ROOM = Pattern.compile("^jitsi-[0-9a-f]{32}$");

    private final SelfHostedJitsiProperties properties;
    private final AvailabilitySlotRepository slotRepository;
    private final MeetingUrlGenerator meetingUrlGenerator;

    public SelfHostedJitsiRoomService(SelfHostedJitsiProperties properties,
                                      AvailabilitySlotRepository slotRepository,
                                      MeetingUrlGenerator meetingUrlGenerator) {
        this.properties = properties;
        this.slotRepository = slotRepository;
        this.meetingUrlGenerator = meetingUrlGenerator;
    }

    /**
     * The stable room of the appointment, created and persisted when the slot has no link.
     *
     * <p>Must run inside a transaction: the slot row is locked and the creation writes the slot.</p>
     */
    @Transactional
    public String roomFor(Appointment appointment) {
        if (appointment == null || appointment.getSlot() == null
                || appointment.getSlot().getId() == null) {
            throw new IllegalArgumentException(
                    "a Self-hosted Jitsi room needs a persisted appointment slot");
        }
        if (!properties.isEnabled()) {
            throw new IllegalStateException("Self-hosted Jitsi is disabled; set "
                    + "HAMYAR_JITSI_ENABLED=true and the configuration before a room is requested");
        }
        properties.validate();

        AvailabilitySlot slot = slotRepository.findByIdForUpdate(appointment.getSlot().getId())
                .orElseThrow(() -> new ResourceNotFoundException("بازه انتخاب‌شده یافت نشد"));
        String stored = slot.getMeetingUrl();
        if (stored == null || stored.isBlank()) {
            String room = newRoom();
            slot.setMeetingUrl(joinUrl(room));
            slotRepository.save(slot);
            return room;
        }
        String room = roomOf(stored);
        if (room != null) {
            return room;
        }
        throw conflictingUrl(stored);
    }

    /** The URL of one Self-hosted room: {@code https://<domain>/<room>}. */
    public String joinUrl(String room) {
        return "https://" + properties.getDomain() + "/" + room;
    }

    /**
     * The room of a stored link, or {@code null} when the link is not a managed room of the
     * configured Self-hosted domain.
     */
    public String roomOf(String meetingUrl) {
        if (meetingUrl == null) {
            return null;
        }
        String base = "https://" + properties.getDomain() + "/";
        if (!meetingUrl.startsWith(base)) {
            return null;
        }
        String room = meetingUrl.substring(base.length());
        return MANAGED_ROOM.matcher(room).matches() ? room : null;
    }

    /** A fresh, unguessable Self-hosted room name. */
    private static String newRoom() {
        return ROOM_PREFIX + UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * Refuses to replace a URL that belongs to JaaS or to an unknown source. Messages never echo
     * the stored URL.
     */
    private ConflictException conflictingUrl(String stored) {
        if (meetingUrlGenerator.isGenerated(stored) || meetingUrlGenerator.roomOf(stored) != null) {
            return ConflictException.invalidState(
                    "این بازه از قبل یک اتاق JaaS دارد و با اتاق Jitsi خودمیزبان جایگزین نمی‌شود");
        }
        return ConflictException.invalidState(
                "نشانی جلسه این بازه متعلق به Jitsi خودمیزبان نیست و جایگزین نمی‌شود");
    }
}
