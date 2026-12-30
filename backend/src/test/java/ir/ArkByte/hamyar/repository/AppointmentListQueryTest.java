package ir.ArkByte.hamyar.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.repository.AppointmentSpecifications;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.EntityManager;

/**
 * The appointment list behind {@code GET /appointments} (API 3.5.3), exercised against a real
 * database instead of a mock: every combination of the optional filters must return the same rows as
 * before and must never widen the result beyond the caller's own appointments.
 *
 * <p>The old JPQL compared a nullable parameter with {@code ? is null}, which PostgreSQL rejects at
 * parse time ("could not determine data type of parameter $n") on any request that omitted a
 * filter. The specification only adds the predicates that carry a value, so all four recipes run
 * unchanged here.</p>
 */
@DataJpaTest
class AppointmentListQueryTest {

    private static final Instant DAY = Instant.parse("2027-01-10T09:00:00Z");
    private static final PageRequest PAGE = PageRequest.of(0, 20, Sort.by("startAt").descending());

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private AppointmentRepository appointmentRepository;

    private User patient;
    private User otherPatient;
    private Doctor doctor;
    private Appointment first;
    private Appointment second;
    private Appointment third;
    private Appointment foreign;

    @BeforeEach
    void seed() {
        Role role = entityManager.find(Role.class, (short) 1);
        if (role == null) {
            role = new Role((short) 1, RoleName.PATIENT);
            entityManager.persist(role);
        }
        patient = user("list-query-patient@example.com", "0000000001", "بیمار یک", role);
        otherPatient = user("list-query-other@example.com", "0000000002", "بیمار دو", role);
        Specialty specialty = new Specialty("قلب");
        entityManager.persist(specialty);
        doctor = new Doctor(user("list-query-doctor@example.com", "0000000003",
                "دکتر مریم احمدی", role), specialty, "LIC-LIST-1");
        entityManager.persist(doctor);

        first = appointment(patient, doctor, DAY, AppointmentStatus.CONFIRMED);
        second = appointment(patient, doctor, DAY.plusSeconds(86400), AppointmentStatus.COMPLETED);
        third = appointment(patient, doctor, DAY.plusSeconds(2 * 86400), AppointmentStatus.CANCELLED);
        foreign = appointment(otherPatient, doctor, DAY.plusSeconds(3600), AppointmentStatus.CONFIRMED);
        entityManager.flush();
    }

    @Test
    @DisplayName("no filter returns the caller's appointments, newest first")
    void noFilter() {
        Page<Appointment> page = list(null, null, null);

        assertEquals(List.of(third.getId(), second.getId(), first.getId()), starts(page));
        assertEquals(3, page.getTotalElements());
    }

    @Test
    @DisplayName("only from keeps the appointments starting at or after it")
    void onlyFrom() {
        Page<Appointment> page = list(null, DAY.plusSeconds(86400), null);

        assertEquals(List.of(third.getId(), second.getId()), starts(page));
    }

    @Test
    @DisplayName("only to keeps the appointments starting before it")
    void onlyTo() {
        Page<Appointment> page = list(null, null, DAY.plusSeconds(86400));

        assertEquals(List.of(first.getId()), starts(page));
    }

    @Test
    @DisplayName("from and to bound the window, from inclusive and to exclusive")
    void bothBounds() {
        // from is inclusive and to is exclusive: the row starting exactly at `to` is not in the window.
        assertEquals(List.of(first.getId()), starts(list(null, DAY, DAY.plusSeconds(86400))));
        assertEquals(List.of(second.getId(), first.getId()),
                starts(list(null, DAY, DAY.plusSeconds(86400 + 1))));
        assertEquals(List.of(third.getId()), starts(list(null, DAY.plusSeconds(2 * 86400), null)));
        assertEquals(0, list(null, DAY.plusSeconds(3 * 86400), null).getTotalElements());
    }

