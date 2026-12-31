package ir.ArkByte.hamyar.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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
 * {@link AppointmentSpecifications#forAdmin} against a real database: the administrator list has
 * no ownership predicate, every filter is optional, the status filter accepts several values and
 * the start window is {@code [from, to)}.
 */
@DataJpaTest
class AppointmentSpecificationsTest {

    private static final Instant DAY = Instant.parse("2027-01-10T09:00:00Z");
    private static final PageRequest PAGE =
            PageRequest.of(0, 20, Sort.by("startAt").ascending());

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private AppointmentRepository appointmentRepository;

    private User patient;
    private User otherPatient;
    private Doctor doctor;
    private Doctor otherDoctor;
    private Appointment confirmedFirst;
    private Appointment completedSecond;
    private Appointment cancelledThird;
    private Appointment otherPatientConfirmed;

    @BeforeEach
    void seed() {
        Role role = entityManager.find(Role.class, (short) 1);
        if (role == null) {
            role = new Role((short) 1, RoleName.PATIENT);
            entityManager.persist(role);
        }
        patient = user("spec-admin-patient@example.com", "0000000101", "بیمار یک", role);
        otherPatient = user("spec-admin-other@example.com", "0000000102", "بیمار دو", role);
        Specialty specialty = new Specialty("قلب");
        entityManager.persist(specialty);
        doctor = new Doctor(user("spec-admin-doctor@example.com", "0000000103",
                "دکتر مریم احمدی", role), specialty, "LIC-SPEC-1");
        entityManager.persist(doctor);
        otherDoctor = new Doctor(user("spec-admin-doctor2@example.com", "0000000104",
                "دکتر رضا کریمی", role), specialty, "LIC-SPEC-2");
        entityManager.persist(otherDoctor);

        confirmedFirst = appointment(patient, doctor, DAY, AppointmentStatus.CONFIRMED);
        completedSecond = appointment(patient, doctor, DAY.plusSeconds(86400),
                AppointmentStatus.COMPLETED);
        cancelledThird = appointment(patient, doctor, DAY.plusSeconds(2 * 86400),
                AppointmentStatus.CANCELLED);
        otherPatientConfirmed = appointment(otherPatient, otherDoctor, DAY.plusSeconds(5 * 86400),
                AppointmentStatus.CONFIRMED);
        entityManager.flush();
    }

    @Test
    @DisplayName("all filters null returns every appointment")
    void allNullReturnsEveryAppointment() {
        Page<Appointment> page = list(null, null, null, null, null);

        assertEquals(4, page.getTotalElements());
        assertEquals(ids(confirmedFirst, completedSecond, cancelledThird, otherPatientConfirmed),
                idsOf(page));
    }

    @Test
    @DisplayName("a status filter keeps only appointments in that status")
    void statusFilter() {
        assertEquals(ids(confirmedFirst, otherPatientConfirmed),
                idsOf(list(List.of(AppointmentStatus.CONFIRMED), null, null, null, null)));
        assertEquals(ids(completedSecond),
                idsOf(list(List.of(AppointmentStatus.COMPLETED), null, null, null, null)));
        assertEquals(ids(cancelledThird),
                idsOf(list(List.of(AppointmentStatus.CANCELLED), null, null, null, null)));
    }

    @Test
    @DisplayName("repeated statuses keep appointments in every selected status")
    void repeatedStatuses() {
        assertEquals(ids(confirmedFirst, cancelledThird, otherPatientConfirmed),
                idsOf(list(List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED),
                        null, null, null, null)));
        assertEquals(ids(confirmedFirst, completedSecond, cancelledThird,
                        otherPatientConfirmed),
                idsOf(list(List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED,
                        AppointmentStatus.CANCELLED), null, null, null, null)));
    }

    @Test
    @DisplayName("from and to bound startAt, from inclusive and to exclusive")
    void startWindowIsFromInclusiveToExclusive() {
        // The row starting exactly at `from` is in the window.
        assertEquals(ids(confirmedFirst),
                idsOf(list(null, DAY, DAY.plusSeconds(86400), null, null)));
        // The row starting exactly at `to` is outside the window.
        assertEquals(0, list(null, null, DAY, null, null).getTotalElements());
        assertEquals(ids(completedSecond),
                idsOf(list(null, DAY.plusSeconds(86400), DAY.plusSeconds(2 * 86400), null, null)));
        // from-only: nothing earlier than the bound remains.
        assertEquals(ids(cancelledThird, otherPatientConfirmed),
                idsOf(list(null, DAY.plusSeconds(2 * 86400), null, null, null)));
        // to-only: everything starting before the bound remains.
        assertEquals(ids(confirmedFirst),
                idsOf(list(null, null, DAY.plusSeconds(86400), null, null)));
    }

    @Test
    @DisplayName("a patient filter keeps only that patient's appointments")
    void patientFilter() {
        assertEquals(ids(confirmedFirst, completedSecond, cancelledThird),
                idsOf(list(null, null, null, patient.getId(), null)));
        assertEquals(ids(otherPatientConfirmed),
                idsOf(list(null, null, null, otherPatient.getId(), null)));
    }

    @Test
    @DisplayName("a doctor filter keeps only that doctor's appointments")
    void doctorFilter() {
        assertEquals(ids(confirmedFirst, completedSecond, cancelledThird),
                idsOf(list(null, null, null, null, doctor.getId())));
        assertEquals(ids(otherPatientConfirmed),
                idsOf(list(null, null, null, null, otherDoctor.getId())));
    }

    @Test
    @DisplayName("every filter combines: status, window, patient and doctor are all applied")
    void combinedFilters() {
        List<AppointmentStatus> statuses =
                List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED);

        assertEquals(ids(confirmedFirst),
                idsOf(list(statuses, DAY, DAY.plusSeconds(86400), patient.getId(),
                        doctor.getId())));
        assertEquals(ids(completedSecond),
                idsOf(list(List.of(AppointmentStatus.COMPLETED), DAY, null,
                        patient.getId(), doctor.getId())));
        assertEquals(ids(confirmedFirst, completedSecond, cancelledThird),
                idsOf(list(List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.COMPLETED,
                        AppointmentStatus.CANCELLED), DAY, DAY.plusSeconds(3 * 86400),
                        patient.getId(), doctor.getId())));
        assertEquals(0, list(statuses, DAY, DAY.plusSeconds(86400), otherPatient.getId(),
                doctor.getId()).getTotalElements());
    }

    private Page<Appointment> list(List<AppointmentStatus> statuses, Instant from, Instant to,
                                   Long patientId, Long doctorId) {
        return appointmentRepository.findAll(
                AppointmentSpecifications.forAdmin(statuses, from, to, patientId, doctorId),
                PAGE);
    }

    private static Set<Long> ids(Appointment... appointments) {
        return Arrays.stream(appointments).map(Appointment::getId)
                .collect(Collectors.toSet());
    }

    private static Set<Long> idsOf(Page<Appointment> page) {
        return page.getContent().stream().map(Appointment::getId)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("0912" + nationalId.substring(4));
        user.setPasswordChangedAt(DAY);
        entityManager.persist(user);
        return user;
    }

    private Appointment appointment(User owner, Doctor ownerDoctor, Instant startAt,
                                    AppointmentStatus status) {
        AvailabilitySlot slot = new AvailabilitySlot(ownerDoctor, startAt,
                startAt.plusSeconds(1800), SlotSessionType.VIRTUAL);
        slot.setMeetingUrl("https://meet.jit.si/hamyar-" + startAt.toEpochMilli());
        entityManager.persist(slot);
        Appointment appointment = new Appointment(owner, ownerDoctor, slot, startAt,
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
