package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.mapper.AppointmentMapper;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.BookingProposalRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentExpiryLockService;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService.Candidate;
import ir.ArkByte.hamyar.appointment.service.BookingProposalService.CandidateFilters;
import ir.ArkByte.hamyar.appointment.service.VoiceIntentParser;
import ir.ArkByte.hamyar.common.integration.SpeechToTextClient;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.doctor.repository.DoctorRepository;
import ir.ArkByte.hamyar.doctor.repository.SpecialtyRepository;
import ir.ArkByte.hamyar.doctor.service.SpecialtyResolver;
import ir.ArkByte.hamyar.location.domain.Address;
import ir.ArkByte.hamyar.location.domain.City;
import ir.ArkByte.hamyar.location.domain.Province;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Candidate eligibility of the real {@link BookingProposalService#findCandidates} implementation.
 * Repository queries are stubbed to return rows on purpose, so the service itself must reject
 * doctors and slots that the booking rules do not allow.
 */
@ExtendWith(MockitoExtension.class)
class BookingProposalServiceCandidateTest {

    private static final Instant NOW = Instant.parse("2026-12-16T09:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final ZoneId ZONE = ZoneOffset.UTC;

    @Mock private BookingProposalRepository proposalRepository;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private AppointmentExpiryLockService appointmentExpiryLockService;
    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private SpecialtyRepository specialtyRepository;
    @Mock private UserRepository userRepository;
    @Mock private AppointmentMapper appointmentMapper;
    @Mock private AppointmentService appointmentService;
    @Mock private VoiceIntentParser intentParser;
    @Mock private SpeechToTextClient speechToTextClient;

    private BookingProposalService service;
    private Specialty cardiology;

    @BeforeEach
    void setUp() {
        service = new BookingProposalService(proposalRepository, appointmentRepository,
                appointmentExpiryLockService, slotRepository, doctorRepository, specialtyRepository,
                new SpecialtyResolver(specialtyRepository), userRepository,
                appointmentMapper, appointmentService, intentParser,
                speechToTextClient, CLOCK, ZONE);
        cardiology = TestFixtures.specialty(3, "Cardiology");

        lenient().when(doctorRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(call -> new PageImpl<>(List.of()));
        lenient().when(slotRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of());
        lenient().when(appointmentRepository.existsActiveBySlotIdAt(any(), anyCollection(), any()))
                .thenReturn(false);
    }

    private Doctor doctor(long id, String name, Specialty specialty, boolean verified,
                          boolean accepting) {
        User user = TestFixtures.user(id, RoleName.DOCTOR);
        user.setFullName(name);
        Doctor doctor = TestFixtures.doctor(id, user, specialty);
        doctor.setVerificationStatus(verified ? DoctorVerificationStatus.VERIFIED
                : DoctorVerificationStatus.PENDING);
        doctor.setAcceptingBookings(accepting);
        return doctor;
    }

    private AvailabilitySlot slot(long id, Doctor doctor, Instant start, SlotSessionType type,
                                  boolean open) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, start, start.plusSeconds(1800), type);
        TestFixtures.setField(slot, "id", id);
        slot.setOpen(open);
        return slot;
    }

    private void stubDoctors(Doctor... doctors) {
        when(doctorRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(doctors)));
    }

    private void stubSlots(AvailabilitySlot... slots) {
        when(slotRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(slots));
    }

    @Test
    @DisplayName("booked, closed, past and wrong-type slots are never returned")
    void excludesUnavailableSlots() {
        Doctor doctor = doctor(20, "دکتر مریم رضایی", cardiology, true, true);
        Instant tomorrow = NOW.plusSeconds(86400);
        AvailabilitySlot free = slot(1, doctor, tomorrow, SlotSessionType.IN_PERSON, true);
        AvailabilitySlot booked = slot(2, doctor, tomorrow.plusSeconds(3600),
                SlotSessionType.IN_PERSON, true);
        AvailabilitySlot closed = slot(3, doctor, tomorrow.plusSeconds(7200),
                SlotSessionType.IN_PERSON, false);
        AvailabilitySlot past = slot(4, doctor, NOW.minusSeconds(3600),
                SlotSessionType.IN_PERSON, true);
        AvailabilitySlot wrongType = slot(5, doctor, tomorrow.plusSeconds(10800),
                SlotSessionType.VIRTUAL, true);
        stubDoctors(doctor);
        stubSlots(free, booked, closed, past, wrongType);
        when(appointmentRepository.existsActiveBySlotIdAt(eq(2L), anyCollection(), any()))
                .thenReturn(true);

        List<Candidate> result = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3, CandidateFilters.none(), ZONE);

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).slot().getId());
    }

    @Test
    @DisplayName("unverified, non-accepting, wrong-specialty and wrong-doctor doctors are excluded")
    void excludesIneligibleDoctors() {
        Specialty other = TestFixtures.specialty(4, "Neurology");
        Doctor good = doctor(20, "دکتر مریم رضایی", cardiology, true, true);
        Doctor unverified = doctor(21, "دکتر علی احمدی", cardiology, false, true);
        Doctor notAccepting = doctor(22, "دکتر سارا کریمی", cardiology, true, false);
        Doctor wrongSpecialty = doctor(23, "دکتر مریم رضایی", other, true, true);
        Instant tomorrow = NOW.plusSeconds(86400);
        AvailabilitySlot goodSlot = slot(1, good, tomorrow, SlotSessionType.IN_PERSON, true);
        stubDoctors(good, unverified, notAccepting, wrongSpecialty);
        stubSlots(goodSlot, slot(2, unverified, tomorrow, SlotSessionType.IN_PERSON, true),
                slot(3, notAccepting, tomorrow, SlotSessionType.IN_PERSON, true),
                slot(4, wrongSpecialty, tomorrow, SlotSessionType.IN_PERSON, true));

        List<Candidate> all = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3, CandidateFilters.none(), ZONE);
        assertEquals(1, all.size());
        assertEquals(20L, all.get(0).doctor().getId());

        List<Candidate> byName = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3,
                new CandidateFilters("رضایی", null, null, null, null, null, null), ZONE);
        assertEquals(1, byName.size());
        assertEquals(20L, byName.get(0).doctor().getId());

        List<Candidate> byMissingName = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3,
                new CandidateFilters("ناموجود", null, null, null, null, null, null), ZONE);
        assertTrue(byMissingName.isEmpty());
    }

    @Test
    @DisplayName("preferred time window only returns slots whose local start time matches")
    void filtersByPreferredTime() {
        Doctor doctor = doctor(20, "دکتر مریم رضایی", cardiology, true, true);
        AvailabilitySlot early = slot(1, doctor,
                Instant.parse("2026-12-17T07:30:00Z"), SlotSessionType.IN_PERSON, true);
        AvailabilitySlot morning = slot(2, doctor,
                Instant.parse("2026-12-17T10:00:00Z"), SlotSessionType.IN_PERSON, true);
        AvailabilitySlot evening = slot(3, doctor,
                Instant.parse("2026-12-17T16:00:00Z"), SlotSessionType.IN_PERSON, true);
        stubDoctors(doctor);
        stubSlots(early, morning, evening);

        List<Candidate> result = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3,
                new CandidateFilters(null, null, null, null, null,
                        LocalTime.of(9, 0), LocalTime.of(12, 0)), ZONE);

        assertEquals(1, result.size());
        assertEquals(2L, result.get(0).slot().getId());
    }

    @Test
    @DisplayName("structured city and district filters exclude doctors outside the requested area")
    void filtersByLocation() {
        Province tehran = new Province("تهران", "28");
        TestFixtures.setField(tehran, "id", 28L);
        City city = new City(tehran, "تهران");
        TestFixtures.setField(city, "id", 280L);
        Province isfahan = new Province("اصفهان", "06");
        TestFixtures.setField(isfahan, "id", 6L);
        City otherCity = new City(isfahan, "اصفهان");
        TestFixtures.setField(otherCity, "id", 60L);

        Doctor inTehran = doctor(20, "دکتر مریم رضایی", cardiology, true, true);
        inTehran.setAddress(new Address(city, "منطقه ۳", "خیابان ولیعصر", "1234567890",
                null, null));
        Doctor inIsfahan = doctor(21, "دکتر علی احمدی", cardiology, true, true);
        inIsfahan.setAddress(new Address(otherCity, "مرکز شهر", "خیابان چهارباغ",
                "1234567890", null, null));
        Instant tomorrow = NOW.plusSeconds(86400);
        stubDoctors(inTehran, inIsfahan);
        stubSlots(slot(1, inTehran, tomorrow, SlotSessionType.IN_PERSON, true),
                slot(2, inIsfahan, tomorrow, SlotSessionType.IN_PERSON, true));

        CandidateFilters tehranFilter = new CandidateFilters(null, 28L, 280L, null, null,
                null, null);
        List<Candidate> tehranResult = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3, tehranFilter, ZONE);
        assertEquals(1, tehranResult.size());
        assertEquals(20L, tehranResult.get(0).doctor().getId());

        CandidateFilters districtFilter = new CandidateFilters(null, 28L, 280L,
                Address.keyOf("منطقه ۳"), null, null, null);
        List<Candidate> districtResult = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3, districtFilter, ZONE);
        assertEquals(1, districtResult.size());
        assertEquals(20L, districtResult.get(0).doctor().getId());

        CandidateFilters wrongDistrict = new CandidateFilters(null, 28L, 280L,
                Address.keyOf("منطقه ۹۹"), null, null, null);
        assertTrue(service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3, wrongDistrict, ZONE).isEmpty());
    }

    @Test
    @DisplayName("candidates are ordered by earliest slot across doctors before applying the limit")
    void ordersByEarliestSlot() {
        Doctor first = doctor(20, "دکتر مریم رضایی", cardiology, true, true);
        Doctor second = doctor(21, "دکتر علی احمدی", cardiology, true, true);
        Instant base = NOW.plusSeconds(86400);
        stubDoctors(first, second);
        when(slotRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(slot(1, first, base.plusSeconds(3600),
                                SlotSessionType.IN_PERSON, true)),
                        List.of(slot(2, second, base.plusSeconds(1800),
                                SlotSessionType.IN_PERSON, true)));

        List<Candidate> result = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 1, CandidateFilters.none(), ZONE);

        assertEquals(1, result.size());
        assertEquals(2L, result.get(0).slot().getId());
    }

    @Test
    @DisplayName("only bookable future slots are considered and the option limit is respected")
    void respectsLimit() {
        Doctor doctor = doctor(20, "دکتر مریم رضایی", cardiology, true, true);
        Instant tomorrow = NOW.plusSeconds(86400);
        stubDoctors(doctor);
        stubSlots(slot(1, doctor, tomorrow, SlotSessionType.IN_PERSON, true),
                slot(2, doctor, tomorrow.plusSeconds(1800), SlotSessionType.IN_PERSON, true),
                slot(3, doctor, tomorrow.plusSeconds(3600), SlotSessionType.IN_PERSON, true),
                slot(4, doctor, tomorrow.plusSeconds(5400), SlotSessionType.IN_PERSON, true));

        List<Candidate> result = service.findCandidates(cardiology,
                ir.ArkByte.hamyar.appointment.domain.ConsultationType.IN_PERSON,
                NOW, null, NOW, 3, CandidateFilters.none(), ZONE);

        assertEquals(3, result.size());
        // The fixture date is a Wednesday; verify the test date assumption explicitly.
        assertEquals(DayOfWeek.WEDNESDAY, NOW.atZone(ZONE).getDayOfWeek());
    }
}
