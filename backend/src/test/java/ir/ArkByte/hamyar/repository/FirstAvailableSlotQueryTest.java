package ir.ArkByte.hamyar.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.doctor.repository.AvailabilitySlotRepository;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.EntityManager;

/**
 * The "first bookable window" query behind {@code firstAvailableSlot} in the doctor list
 * (API 3.4.2), run against a real database instead of a mock: a past, closed or booked window must
 * never win, and a doctor whose windows are all taken must simply be absent from the result.
 */
@DataJpaTest
class FirstAvailableSlotQueryTest {

    /** Noon of the seeded day; every window before it is in the past. */
    private static final Instant NOW = Instant.parse("2027-01-10T12:00:00Z");
    private static final List<AppointmentStatus> ACTIVE =
            List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED,
                    AppointmentStatus.PENDING_PAYMENT);

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private AvailabilitySlotRepository slotRepository;

    private Doctor busyDoctor;
    private Doctor freeDoctor;

    private Instant firstFree;

    @BeforeEach
    void seed() {
        Role role = entityManager.find(Role.class, (short) 1);
        if (role == null) {
            role = new Role((short) 1, RoleName.PATIENT);
            entityManager.persist(role);
        }
        Specialty specialty = new Specialty("قلب");
        entityManager.persist(specialty);
        User patient = user("first-slot-patient@example.com", "0000000010", "بیمار", role);

        busyDoctor = doctor("first-slot-doctor@example.com", "0000000011", specialty, role);
        freeDoctor = doctor("first-slot-free@example.com", "0000000012", specialty, role);

        // Everything before NOW is PAST, a taken window is BOOKED and a closed one is UNAVAILABLE.
        slot(busyDoctor, NOW.minusSeconds(3 * 3600), true, null);
        slot(busyDoctor, NOW.plusSeconds(3600), true, AppointmentStatus.CONFIRMED);
        slot(busyDoctor, NOW.plusSeconds(2 * 3600), false, null);
        firstFree = NOW.plusSeconds(3 * 3600);
        // A cancelled appointment does not hold the window, so this one counts as free.
        slot(busyDoctor, firstFree, true, AppointmentStatus.CANCELLED);
        slot(busyDoctor, NOW.plusSeconds(4 * 3600), true, null);
        slot(busyDoctor, NOW.plusSeconds(86400), true, null);

        // This doctor has a single window and it is already booked.
        slot(freeDoctor, NOW.plusSeconds(3600), true, AppointmentStatus.CONFIRMED);

        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("past, booked and closed windows never become the first available slot")
    void firstAvailableIgnoresPastBookedAndClosedWindows() {
        Map<Long, Instant> firstAvailable = firstAvailableFor(List.of(busyDoctor.getId(), freeDoctor.getId()));

        assertEquals(firstFree, firstAvailable.get(busyDoctor.getId()));
        assertTrue(!firstAvailable.containsKey(freeDoctor.getId()));
    }

    @Test
    @DisplayName("a doctor without any bookable window is simply absent from the result")
    void firstAvailableIsEmptyWhenEveryWindowIsTaken() {
        Map<Long, Instant> firstAvailable = firstAvailableFor(List.of(freeDoctor.getId()));

        assertTrue(firstAvailable.isEmpty());
    }

    @Test
    @DisplayName("an open pending-payment hold keeps the slot busy while an expired one is ignored")
    void pendingPaymentHoldIsTimeAware() {
        Role role = entityManager.find(Role.class, (short) 1);
        Specialty specialty = entityManager.createQuery("select s from Specialty s", Specialty.class)
                .setMaxResults(1).getSingleResult();
        Doctor doctor = doctor("pending-hold-doctor@example.com", "0000000014", specialty, role);
        slotWithPendingHold(doctor, NOW.plusSeconds(3600), NOW.plusSeconds(900));
        Instant later = NOW.plusSeconds(7200);
        slotWithPendingHold(doctor, later, NOW.minusSeconds(60));
        entityManager.flush();
        entityManager.clear();

        Map<Long, Instant> firstAvailable = firstAvailableFor(List.of(doctor.getId()));

        assertEquals(later, firstAvailable.get(doctor.getId()));
    }

    private void slotWithPendingHold(Doctor doctor, Instant startAt, Instant expiresAt) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setOpen(true);
        entityManager.persist(slot);
        Appointment appointment = new Appointment(firstPatient(), doctor, slot, startAt,
                startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.PENDING_PAYMENT);
        appointment.snapshotPrice(new java.math.BigDecimal("100000.00"));
        appointment.setPaymentExpiresAt(expiresAt);
        entityManager.persist(appointment);
    }

    private Map<Long, Instant> firstAvailableFor(List<Long> doctorIds) {
        return slotRepository.findFirstAvailableSlots(doctorIds, NOW, ACTIVE).stream()
                .collect(Collectors.toMap(
                        AvailabilitySlotRepository.FirstAvailableSlot::getDoctorId,
                        AvailabilitySlotRepository.FirstAvailableSlot::getFirstStart));
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("0912" + nationalId.substring(4));
        user.setPasswordChangedAt(NOW);
        entityManager.persist(user);
        return user;
    }

    private Doctor doctor(String email, String nationalId, Specialty specialty, Role role) {
        Doctor doctor = new Doctor(user(email, nationalId, "دکتر نمونه", role), specialty, "LIC-" + nationalId);
        entityManager.persist(doctor);
        return doctor;
    }

    /** Persists one window; a non-null status books it with an appointment in that state. */
    private AvailabilitySlot slot(Doctor doctor, Instant startAt, boolean open,
                                  AppointmentStatus bookedWith) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setOpen(open);
        slot.setMeetingUrl("https://meet.jit.si/hamyar-" + startAt.toEpochMilli());
        entityManager.persist(slot);

        if (bookedWith != null) {
            Appointment appointment = new Appointment(firstPatient(), doctor, slot, startAt,
                    startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
            appointment.setStatus(bookedWith);
            entityManager.persist(appointment);
        }
        return slot;
    }

    private User firstPatient() {
        return entityManager.createQuery("select u from User u where u.email = :email", User.class)
                .setParameter("email", "first-slot-patient@example.com")
                .getSingleResult();
    }
}
