package ir.ArkByte.hamyar.video.service;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;

/**
 * Owns the room name of one appointment's video visit.
 *
 * <p>The room lives on the slot, where the project has always stored the meeting link, so no
 * migration and no second meeting domain is needed. A stored link is reused only when it is a
 * managed room of the configured JaaS App ID; anything else (a legacy {@code meet.jit.si} URL, a
 * link the doctor typed, a room of another App ID) is replaced by a fresh random room inside the
 * caller's transaction. The room is 128 random bits, so it cannot be guessed and carries no name,
 * e-mail, phone number or appointment id.</p>
 *
 * <p>Two consequences are intended: the doctor cannot choose the room (a client-chosen room would
 * not match the signed {@code room} claim), and a cancelled or rescheduled appointment rotates the
 * room so a later booking of the same slot never receives the previous URL.</p>
 */
@Component
public class JaasRoomService {

    private final MeetingUrlGenerator meetingUrlGenerator;
    private final AvailabilitySlotRepository slotRepository;

    public JaasRoomService(MeetingUrlGenerator meetingUrlGenerator,
                           AvailabilitySlotRepository slotRepository) {
        this.meetingUrlGenerator = meetingUrlGenerator;
        this.slotRepository = slotRepository;
    }

    /**
     * The stable room of the appointment, rotated and persisted when the stored link is unusable.
     *
     * <p>Must run inside a transaction: the rotation writes the slot.</p>
     */
    public String roomFor(Appointment appointment) {
        AvailabilitySlot slot = appointment.getSlot();
        String stored = meetingUrlGenerator.roomOf(slot.getMeetingUrl());
        if (stored != null) {
            return stored;
        }
        String room = meetingUrlGenerator.newRoom();
        slot.setMeetingUrl(meetingUrlGenerator.url(room));
        slotRepository.save(slot);
        return room;
    }

    /** The URL of a room, as the browser builds it for the SDK. */
    public String joinUrl(String room) {
        return meetingUrlGenerator.url(room);
    }
}
