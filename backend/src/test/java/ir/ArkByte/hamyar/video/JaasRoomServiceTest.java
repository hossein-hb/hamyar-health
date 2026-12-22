package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.service.MeetingUrlGenerator;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.video.config.JaasProperties;
import ir.ArkByte.hamyar.video.service.JaasRoomService;

/** Room reuse and rotation of one appointment's JaaS room. */
@ExtendWith(MockitoExtension.class)
class JaasRoomServiceTest {

    private static final Pattern MANAGED_ROOM = Pattern.compile("^hamyar-[0-9a-f]{32}$");
    private static final String APP_ID = "vpaas-magic-cookie-1fc542a3e4414a44b2611668195e2bfe";

    @Mock private AvailabilitySlotRepository slotRepository;

    private MeetingUrlGenerator generator;
    private JaasRoomService roomService;
    private User patient;
    private User doctorUser;
    private AvailabilitySlot slot;

    @BeforeEach
    void setUp() {
        JaasProperties properties = new JaasProperties();
        properties.setAppId(APP_ID);
        generator = new MeetingUrlGenerator(properties);
        roomService = new JaasRoomService(generator, slotRepository);
        patient = TestFixtures.user(42L, RoleName.PATIENT);
        doctorUser = TestFixtures.user(12L, RoleName.DOCTOR);
        slot = TestFixtures.slot(345L, TestFixtures.doctor(12L, doctorUser,
                TestFixtures.specialty(4, "قلب و عروق")));
    }

    @Test
    @DisplayName("a room URL follows the JaaS format https://8x8.vc/{APP_ID}/{ROOM}")
    void roomUrlFollowsTheJaasFormat() {
        String room = generator.newRoom();

        assertEquals("https://8x8.vc/" + APP_ID + "/" + room, generator.url(room));
        assertEquals(room, generator.roomOf(generator.url(room)));
        assertFalse(generator.roomOf("https://8x8.vc/" + room) != null);
    }

    @Test
    @DisplayName("a legacy meet.jit.si link is replaced by a managed room of this tenant")
    void legacyLinkIsRotated() {
        Appointment appointment = TestFixtures.appointment(501L, patient, slot.getDoctor(), slot,
                null);
        assertEquals("https://meet.jit.si/hamyar-345", slot.getMeetingUrl());

        String room = roomService.roomFor(appointment);

        assertTrue(MANAGED_ROOM.matcher(room).matches(), room);
        assertEquals(generator.url(room), slot.getMeetingUrl());
        verify(slotRepository).save(slot);
    }

    @Test
    @DisplayName("the same appointment keeps its room and writes nothing the second time")
    void roomIsStable() {
        Appointment appointment = TestFixtures.appointment(501L, patient, slot.getDoctor(), slot,
                null);

        String first = roomService.roomFor(appointment);
        String second = roomService.roomFor(appointment);

        assertEquals(first, second);
        verify(slotRepository, times(1)).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("two appointments never share a room")
    void twoAppointmentsDoNotShareARoom() {
        AvailabilitySlot otherSlot = TestFixtures.slot(346L, slot.getDoctor());
        Appointment first = TestFixtures.appointment(501L, patient, slot.getDoctor(), slot, null);
        Appointment second = TestFixtures.appointment(502L, patient, slot.getDoctor(), otherSlot,
                null);

        String firstRoom = roomService.roomFor(first);
        String secondRoom = roomService.roomFor(second);

        assertNotEquals(firstRoom, secondRoom);
        assertNotEquals(slot.getMeetingUrl(), otherSlot.getMeetingUrl());
    }

    @Test
    @DisplayName("a room of another App ID or a doctor-typed URL is rotated as well")
    void foreignOrManualLinkIsRotated() {
        Appointment appointment = TestFixtures.appointment(501L, patient, slot.getDoctor(), slot,
                null);

        slot.setMeetingUrl("https://8x8.vc/vpaas-magic-cookie-other/hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60");
        assertTrue(MANAGED_ROOM.matcher(roomService.roomFor(appointment)).matches());

        slot.setMeetingUrl("https://clinic.example.com/room/7");
        assertTrue(MANAGED_ROOM.matcher(roomService.roomFor(appointment)).matches());
    }

    @Test
    @DisplayName("the room is a bare random name, so it can carry no personal data")
    void roomCarriesNoPersonalData() {
        Appointment appointment = TestFixtures.appointment(501L, patient, slot.getDoctor(), slot,
                null);

        String room = roomService.roomFor(appointment);

        // The whole name is the prefix and 128 random bits. No name, e-mail address, phone number
        // or appointment id can fit into that shape. Checking single short substrings such as "42"
        // would fail at random, because hex digits can produce them by chance.
        assertTrue(room.matches("hamyar-[0-9a-f]{32}"), room);
    }

    @Test
    @DisplayName("an already managed room is not rewritten")
    void managedRoomIsReusedWithoutASave() {
        Appointment appointment = TestFixtures.appointment(501L, patient, slot.getDoctor(), slot,
                null);
        slot.setMeetingUrl(generator.url(
                "hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60"));

        String room = roomService.roomFor(appointment);

        assertEquals("hamyar-4f4910c3a94b4f6e8d1f0b2c3d4e5f60", room);
        verify(slotRepository, never()).save(any(AvailabilitySlot.class));
    }
}
