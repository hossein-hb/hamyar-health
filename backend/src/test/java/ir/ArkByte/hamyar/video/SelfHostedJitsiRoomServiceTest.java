package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.config.SelfHostedJitsiProperties;
import ir.ArkByte.hamyar.video.service.SelfHostedJitsiRoomService;
import ir.ArkByte.hamyar.video.service.SelfHostedJitsiTokenIssuer;
import tools.jackson.databind.json.JsonMapper;

/** Room creation, reuse and provider protection of the Self-hosted Jitsi room. */
@ExtendWith(MockitoExtension.class)
class SelfHostedJitsiRoomServiceTest {

    private static final String DOMAIN = "meet.example.test";
    private static final String SECRET =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String EXISTING_ROOM = "jitsi-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";
    private static final String JAAS_APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";
    private static final String JAAS_ROOM = "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60";

    @Mock private AvailabilitySlotRepository slotRepository;

    private SelfHostedJitsiProperties properties;
    private MeetingUrlGenerator meetingUrlGenerator;
    private SelfHostedJitsiRoomService roomService;
    private Appointment appointment;
    private AvailabilitySlot slot;

    @BeforeEach
    void setUp() {
        properties = new SelfHostedJitsiProperties();
        properties.setEnabled(true);
        properties.setDomain(DOMAIN);
        properties.setAppId("hamyar");
        properties.setAppSecret(SECRET);
        JaasProperties jaasProperties = new JaasProperties();
        jaasProperties.setAppId(JAAS_APP_ID);
        meetingUrlGenerator = new MeetingUrlGenerator(jaasProperties);
        roomService = new SelfHostedJitsiRoomService(properties, slotRepository,
                meetingUrlGenerator);
        slot = TestFixtures.slot(345L, TestFixtures.doctor(12L,
                TestFixtures.user(12L, RoleName.DOCTOR),
                TestFixtures.specialty(4, "قلب و عروق")));
        appointment = TestFixtures.appointment(501L,
                TestFixtures.user(42L, RoleName.PATIENT), slot.getDoctor(), slot, null);
        lenient().when(slotRepository.findByIdForUpdate(345L)).thenReturn(Optional.of(slot));
    }

    @Test
    @DisplayName("a missing room is created, persisted and uses the Self-hosted URL format")
    void createsAndPersistsRoom() {
        slot.setMeetingUrl(null);

        String room = roomService.roomFor(appointment);

        assertTrue(room.matches("^jitsi-[0-9a-f]{32}$"), room);
        assertEquals("https://" + DOMAIN + "/" + room, slot.getMeetingUrl());
        assertEquals(room, roomService.roomOf(slot.getMeetingUrl()));
        verify(slotRepository).findByIdForUpdate(345L);
        verify(slotRepository).save(slot);
    }

    @Test
    @DisplayName("the join URL is https://<domain>/<room> with no App ID path")
    void joinUrlUsesTheSelfHostedDomain() {
        assertEquals("https://" + DOMAIN + "/" + EXISTING_ROOM,
                roomService.joinUrl(EXISTING_ROOM));
        assertEquals(EXISTING_ROOM,
                roomService.roomOf("https://" + DOMAIN + "/" + EXISTING_ROOM));
        assertNull(roomService.roomOf("https://" + DOMAIN + "/hamyar-"
                + "4f4910c3a94b4f6e8d1f0b2c3d4e5f60"));
    }

