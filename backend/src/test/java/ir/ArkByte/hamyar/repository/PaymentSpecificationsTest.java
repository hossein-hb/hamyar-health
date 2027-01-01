package ir.ArkByte.hamyar.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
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
import ir.ArkByte.hamyar.doctor.domain.AvailabilitySlot;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.SlotSessionType;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentSpecifications;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.EntityManager;

/** Administrator transaction predicates against a real database. */
@DataJpaTest
class PaymentSpecificationsTest {

    private static final Instant DAY = Instant.parse("2027-01-10T09:00:00Z");

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PaymentRepository paymentRepository;

    private Payment appointmentApproved;
    private Payment walletPending;
    private Payment appointmentRejected;
    private Long patientOneId;
    private Long patientTwoId;
    private Long doctorOneId;
    private Long doctorTwoId;
    private Long appointmentOneId;
    private Long appointmentTwoId;

    @BeforeEach
    void seed() {
        Role role = entityManager.find(Role.class, (short) 1);
        if (role == null) {
            role = new Role((short) 1, RoleName.PATIENT);
            entityManager.persist(role);
        }
        User patientOne = user("tx-patient-one@example.com", "0000000201", "سارا محمدی", role);
        User patientTwo = user("tx-patient-two@example.com", "0000000202", "علی رضایی", role);
        Specialty specialty = new Specialty("قلب");
        entityManager.persist(specialty);
        Doctor doctorOne = new Doctor(
                user("tx-doctor-one@example.com", "0000000203", "دکتر مریم احمدی", role),
                specialty, "LIC-TX-1");
        entityManager.persist(doctorOne);
        Doctor doctorTwo = new Doctor(
                user("tx-doctor-two@example.com", "0000000204", "دکتر رضا کریمی", role),
                specialty, "LIC-TX-2");
        entityManager.persist(doctorTwo);
        Appointment appointmentOne = appointment(patientOne, doctorOne, DAY);
        Appointment appointmentTwo = appointment(patientOne, doctorTwo, DAY.plusSeconds(86400));

        appointmentApproved = appointmentPayment(patientOne, doctorOne, appointmentOne,
                "400000.00", "ویزیت قلب", "AUTH-1", "REF-ALPHA-100");
        appointmentApproved.approve(null, "REF-ALPHA-100", DAY);
        entityManager.persist(appointmentApproved);

        walletPending = walletPayment(patientTwo, "250000.00", "شارژ کیف پول", "AUTH-2",
                "REF-BETA-200");
        entityManager.persist(walletPending);

        appointmentRejected = appointmentPayment(patientOne, doctorTwo, appointmentTwo,
                "500000.00", "ویزیت پوست", "AUTH-3", "REF-GAMMA-300");
        appointmentRejected.reject("rejected");
        entityManager.persist(appointmentRejected);

        entityManager.flush();
        patientOneId = patientOne.getId();
        patientTwoId = patientTwo.getId();
        doctorOneId = doctorOne.getId();
        doctorTwoId = doctorTwo.getId();
        appointmentOneId = appointmentOne.getId();
        appointmentTwoId = appointmentTwo.getId();
        updateCreatedAt(appointmentApproved.getId(), DAY);
        updateCreatedAt(walletPending.getId(), DAY.plusSeconds(86400));
        updateCreatedAt(appointmentRejected.getId(), DAY.plusSeconds(2 * 86400));
        entityManager.clear();
    }

    @Test
    @DisplayName("all filters null returns every transaction")
    void allNullReturnsEveryTransaction() {
        Page<Payment> page = list(null, null, null, null, null, null, null, null);

        assertEquals(3, page.getTotalElements());
    }

    @Test
    @DisplayName("purpose and status filters keep matching transactions")
    void purposeAndStatusFilters() {
        assertEquals(Set.of(appointmentApproved.getId(), appointmentRejected.getId()),
                idsOf(list(PaymentPurpose.APPOINTMENT, null, null, null, null, null, null, null)));
        assertEquals(Set.of(walletPending.getId()),
                idsOf(list(PaymentPurpose.WALLET_TOP_UP, null, null, null, null, null, null, null)));

        assertEquals(Set.of(appointmentApproved.getId()),
                idsOf(list(null, PaymentStatus.APPROVED, null, null, null, null, null, null)));
        assertEquals(Set.of(walletPending.getId()),
                idsOf(list(null, PaymentStatus.PENDING, null, null, null, null, null, null)));
        assertEquals(Set.of(appointmentRejected.getId()),
                idsOf(list(null, PaymentStatus.REJECTED, null, null, null, null, null, null)));
    }

    @Test
    @DisplayName("from and to bound createdAt, from inclusive and to exclusive")
    void dateWindowIsFromInclusiveToExclusive() {
        assertEquals(Set.of(appointmentApproved.getId()),
                idsOf(list(null, null, DAY, DAY.plusSeconds(86400), null, null, null, null)));
        assertEquals(Set.of(),
                idsOf(list(null, null, null, DAY, null, null, null, null)));
        assertEquals(Set.of(walletPending.getId()),
                idsOf(list(null, null, DAY.plusSeconds(86400),
                        DAY.plusSeconds(2 * 86400), null, null, null, null)));
    }

