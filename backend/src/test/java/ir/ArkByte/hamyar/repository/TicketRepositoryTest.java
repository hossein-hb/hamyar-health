package ir.ArkByte.hamyar.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.doctor.domain.Specialty;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketMessage;
import ir.ArkByte.hamyar.ticket.domain.TicketPriority;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.repository.TicketMessageRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketSpecifications;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.User;
import jakarta.persistence.EntityManager;

/** Persistence behaviour of tickets and their message thread against a real database. */
@DataJpaTest
class TicketRepositoryTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TicketRepository tickets;

    @Autowired
    private TicketMessageRepository messages;

    private User patient;
    private User admin;

    @BeforeEach
    void seed() {
        Role patientRole = new Role((short) 1, RoleName.PATIENT);
        Role adminRole = new Role((short) 4, RoleName.ADMIN);
        entityManager.persist(patientRole);
        entityManager.persist(adminRole);
        patient = user("ticket-patient@example.com", "0012345601", patientRole);
        admin = user("ticket-admin@example.com", "0012345602", adminRole);
        entityManager.flush();
    }

    @Test
    @DisplayName("a new ticket starts OPEN and can be loaded by its owner")
    void savesTicketWithDefaultStatusAndOwnerQuery() {
        Ticket ticket = new Ticket(patient, TicketCategory.WALLET_TRANSACTION,
                "برداشت ناموفق", "مبلغ از حساب کم شد ولی برداشت انجام نشد.",
                TicketIssueType.FAILED_WITHDRAWAL);
        tickets.saveAndFlush(ticket);

        Ticket saved = tickets.findByIdAndUserId(ticket.getId(), patient.getId()).orElseThrow();
        assertEquals(TicketStatus.OPEN, saved.getStatus());
        assertEquals(TicketIssueType.FAILED_WITHDRAWAL, saved.getIssueType());
        assertTrue(tickets.findByUserIdOrderByCreatedAtDesc(patient.getId(),
                org.springframework.data.domain.PageRequest.of(0, 10)).getContent().contains(saved));
    }

    @Test
    @DisplayName("ticket messages keep their insertion order for a ticket")
    void listsMessagesInOrder() {
        Ticket ticket = new Ticket(patient, TicketCategory.OTHER,
                "مشکل دیگر", "توضیح مشکل", TicketIssueType.OTHER);
        tickets.saveAndFlush(ticket);
        messages.saveAndFlush(new TicketMessage(ticket, patient, "پیام اول"));
        messages.saveAndFlush(new TicketMessage(ticket, admin, "پاسخ پشتیبان"));

        var thread = messages.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());
        assertEquals(2, thread.size());
        assertEquals("پیام اول", thread.get(0).getMessage());
        assertEquals("پاسخ پشتیبان", thread.get(1).getMessage());
    }

    @Test
    @DisplayName("admin filters tickets by status and category")
    void filtersByStatusAndCategory() {
        Ticket open = new Ticket(patient, TicketCategory.WALLET_TRANSACTION,
                "تراکنش", "واریز ناموفق", TicketIssueType.FAILED_DEPOSIT);
        tickets.saveAndFlush(open);
        Ticket review = new Ticket(patient, TicketCategory.APPOINTMENT_SESSION,
                "جلسه", "دکتر حاضر نشد", TicketIssueType.DOCTOR_NO_SHOW);
        review.setStatus(TicketStatus.IN_REVIEW);
        review.setAssignedTo(admin);
        tickets.saveAndFlush(review);

        var byStatus = tickets.findByStatusAndCategoryOrderByCreatedAtDesc(
                TicketStatus.IN_REVIEW, TicketCategory.APPOINTMENT_SESSION,
                org.springframework.data.domain.PageRequest.of(0, 10));
        assertEquals(1, byStatus.getTotalElements());
        assertEquals(review.getId(), byStatus.getContent().get(0).getId());

        var assigned = tickets.findByAssignedToIdOrderByCreatedAtDesc(
                admin.getId(), org.springframework.data.domain.PageRequest.of(0, 10));
        assertEquals(1, assigned.getTotalElements());
        assertEquals(review.getId(), assigned.getContent().get(0).getId());
    }

    @Test
    @DisplayName("doctor-specific issue types are accepted by the schema")
    void savesDoctorIssueTypes() {
        Ticket ticket = new Ticket(patient, TicketCategory.WALLET_TRANSACTION,
                "درآمد جلسه", "درآمد جلسه به کیف پول من واریز نشد.",
                TicketIssueType.EARNINGS_NOT_CREDITED);
        tickets.saveAndFlush(ticket);

        assertEquals(TicketIssueType.EARNINGS_NOT_CREDITED,
                tickets.findById(ticket.getId()).orElseThrow().getIssueType());

        Ticket session = new Ticket(patient, TicketCategory.APPOINTMENT_SESSION,
                "مشکل فنی", "صدا در جلسه قطع و وصل می‌شد.",
                TicketIssueType.SESSION_TECHNICAL_ISSUE);
        tickets.saveAndFlush(session);
        assertEquals(TicketIssueType.SESSION_TECHNICAL_ISSUE,
                tickets.findById(session.getId()).orElseThrow().getIssueType());
    }

    @Test
    @DisplayName("a doctor ticket links an owned doctor financial transaction and blocks a duplicate")
    void linksDoctorFinancialTransaction() {
        Role doctorRole = new Role((short) 3, RoleName.DOCTOR);
        entityManager.persist(doctorRole);
        User doctorUser = user("ticket-doctor@example.com", "0012345603", doctorRole);
        Specialty specialty = new Specialty("Cardiology");
        entityManager.persist(specialty);
        Doctor doctor = new Doctor(doctorUser, specialty, "LIC-TICKET-01");
        entityManager.persist(doctor);
        DoctorFinancialAccount account = new DoctorFinancialAccount(doctor);
        entityManager.persist(account);
        DoctorFinancialTransaction financial = new DoctorFinancialTransaction(account, null, null,
                DoctorFinancialTransaction.Type.APPOINTMENT_EARNING, new BigDecimal("100000.00"),
                new BigDecimal("100000.00"), BigDecimal.ZERO, "PAYMENT", 99L);
        entityManager.persist(financial);

        Ticket ticket = new Ticket(doctorUser, TicketCategory.WALLET_TRANSACTION,
                "درآمد جلسه", "درآمد جلسه به کیف پول من واریز نشد.",
                TicketIssueType.EARNINGS_NOT_CREDITED);
        ticket.setDoctorFinancialTransaction(financial);
        tickets.saveAndFlush(ticket);

        Ticket saved = tickets.findByIdAndUserId(ticket.getId(), doctorUser.getId()).orElseThrow();
        assertTrue(saved.getDoctorFinancialTransaction().getId().equals(financial.getId()));
        assertTrue(tickets.existsByUserIdAndDoctorFinancialTransactionIdAndStatusIn(
                doctorUser.getId(), financial.getId(), List.of(TicketStatus.OPEN)));
        assertEquals(false, tickets.existsByUserIdAndDoctorFinancialTransactionIdAndStatusIn(
                doctorUser.getId(), financial.getId(), List.of(TicketStatus.IN_REVIEW)));
    }

    @Test
    @DisplayName("admin search filters by priority, requester role, unassigned, subject and id")
    void adminSearchFiltersAndSearchText() {
        Ticket open = new Ticket(patient, TicketCategory.OTHER, "مشکل پرداخت",
                "توضیح کامل مشکل پرداخت", TicketIssueType.OTHER);
        open.setPriority(TicketPriority.HIGH);
        tickets.saveAndFlush(open);

        Ticket review = new Ticket(patient, TicketCategory.WALLET_TRANSACTION,
                "برداشت ناموفق", "مبلغ از حساب کم شد ولی برداشت انجام نشد.",
                TicketIssueType.FAILED_WITHDRAWAL);
        review.setStatus(TicketStatus.IN_REVIEW);
        review.setAssignedTo(admin);
        tickets.saveAndFlush(review);

        var high = tickets.findAll(TicketSpecifications.adminSearch(null, false, null, null,
                null, RoleName.PATIENT, TicketPriority.HIGH, null));
        assertEquals(1, high.size());
        assertEquals(open.getId(), high.get(0).getId());

        var unassigned = tickets.findAll(TicketSpecifications.adminSearch(null, true, null, null,
                null, null, null, null));
        assertEquals(1, unassigned.size());
        assertEquals(open.getId(), unassigned.get(0).getId());

        var mine = tickets.findAll(TicketSpecifications.adminSearch(admin.getId(), false, null,
                null, null, null, null, null));
        assertEquals(1, mine.size());
        assertEquals(review.getId(), mine.get(0).getId());

        var bySubject = tickets.findAll(TicketSpecifications.adminSearch(null, false, null, null,
                null, null, null, "برداشت"));
        assertEquals(1, bySubject.size());
        assertEquals(review.getId(), bySubject.get(0).getId());

        var byId = tickets.findAll(TicketSpecifications.adminSearch(null, false, null, null,
                null, null, null, String.valueOf(open.getId())));
        assertEquals(1, byId.size());
        assertEquals(open.getId(), byId.get(0).getId());

        var adminRole = tickets.findAll(TicketSpecifications.adminSearch(null, false, null, null,
                null, RoleName.ADMIN, null, null));
        assertTrue(adminRole.isEmpty());
    }

    private User user(String email, String nationalId, Role role) {
        User user = new User(email, "$2a$10$hash", "کاربر تست", nationalId, role);
        user.setPasswordChangedAt(Instant.now());
        entityManager.persist(user);
        return user;
    }
}
