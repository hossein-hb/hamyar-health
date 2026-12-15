package ir.ArkByte.hamyar.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketMessage;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.repository.TicketMessageRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketRepository;
import ir.ArkByte.hamyar.user.domain.Role;
import ir.ArkByte.hamyar.user.domain.RoleName;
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
    private User support;

    @BeforeEach
    void seed() {
        Role patientRole = new Role((short) 1, RoleName.PATIENT);
        Role supportRole = new Role((short) 5, RoleName.SUPPORT);
        entityManager.persist(patientRole);
        entityManager.persist(supportRole);
        patient = user("ticket-patient@example.com", "0012345601", patientRole);
        support = user("ticket-support@example.com", "0012345602", supportRole);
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
        messages.saveAndFlush(new TicketMessage(ticket, support, "پاسخ پشتیبان"));

        var thread = messages.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());
        assertEquals(2, thread.size());
        assertEquals("پیام اول", thread.get(0).getMessage());
        assertEquals("پاسخ پشتیبان", thread.get(1).getMessage());
    }

    @Test
    @DisplayName("support filters tickets by status and category")
    void filtersByStatusAndCategory() {
        Ticket open = new Ticket(patient, TicketCategory.WALLET_TRANSACTION,
                "تراکنش", "واریز ناموفق", TicketIssueType.FAILED_DEPOSIT);
        tickets.saveAndFlush(open);
        Ticket review = new Ticket(patient, TicketCategory.APPOINTMENT_SESSION,
                "جلسه", "دکتر حاضر نشد", TicketIssueType.DOCTOR_NO_SHOW);
        review.setStatus(TicketStatus.IN_REVIEW);
        review.setAssignedTo(support);
        tickets.saveAndFlush(review);

        var byStatus = tickets.findByStatusAndCategoryOrderByCreatedAtDesc(
                TicketStatus.IN_REVIEW, TicketCategory.APPOINTMENT_SESSION,
                org.springframework.data.domain.PageRequest.of(0, 10));
        assertEquals(1, byStatus.getTotalElements());
        assertEquals(review.getId(), byStatus.getContent().get(0).getId());

        var assigned = tickets.findByAssignedToIdOrderByCreatedAtDesc(
                support.getId(), org.springframework.data.domain.PageRequest.of(0, 10));
        assertEquals(1, assigned.getTotalElements());
        assertEquals(review.getId(), assigned.getContent().get(0).getId());
    }

    private User user(String email, String nationalId, Role role) {
        User user = new User(email, "$2a$10$hash", "کاربر تست", nationalId, role);
        user.setPasswordChangedAt(Instant.now());
        entityManager.persist(user);
        return user;
    }
}