    @Test
    @DisplayName("an existing managed Self-hosted room is reused without a write")
    void reusesExistingRoomWithoutSaving() {
        slot.setMeetingUrl("https://" + DOMAIN + "/" + EXISTING_ROOM);

        String room = roomService.roomFor(appointment);

        assertEquals(EXISTING_ROOM, room);
        verify(slotRepository).findByIdForUpdate(345L);
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("repeated calls keep the same room and write only once")
    void repeatedCallsAreIdempotent() {
        slot.setMeetingUrl(null);

        String first = roomService.roomFor(appointment);
        String second = roomService.roomFor(appointment);

        assertEquals(first, second);
        assertEquals("https://" + DOMAIN + "/" + first, slot.getMeetingUrl());
        verify(slotRepository, times(1)).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("two appointments on different slots never share a room")
    void twoSlotsGetDifferentRooms() {
        AvailabilitySlot otherSlot = TestFixtures.slot(346L, slot.getDoctor());
        otherSlot.setMeetingUrl(null);
        Appointment otherAppointment = TestFixtures.appointment(502L,
                appointment.getPatient(), slot.getDoctor(), otherSlot, null);
        when(slotRepository.findByIdForUpdate(346L)).thenReturn(Optional.of(otherSlot));

        slot.setMeetingUrl(null);
        String first = roomService.roomFor(appointment);
        String second = roomService.roomFor(otherAppointment);

        assertNotEquals(first, second);
    }

    @Test
    @DisplayName("a JaaS-managed room URL is never overwritten")
    void jaasManagedUrlIsNotOverwritten() {
        String stored = "https://8x8.vc/" + JAAS_APP_ID + "/" + JAAS_ROOM;
        slot.setMeetingUrl(stored);

        assertThrows(ConflictException.class, () -> roomService.roomFor(appointment));

        assertEquals(stored, slot.getMeetingUrl());
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("a legacy JaaS-generated room URL is not overwritten")
    void jaasGeneratedUrlIsNotOverwritten() {
        String stored = "https://meet.jit.si/" + JAAS_ROOM;
        slot.setMeetingUrl(stored);

        assertThrows(ConflictException.class, () -> roomService.roomFor(appointment));

        assertEquals(stored, slot.getMeetingUrl());
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("an unrelated manual URL is not overwritten and is not echoed in the error")
    void manualUrlIsNotOverwritten() {
        String stored = "https://clinic.example.com/room/7";
        slot.setMeetingUrl(stored);

        ConflictException failure = assertThrows(ConflictException.class,
                () -> roomService.roomFor(appointment));

        assertEquals(stored, slot.getMeetingUrl());
        assertFalse(failure.getMessage().contains(stored));
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("a URL of another Self-hosted domain or a wrong room shape is rejected safely")
    void unclassifiableUrlIsRejected() {
        for (String stored : new String[] {
                "https://other.example.test/" + EXISTING_ROOM,
                "http://" + DOMAIN + "/" + EXISTING_ROOM,
                "https://" + DOMAIN + "/hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60",
                "https://" + DOMAIN + "/*",
                "https://" + DOMAIN + "/jitsi-4f49"}) {
            slot.setMeetingUrl(stored);

            assertThrows(ConflictException.class, () -> roomService.roomFor(appointment), stored);
            assertEquals(stored, slot.getMeetingUrl());
        }
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("the room name is random, not a wildcard and not JaaS-generated")
    void roomNameIsSafe() {
        slot.setMeetingUrl(null);

        String room = roomService.roomFor(appointment);
        String url = slot.getMeetingUrl();

        assertTrue(room.matches("^jitsi-[0-9a-f]{32}$"), room);
        assertNotEquals("*", room);
        assertFalse(room.startsWith("hamyar-"));
        assertFalse(meetingUrlGenerator.isGenerated(url));
        assertNull(meetingUrlGenerator.roomOf(url));
        assertTrue(url.length() <= 500);
    }

    @Test
    @DisplayName("the generated room name is accepted by the Self-hosted token issuer")
    void generatedRoomIsAcceptedByTheTokenIssuer() {
        slot.setMeetingUrl(null);
        SelfHostedJitsiTokenIssuer issuer = new SelfHostedJitsiTokenIssuer(properties,
                JsonMapper.builder().build());
        Instant now = Instant.parse("2026-11-11T09:00:00Z");

        String room = roomService.roomFor(appointment);
        var token = issuer.issue(room, 42L, "دکتر مریم", now, now.plusSeconds(1800), true);

        assertNotNull(token);
        assertNotNull(token.token());
    }

    @Test
    @DisplayName("a missing appointment or slot is rejected following project conventions")
    void missingAppointmentOrSlotIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> roomService.roomFor(null));

        Appointment withoutSlot = TestFixtures.appointment(503L,
                appointment.getPatient(), slot.getDoctor(), slot, null);
        withoutSlot.setSlot(null);
        assertThrows(IllegalArgumentException.class, () -> roomService.roomFor(withoutSlot));

        when(slotRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());
        AvailabilitySlot deletedSlot = TestFixtures.slot(999L, slot.getDoctor());
        Appointment missingSlot = TestFixtures.appointment(504L,
                appointment.getPatient(), slot.getDoctor(), deletedSlot, null);
        assertThrows(ResourceNotFoundException.class, () -> roomService.roomFor(missingSlot));
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("the service refuses to run while Self-hosted Jitsi is disabled")
    void disabledServiceRefusesToCreateARoom() {
        SelfHostedJitsiProperties disabled = new SelfHostedJitsiProperties();
        SelfHostedJitsiRoomService disabledService = new SelfHostedJitsiRoomService(disabled,
                slotRepository, meetingUrlGenerator);

        assertThrows(IllegalStateException.class, () -> disabledService.roomFor(appointment));
        verifyNoInteractions(slotRepository);
    }
}