    @Test
    @DisplayName("the status filter combines with the date window")
    void statusCombinesWithDates() {
        AppointmentStatus confirmed = AppointmentStatus.CONFIRMED;

        assertEquals(List.of(first.getId()), starts(list(confirmed, null, null)));
        assertEquals(List.of(first.getId()),
                starts(list(confirmed, DAY, DAY.plusSeconds(2 * 86400))));
        assertEquals(0, list(confirmed, DAY.plusSeconds(86400), null).getTotalElements());
        assertEquals(List.of(third.getId()),
                starts(list(AppointmentStatus.CANCELLED, null, null)));
        assertEquals(List.of(third.getId(), second.getId(), first.getId()),
                starts(listWith(List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED,
                        AppointmentStatus.CANCELLED), null, null)));
    }

    @Test
    @DisplayName("no filter combination can return another user's appointment")
    void neverReturnsAnotherUsersAppointments() {
        assertEquals(List.of(first.getId()),
                starts(list(null, DAY.minusSeconds(3600), DAY.plusSeconds(7200))));
        assertEquals(List.of(first.getId()), starts(listWith(List.of(AppointmentStatus.CONFIRMED),
                DAY.minusSeconds(3600), DAY.plusSeconds(7200))));

        Page<Appointment> foreignPage = appointmentRepository.findAll(
                AppointmentSpecifications.ownedBy(otherPatient.getId(), null, null, null), PAGE);
        assertEquals(List.of(foreign.getId()), starts(foreignPage));
        assertTrue(foreignPage.getContent().stream()
                .allMatch(appointment -> appointment.getPatient().getId().equals(otherPatient.getId())));
    }

    @Test
    @DisplayName("default order is createdAt DESC, id DESC across pages, not startAt")
    void newestReservationsFirstWithDeterministicTieBreakAndPagination() {
        Role role = entityManager.find(Role.class, (short) 1);
        User orderingPatient = user("list-order-patient@example.com", "0000000099",
                "بیمار مرتب‌سازی", role);
        Long patientId = orderingPatient.getId();

        // startAt deliberately runs opposite to createdAt so the test proves createdAt is used.
        Appointment oldest = appointment(orderingPatient, doctor,
                DAY.plusSeconds(5 * 86400), AppointmentStatus.CONFIRMED);
        Appointment middle = appointment(orderingPatient, doctor,
                DAY.plusSeconds(4 * 86400), AppointmentStatus.CONFIRMED);
        Appointment newestLowId = appointment(orderingPatient, doctor,
                DAY.plusSeconds(3600), AppointmentStatus.CONFIRMED);
        Appointment newestMiddleId = appointment(orderingPatient, doctor,
                DAY.plusSeconds(2 * 86400), AppointmentStatus.CONFIRMED);
        Appointment newestHighId = appointment(orderingPatient, doctor,
                DAY.plusSeconds(3 * 86400), AppointmentStatus.CONFIRMED);
        entityManager.flush();

        Instant dec10 = Instant.parse("2026-12-10T10:00:00Z");
        Instant dec12 = Instant.parse("2026-12-12T10:00:00Z");
        Instant dec15 = Instant.parse("2026-12-15T10:00:00Z");
        setCreatedAt(oldest, dec10);
        setCreatedAt(middle, dec12);
        // Three reservations share the same creation instant; id DESC must order them.
        setCreatedAt(newestLowId, dec15);
        setCreatedAt(newestMiddleId, dec15);
        setCreatedAt(newestHighId, dec15);
        entityManager.flush();
        entityManager.clear();

        List<Long> expected = List.of(newestHighId.getId(), newestMiddleId.getId(),
                newestLowId.getId(), middle.getId(), oldest.getId());

        Page<Appointment> first = appointmentRepository.findAll(
                AppointmentSpecifications.ownedBy(patientId, null, null, null), defaultPage(0, 2));
        Page<Appointment> second = appointmentRepository.findAll(
                AppointmentSpecifications.ownedBy(patientId, null, null, null), defaultPage(1, 2));
        Page<Appointment> third = appointmentRepository.findAll(
                AppointmentSpecifications.ownedBy(patientId, null, null, null), defaultPage(2, 2));

        assertEquals(5, first.getTotalElements());
        assertEquals(3, first.getTotalPages());
        assertEquals(List.of(newestHighId.getId(), newestMiddleId.getId()), ids(first));
        assertEquals(List.of(newestLowId.getId(), middle.getId()), ids(second));
        assertEquals(List.of(oldest.getId()), ids(third));

        List<Long> concatenated = new ArrayList<>();
        concatenated.addAll(ids(first));
        concatenated.addAll(ids(second));
        concatenated.addAll(ids(third));
        assertEquals(expected, concatenated);
        assertEquals(expected.size(), concatenated.stream().distinct().count());
        first.getContent().forEach(appointment -> assertNotNull(appointment.getCreatedAt()));
        assertEquals(dec15, first.getContent().get(0).getCreatedAt());
    }

    private static PageRequest defaultPage(int page, int size) {
        return PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    }

    private void setCreatedAt(Appointment appointment, Instant createdAt) {
        entityManager.createNativeQuery("update appointments set created_at = ?1 where id = ?2")
                .setParameter(1, Timestamp.from(createdAt))
                .setParameter(2, appointment.getId())
                .executeUpdate();
    }

    private static List<Long> ids(Page<Appointment> page) {
        return page.getContent().stream().map(Appointment::getId).toList();
    }

    private Page<Appointment> list(AppointmentStatus status, Instant from, Instant to) {
        return listWith(status == null ? null : List.of(status), from, to);
    }

    private Page<Appointment> listWith(List<AppointmentStatus> statuses, Instant from, Instant to) {
        return appointmentRepository.findAll(
                AppointmentSpecifications.ownedBy(patient.getId(), statuses, from, to), PAGE);
    }

    private static List<Long> starts(Page<Appointment> page) {
        return page.getContent().stream().map(Appointment::getId).toList();
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("0912" + nationalId.substring(4));
        user.setPasswordChangedAt(DAY);
        entityManager.persist(user);
        return user;
    }

    private Appointment appointment(User owner, Doctor doctor, Instant startAt,
                                    AppointmentStatus status) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt, startAt.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setMeetingUrl("https://meet.jit.si/hamyar-" + startAt.toEpochMilli());
        entityManager.persist(slot);
        Appointment appointment = new Appointment(owner, doctor, slot, startAt,
                startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
        appointment.setStatus(status);
        if (status == AppointmentStatus.CANCELLED) {
            // The schema ties the state to the cancellation stamp.
            appointment.setCancelledAt(startAt.minusSeconds(3600));
        }
        entityManager.persist(appointment);
        return appointment;
    }
}
