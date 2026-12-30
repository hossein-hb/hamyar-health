package ir.ArkByte.hamyar.video.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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
 * <p>Room settlement is concurrency-safe: the slot row is locked for update and reloaded before
 * its {@code meeting_url} is read or changed. Callers lock the appointment first, so the lock order
 * is appointment, then slot, and every caller of the same appointment's room sees the same
 * committed value. A valid managed room is never rotated; only an unusable link is replaced.</p>
 *
 * <p>Two consequences are intended: the doctor cannot choose the room (a client-chosen room would
 * not match the signed {@code room} claim), and a cancelled or rescheduled appointment rotates the
 * room so a later booking of the same slot never receives the previous URL.</p>
 */
@Component
public class JaasRoomService {

    private final MeetingUrlGenerator meetingUrlGenerator;
    private final AvailabilitySlotRepository slotRepository;
    private final EntityManager entityManager;

    public JaasRoomService(MeetingUrlGenerator meetingUrlGenerator,
                           AvailabilitySlotRepository slotRepository,
                           EntityManager entityManager) {
        this.meetingUrlGenerator = meetingUrlGenerator;
        this.slotRepository = slotRepository;
        this.entityManager = entityManager;
    }

    /**
     * The stable room of the appointment, rotated and persisted when the stored link is unusable.
     *
     * <p>Must run inside a transaction: the rotation locks and writes the slot. The slot row is
     * reloaded under the lock so a stale {@code appointment.getSlot()} cannot overwrite a room
     * committed by another transaction.</p>
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String roomFor(Appointment appointment) {
        AvailabilitySlot slot = lockSlot(appointment == null ? null : appointment.getSlot());
        String stored = meetingUrlGenerator.roomOf(slot.getMeetingUrl());
        if (stored != null) {
            return stored;
        }
        String room = meetingUrlGenerator.newRoom();
        slot.setMeetingUrl(meetingUrlGenerator.url(room));
        slotRepository.save(slot);
        return room;
    }

    /**
     * Rotates the generated room of a cancelled or rescheduled visit under the same slot lock.
     *
     * <p>Only a JaaS-generated link is replaced; a doctor-supplied link, a Shared Fallback Link
     * and a Self-hosted Jitsi room URL stay untouched.</p>
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void rotateGeneratedRoom(AvailabilitySlot slot) {
        AvailabilitySlot locked = lockSlot(slot);
        if (meetingUrlGenerator.isGenerated(locked.getMeetingUrl())) {
            locked.setMeetingUrl(meetingUrlGenerator.generate());
            slotRepository.save(locked);
        }
    }

    /** The URL of a room, as the browser builds it for the SDK. */
    public String joinUrl(String room) {
        return meetingUrlGenerator.url(room);
    }

    private AvailabilitySlot lockSlot(AvailabilitySlot reference) {
        if (reference == null || reference.getId() == null) {
            throw new IllegalStateException("a JaaS room needs a persisted availability slot");
        }
        AvailabilitySlot slot = entityManager.find(AvailabilitySlot.class, reference.getId());
        if (slot == null) {
            throw new IllegalStateException("availability slot " + reference.getId() + " not found");
        }
        entityManager.refresh(slot, LockModeType.PESSIMISTIC_WRITE);
        return slot;
    }
}