    @Test
    @DisplayName("user, doctor and appointment filters narrow to their related transactions")
    void relationFilters() {
        assertEquals(Set.of(appointmentApproved.getId(), appointmentRejected.getId()),
                idsOf(list(null, null, null, null, patientOneId, null, null, null)));
        assertEquals(Set.of(walletPending.getId()),
                idsOf(list(null, null, null, null, patientTwoId, null, null, null)));

        assertEquals(Set.of(appointmentApproved.getId()),
                idsOf(list(null, null, null, null, null, doctorOneId, null, null)));
        assertEquals(Set.of(appointmentRejected.getId()),
                idsOf(list(null, null, null, null, null, doctorTwoId, null, null)));
        assertEquals(Set.of(appointmentRejected.getId()),
                idsOf(list(null, null, null, null, null, null, appointmentTwoId, null)));
    }

    @Test
    @DisplayName("search matches reference, description, user/doctor name, email and numeric ids")
    void searchMatchesSupportedFields() {
        assertEquals(Set.of(appointmentApproved.getId()),
                idsOf(list(null, null, null, null, null, null, null, "alpha")));
        assertEquals(Set.of(appointmentApproved.getId()),
                idsOf(list(null, null, null, null, null, null, null, "قلب")));
        assertEquals(Set.of(appointmentApproved.getId(), appointmentRejected.getId()),
                idsOf(list(null, null, null, null, null, null, null, "سارا")));
        assertEquals(Set.of(appointmentApproved.getId()),
                idsOf(list(null, null, null, null, null, null, null, "مریم")));
        assertEquals(Set.of(walletPending.getId()),
                idsOf(list(null, null, null, null, null, null, null,
                        "tx-patient-two@example.com")));
        assertEquals(Set.of(walletPending.getId()),
                idsOf(list(null, null, null, null, null, null, null,
                        String.valueOf(walletPending.getId()))));
        assertTrue(idsOf(list(null, null, null, null, null, null, null,
                        String.valueOf(appointmentTwoId))).contains(appointmentRejected.getId()));
    }

    @Test
    @DisplayName("filters combine and paginate with a stable total")
    void combinedFiltersAndPagination() {
        Page<Payment> first = paymentRepository.findAll(
                PaymentSpecifications.forAdmin(PaymentPurpose.APPOINTMENT, null, DAY,
                        DAY.plusSeconds(3 * 86400), patientOneId, null, null, null),
                PageRequest.of(0, 1, Sort.by(Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id"))));
        Page<Payment> second = paymentRepository.findAll(
                PaymentSpecifications.forAdmin(PaymentPurpose.APPOINTMENT, null, DAY,
                        DAY.plusSeconds(3 * 86400), patientOneId, null, null, null),
                PageRequest.of(1, 1, Sort.by(Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id"))));

        assertEquals(2, first.getTotalElements());
        assertEquals(2, first.getTotalPages());
        assertEquals(appointmentRejected.getId(), first.getContent().getFirst().getId());
        assertEquals(appointmentApproved.getId(), second.getContent().getFirst().getId());
        assertEquals(0, list(PaymentPurpose.APPOINTMENT, PaymentStatus.APPROVED, DAY,
                DAY.plusSeconds(3 * 86400), patientTwoId, doctorOneId, appointmentTwoId,
                "alpha").getTotalElements());
    }

    private Page<Payment> list(PaymentPurpose purpose, PaymentStatus status, Instant from,
                               Instant to, Long userId, Long doctorId, Long appointmentId,
                               String q) {
        return paymentRepository.findAll(
                PaymentSpecifications.forAdmin(purpose, status, from, to, userId, doctorId,
                        appointmentId, q),
                PageRequest.of(0, 20));
    }

    private static Set<Long> idsOf(Page<Payment> page) {
        return page.getContent().stream().map(Payment::getId)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private User user(String email, String nationalId, String fullName, Role role) {
        User user = new User(email, "$2a$10$hash", fullName, nationalId, role);
        user.setPhone("0912" + nationalId.substring(4));
        user.setPasswordChangedAt(DAY);
        entityManager.persist(user);
        return user;
    }

    private Appointment appointment(User patient, Doctor doctor, Instant startAt) {
        AvailabilitySlot slot = new AvailabilitySlot(doctor, startAt,
                startAt.plusSeconds(1800), SlotSessionType.VIRTUAL);
        slot.setMeetingUrl("https://meet.jit.si/hamyar-tx-" + startAt.toEpochMilli());
        entityManager.persist(slot);
        Appointment appointment = new Appointment(patient, doctor, slot, startAt,
                startAt.plusSeconds(1800), ConsultationType.VIRTUAL);
        appointment.setStatus(AppointmentStatus.CONFIRMED);
        entityManager.persist(appointment);
        return appointment;
    }

    private Payment appointmentPayment(User patient, Doctor doctor, Appointment appointment,
                                       String amount, String description, String authority,
                                       String reference) {
        Payment payment = new Payment(patient, new BigDecimal(amount), description, "MOCK",
                appointment, doctor, null, null, null, null);
        payment.applyGatewayInit(authority, reference, "http://localhost/callback");
        return payment;
    }

    private Payment walletPayment(User patient, String amount, String description,
                                  String authority, String reference) {
        Payment payment = new Payment(patient, new BigDecimal(amount), description, "MOCK");
        payment.applyGatewayInit(authority, reference, "http://localhost/callback");
        return payment;
    }

    private void updateCreatedAt(Long paymentId, Instant createdAt) {
        entityManager.createQuery(
                        "update Payment p set p.createdAt = :createdAt where p.id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", paymentId)
                .executeUpdate();
    }
}
