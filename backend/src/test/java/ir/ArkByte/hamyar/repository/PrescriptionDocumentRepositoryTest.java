package ir.ArkByte.hamyar.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.AppointmentStatus;
import ir.ArkByte.hamyar.appointment.domain.ConsultationType;
import ir.ArkByte.hamyar.appointment.domain.PrescriptionDocument;
import ir.ArkByte.hamyar.appointment.repository.PrescriptionDocumentRepository;
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.EntityManager;

/** Ownership query and ordering of prescription documents against a real database. */
@DataJpaTest
class PrescriptionDocumentRepositoryTest {

    private static final Instant START = Instant.parse("2035-06-01T10:00:00Z");

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PrescriptionDocumentRepository documents;

    private PrescriptionDocument document;
    private User patient;
    private User otherPatient;
    private User doctorUser;
    private User otherDoctorUser;
    private User admin;

    @BeforeEach
    void seed() {
        Role patientRole = new Role((short) 1, RoleName.PATIENT);
        Role doctorRole = new Role((short) 2, RoleName.DOCTOR);
        Role adminRole = new Role((short) 3, RoleName.ADMIN);
        entityManager.persist(patientRole);
        entityManager.persist(doctorRole);
        entityManager.persist(adminRole);

        patient = user("presc-patient@example.com", "0012345621", "بیمار اول", patientRole);
        otherPatient = user("presc-other-patient@example.com", "0012345622", "بیمار دوم",
                patientRole);
        doctorUser = user("presc-doctor@example.com", "0012345623", "دکتر اول", doctorRole);
        otherDoctorUser = user("presc-other-doctor@example.com", "0012345624", "دکتر دوم",
                doctorRole);
        admin = user("presc-admin@example.com", "0012345625", "مدیر", adminRole);

        Specialty specialty = new Specialty("Cardiology");
        entityManager.persist(specialty);
        Doctor doctor = new Doctor(doctorUser, specialty, "LIC-HM09-1");
        Doctor otherDoctor = new Doctor(otherDoctorUser, specialty, "LIC-HM09-2");
        entityManager.persist(doctor);
        entityManager.persist(otherDoctor);

        Appointment appointment = appointment(patient, doctor, 1L);
        Appointment foreignAppointment = appointment(otherPatient, otherDoctor, 2L);

        document = new PrescriptionDocument(appointment, doctorUser, "first.pdf",
                "appointments/1/key-1", "application/pdf", 1024);
        entityManager.persist(document);
        entityManager.persist(new PrescriptionDocument(appointment, doctorUser, "second.png",
                "appointments/1/key-2", "image/png", 2048));
        entityManager.persist(new PrescriptionDocument(foreignAppointment, otherDoctorUser,
                "foreign.pdf", "appointments/2/key-1", "application/pdf", 1024));
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    @DisplayName("only the appointment's patient and assigned doctor can read a prescription document")
    void onlyAppointmentPartiesCanRead() {
        assertTrue(documents.findByIdForParty(document.getId(), patient.getId()).isPresent());
        assertTrue(documents.findByIdForParty(document.getId(), doctorUser.getId()).isPresent());
        assertTrue(documents.findByIdForParty(document.getId(), otherPatient.getId()).isEmpty());
        assertTrue(documents.findByIdForParty(document.getId(), otherDoctorUser.getId()).isEmpty());
        assertTrue(documents.findByIdForParty(document.getId(), admin.getId()).isEmpty());
    }

    @Test
    @DisplayName("appointment prescription list returns only that appointment in upload order")
    void listsOnlyOwnAppointmentDocumentsInOrder() {
        var list = documents.findByAppointmentIdOrderByUploadedAtAscIdAsc(
                document.getAppointment().getId());

        assertEquals(2, list.size());
        assertEquals("first.pdf", list.get(0).getFileName());
        assertEquals("second.png", list.get(1).getFileName());
        assertTrue(list.stream().allMatch(item ->
                item.getAppointment().getId().equals(document.getAppointment().getId())));
    }

    @Test
    @DisplayName("a second doctor's prescription document is invisible to the first doctor")
    void secondDoctorDocumentIsNotVisible() {
        var foreign = documents.findByAppointmentIdOrderByUploadedAtAscIdAsc(
                document.getAppointment().getId() + 1);
        assertEquals(1, foreign.size());
        assertTrue(documents.findByIdForParty(foreign.get(0).getId(), doctorUser.getId()).isEmpty());
        assertTrue(documents.findByIdForParty(foreign.get(0).getId(),
                otherDoctorUser.getId()).isPresent());
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("0912" + nationalId.substring(4));
        user.setPasswordChangedAt(START);
        entityManager.persist(user);
        return user;
    }

    private Appointment appointment(User patient, Doctor doctor, long slotId) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, START, START.plusSeconds(1800),
                SlotSessionType.VIRTUAL);
        slot.setMeetingUrl("https://meet.jit.si/hamyar-" + slotId);
        entityManager.persist(slot);
        Appointment appointment = new Appointment(patient, doctor, slot, slot.getStartAt(),
                slot.getEndAt(), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.COMPLETED);
        entityManager.persist(appointment);
        return appointment;
    }
}
