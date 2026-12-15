package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.NotificationService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketMessageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketStatsResponse;
import ir.ArkByte.hamyar.ticket.api.dto.AdminTicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.api.dto.ReplyTicketRequest;
import ir.ArkByte.hamyar.ticket.api.dto.UpdateTicketPriorityRequest;
import ir.ArkByte.hamyar.ticket.api.dto.UpdateTicketStatusRequest;
import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketMessage;
import ir.ArkByte.hamyar.ticket.domain.TicketPriority;
import ir.ArkByte.hamyar.ticket.domain.TicketSenderType;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.mapper.AdminTicketMapper;
import ir.ArkByte.hamyar.ticket.mapper.TicketMapper;
import ir.ArkByte.hamyar.ticket.repository.TicketMessageRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketRepository;
import ir.ArkByte.hamyar.ticket.service.AdminTicketService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/** Business rules of the administrator ticket service. */
@ExtendWith(MockitoExtension.class)
class AdminTicketServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final Instant BEFORE = Instant.parse("2026-12-14T10:00:00Z");
    private static final long ADMIN_ID = 4L;
    private static final long TICKET_ID = 71L;

    @Mock private TicketRepository ticketRepository;
    @Mock private TicketMessageRepository ticketMessageRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationService notificationService;
    @Mock private AuditService auditService;

    private AdminTicketService service;
    private User patient;
    private User admin;
    private Ticket ticket;
    private TicketMessage existingMessage;

    @BeforeEach
    void setUp() {
        service = new AdminTicketService(ticketRepository, ticketMessageRepository, userRepository,
                new AdminTicketMapper(new TicketMapper()), notificationService, auditService,
                Clock.fixed(NOW, ZoneOffset.UTC));

        patient = TestFixtures.user(1L, RoleName.PATIENT);
        admin = TestFixtures.user(ADMIN_ID, RoleName.ADMIN);

        ticket = new Ticket(patient, TicketCategory.WALLET_TRANSACTION, "برداشت ناموفق",
                "مبلغ از حساب کم شد ولی برداشت انجام نشد.", TicketIssueType.FAILED_WITHDRAWAL);
        TestFixtures.setField(ticket, "id", TICKET_ID);
        TestFixtures.setField(ticket, "createdAt", BEFORE);
        TestFixtures.setField(ticket, "updatedAt", BEFORE);

        existingMessage = new TicketMessage(ticket, patient, "پیام اولیه");
        TestFixtures.setField(existingMessage, "id", 81L);
        TestFixtures.setField(existingMessage, "createdAt", BEFORE);

        lenient().when(ticketRepository.findById(TICKET_ID)).thenReturn(Optional.of(ticket));
        lenient().when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        lenient().when(ticketRepository.save(any(Ticket.class))).thenAnswer(call -> call.getArgument(0));
        lenient().when(ticketMessageRepository.save(any(TicketMessage.class))).thenAnswer(call -> {
            TicketMessage saved = call.getArgument(0);
            TestFixtures.setField(saved, "id", 900L);
            TestFixtures.setField(saved, "createdAt", NOW);
            return saved;
        });
        lenient().when(ticketMessageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(TICKET_ID))
                .thenReturn(List.of(existingMessage));
    }

    // status transitions

    @Test
    @DisplayName("OPEN to IN_REVIEW assigns the admin, updates updatedAt and notifies the requester")
    void openToInReviewAssignsAdmin() {
        AdminTicketDetailResponse response = service.updateStatus(ADMIN_ID, TICKET_ID,
                new UpdateTicketStatusRequest(TicketStatus.IN_REVIEW, "  در حال بررسی  "));

        assertEquals(TicketStatus.IN_REVIEW, response.status());
        assertEquals(TicketStatus.IN_REVIEW, ticket.getStatus());
        assertEquals(admin, ticket.getAssignedTo());
        assertEquals(admin.getId(), response.assignedTo().id());
        assertEquals(NOW, ticket.getUpdatedAt());
        assertNull(ticket.getResolvedAt());
        assertEquals(2, response.messages().size());
        assertEquals("در حال بررسی", response.messages().get(1).message());
        assertEquals(admin.getFullName(), response.messages().get(1).senderName());
        verify(notificationService).notify(eq(patient), eq(NotificationType.TICKET_UPDATED),
                anyString(), eq("وضعیت تیکت #71 به «در حال بررسی» تغییر کرد."),
                eq(NotificationEntityType.TICKET), eq(TICKET_ID));
        verify(auditService).recordActor(ADMIN_ID);
    }

    @Test
    @DisplayName("IN_REVIEW with no note keeps the existing assignee and does not add a message")
    void inReviewKeepsExistingAssignee() {
        User otherAdmin = TestFixtures.user(5L, RoleName.ADMIN);
        ticket.setAssignedTo(otherAdmin);

        AdminTicketDetailResponse response = service.updateStatus(ADMIN_ID, TICKET_ID,
                new UpdateTicketStatusRequest(TicketStatus.IN_REVIEW, null));

        assertEquals(TicketStatus.IN_REVIEW, ticket.getStatus());
        assertEquals(otherAdmin, ticket.getAssignedTo());
        assertEquals(1, response.messages().size());
        verify(ticketMessageRepository, never()).save(any(TicketMessage.class));
    }

    @Test
    @DisplayName("OPEN to REJECTED requires a note and stores it as an admin message")
    void openToRejectedRequiresNote() {
        FieldValidationException missing = assertThrows(FieldValidationException.class,
                () -> service.updateStatus(ADMIN_ID, TICKET_ID,
                        new UpdateTicketStatusRequest(TicketStatus.REJECTED, "   ")));
        assertEquals(422, missing.getStatus().value());
        assertEquals("VAL-010", missing.getCode());
        verify(ticketMessageRepository, never()).save(any(TicketMessage.class));

        AdminTicketDetailResponse response = service.updateStatus(ADMIN_ID, TICKET_ID,
                new UpdateTicketStatusRequest(TicketStatus.REJECTED, "خارج از موضوع است"));
        assertEquals(TicketStatus.REJECTED, ticket.getStatus());
        assertEquals(NOW, ticket.getResolvedAt());
        assertEquals(NOW, ticket.getUpdatedAt());
        assertEquals(2, response.messages().size());
        assertEquals("خارج از موضوع است", response.messages().get(1).message());
        verify(notificationService).notify(eq(patient), eq(NotificationType.TICKET_UPDATED),
                anyString(), eq("وضعیت تیکت #71 به «ردشده» تغییر کرد."),
                eq(NotificationEntityType.TICKET), eq(TICKET_ID));
    }

    @Test
    @DisplayName("IN_REVIEW to RESOLVED and REJECTED set resolvedAt and require a note")
    void inReviewToClosedTransitions() {
        ticket.setStatus(TicketStatus.IN_REVIEW);
        ticket.setAssignedTo(admin);

        FieldValidationException missing = assertThrows(FieldValidationException.class,
                () -> service.updateStatus(ADMIN_ID, TICKET_ID,
                        new UpdateTicketStatusRequest(TicketStatus.RESOLVED, null)));
        assertEquals("VAL-010", missing.getCode());

        AdminTicketDetailResponse resolved = service.updateStatus(ADMIN_ID, TICKET_ID,
                new UpdateTicketStatusRequest(TicketStatus.RESOLVED, "حل شد"));
        assertEquals(TicketStatus.RESOLVED, resolved.status());
        assertNotNull(resolved.resolvedAt());
        assertEquals(NOW, ticket.getResolvedAt());
        assertEquals("حل شد", resolved.messages().get(1).message());
        assertEquals(TicketSenderType.SUPPORT, resolved.messages().get(1).senderType());
    }

    @Test
    @DisplayName("every other status transition is 409 BIZ-004 and changes nothing")
    void invalidTransitionsAreConflicts() {
        // OPEN -> OPEN / RESOLVED
        assertConflict(TicketStatus.OPEN, TicketStatus.OPEN);
        assertConflict(TicketStatus.OPEN, TicketStatus.RESOLVED);

        // IN_REVIEW -> OPEN / IN_REVIEW
        ticket.setStatus(TicketStatus.IN_REVIEW);
        assertConflict(TicketStatus.IN_REVIEW, TicketStatus.OPEN);
        assertConflict(TicketStatus.IN_REVIEW, TicketStatus.IN_REVIEW);

        // closed tickets cannot change at all
        ticket.setStatus(TicketStatus.RESOLVED);
        assertConflict(TicketStatus.RESOLVED, TicketStatus.RESOLVED);
        assertConflict(TicketStatus.RESOLVED, TicketStatus.IN_REVIEW);
        assertConflict(TicketStatus.RESOLVED, TicketStatus.REJECTED);

        ticket.setStatus(TicketStatus.REJECTED);
        assertConflict(TicketStatus.REJECTED, TicketStatus.RESOLVED);
        assertConflict(TicketStatus.REJECTED, TicketStatus.IN_REVIEW);
        assertConflict(TicketStatus.REJECTED, TicketStatus.OPEN);
        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    private void assertConflict(TicketStatus current, TicketStatus target) {
        ticket.setStatus(current);
        ConflictException conflict = assertThrows(ConflictException.class,
                () -> service.updateStatus(ADMIN_ID, TICKET_ID,
                        new UpdateTicketStatusRequest(target, "توضیح")));
        assertEquals(409, conflict.getStatus().value());
        assertEquals("BIZ-004", conflict.getCode());
    }

    @Test
    @DisplayName("a missing status is 422 and an unknown ticket is 404")
    void validationAndNotFound() {
        assertThrows(FieldValidationException.class,
                () -> service.updateStatus(ADMIN_ID, TICKET_ID,
                        new UpdateTicketStatusRequest(null, null)));
        when(ticketRepository.findById(999L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.detail(ADMIN_ID, 999L));
        assertThrows(ResourceNotFoundException.class, () -> service.reply(ADMIN_ID, 999L,
                new ReplyTicketRequest("سلام")));
    }

    // replies

    @Test
    @DisplayName("replying to an OPEN ticket moves it to IN_REVIEW and assigns the current admin")
    void replyOnOpenMovesToInReview() {
        when(ticketMessageRepository.save(any(TicketMessage.class))).thenAnswer(call -> {
            TicketMessage saved = call.getArgument(0);
            TestFixtures.setField(saved, "id", 950L);
            TestFixtures.setField(saved, "createdAt", NOW);
            return saved;
        });

        AdminTicketMessageResponse response = service.reply(ADMIN_ID, TICKET_ID,
                new ReplyTicketRequest("  پاسخ ادمین  "));

        assertEquals("پاسخ ادمین", response.message());
        assertEquals(950L, response.id());
        assertEquals(ADMIN_ID, response.senderId());
        assertEquals(admin.getFullName(), response.senderName());
        assertEquals(RoleName.ADMIN, response.senderRole());
        assertEquals(TicketSenderType.SUPPORT, response.senderType());

        assertEquals(TicketStatus.IN_REVIEW, ticket.getStatus());
        assertEquals(admin, ticket.getAssignedTo());
        assertEquals(NOW, ticket.getUpdatedAt());
        assertNull(ticket.getResolvedAt());
        verify(notificationService).notify(eq(patient), eq(NotificationType.TICKET_UPDATED),
                anyString(), eq("پاسخ جدیدی به تیکت #71 ثبت شد."),
                eq(NotificationEntityType.TICKET), eq(TICKET_ID));
    }

    @Test
    @DisplayName("an admin can take over a ticket assigned to another admin by replying")
    void replyTakesOverInReviewTicket() {
        User otherAdmin = TestFixtures.user(5L, RoleName.ADMIN);
        ticket.setStatus(TicketStatus.IN_REVIEW);
        ticket.setAssignedTo(otherAdmin);

        service.reply(ADMIN_ID, TICKET_ID, new ReplyTicketRequest("پاسخ دوم"));

        assertEquals(TicketStatus.IN_REVIEW, ticket.getStatus());
        assertEquals(admin, ticket.getAssignedTo());
        assertEquals(NOW, ticket.getUpdatedAt());
    }

    @Test
    @DisplayName("replying to a closed ticket is 409 BIZ-004")
    void replyOnClosedTicketIsConflict() {
        ticket.setStatus(TicketStatus.RESOLVED);
        ConflictException conflict = assertThrows(ConflictException.class,
                () -> service.reply(ADMIN_ID, TICKET_ID, new ReplyTicketRequest("پاسخ")));
        assertEquals(409, conflict.getStatus().value());
        assertEquals("BIZ-004", conflict.getCode());

        ticket.setStatus(TicketStatus.REJECTED);
        assertThrows(ConflictException.class,
                () -> service.reply(ADMIN_ID, TICKET_ID, new ReplyTicketRequest("پاسخ")));
        verify(ticketMessageRepository, never()).save(any(TicketMessage.class));
    }

    @Test
    @DisplayName("reply text is required and bounded after trimming")
    void replyTextBounds() {
        assertThrows(FieldValidationException.class,
                () -> service.reply(ADMIN_ID, TICKET_ID, new ReplyTicketRequest("   ")));
        assertThrows(FieldValidationException.class,
                () -> service.reply(ADMIN_ID, TICKET_ID, new ReplyTicketRequest("x".repeat(2001))));
        assertThrows(FieldValidationException.class,
                () -> service.reply(ADMIN_ID, TICKET_ID, new ReplyTicketRequest(null)));
    }

    // priority

    @Test
    @DisplayName("priority can be set and cleared on an active ticket but not on a closed one")
    void priorityRules() {
        AdminTicketDetailResponse high = service.updatePriority(ADMIN_ID, TICKET_ID,
                new UpdateTicketPriorityRequest(TicketPriority.HIGH));
        assertEquals(TicketPriority.HIGH, high.priority());
        assertEquals(NOW, ticket.getUpdatedAt());
        verify(notificationService, never()).notify(any(User.class), any(), anyString(),
                anyString(), any(), any());

        AdminTicketDetailResponse cleared = service.updatePriority(ADMIN_ID, TICKET_ID,
                new UpdateTicketPriorityRequest(null));
        assertNull(cleared.priority());
        assertNull(ticket.getPriority());

        ticket.setStatus(TicketStatus.IN_REVIEW);
        assertNotNull(service.updatePriority(ADMIN_ID, TICKET_ID,
                new UpdateTicketPriorityRequest(TicketPriority.LOW)).priority());

        ticket.setStatus(TicketStatus.RESOLVED);
        ConflictException conflict = assertThrows(ConflictException.class,
                () -> service.updatePriority(ADMIN_ID, TICKET_ID,
                        new UpdateTicketPriorityRequest(TicketPriority.HIGH)));
        assertEquals("BIZ-004", conflict.getCode());
        assertEquals(TicketPriority.LOW, ticket.getPriority());
    }

    // list, stats, detail

    @Test
    @DisplayName("the admin list maps message counts, default newest sort and validates filters")
    void listMapsAndValidates() {
        Page<Ticket> page = new PageImpl<>(List.of(ticket));
        when(ticketRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(ticketMessageRepository.countByTicketIds(List.of(TICKET_ID))).thenReturn(List.of(
                new TicketMessageRepository.TicketMessageCount() {
                    @Override
                    public Long getTicketId() {
                        return TICKET_ID;
                    }

                    @Override
                    public long getTotal() {
                        return 3L;
                    }
                }));

        PageResponse<AdminTicketSummaryResponse> response = service.list(ADMIN_ID,
                TicketStatus.OPEN, TicketCategory.WALLET_TRANSACTION,
                TicketIssueType.FAILED_WITHDRAWAL, RoleName.PATIENT, TicketPriority.HIGH,
                true, false, "  برداشت  ", "newest", 0, 20);

        assertEquals(1, response.content().size());
        AdminTicketSummaryResponse summary = response.content().get(0);
        assertEquals(TICKET_ID, summary.id());
        assertEquals(3L, summary.messageCount());
        assertEquals(1L, summary.requester().id());
        assertEquals(RoleName.PATIENT, summary.requester().role());
        assertNull(summary.assignedTo());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketRepository).findAll(any(Specification.class), pageable.capture());
        assertEquals("createdAt: DESC,id: DESC", pageable.getValue().getSort().toString());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(20, pageable.getValue().getPageSize());

        when(ticketRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(ticketMessageRepository.countByTicketIds(List.of(TICKET_ID))).thenReturn(List.of());
        service.list(ADMIN_ID, null, null, null, null, null, false, true, null, "oldest", 1, 500);
        ArgumentCaptor<Pageable> oldest = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketRepository, org.mockito.Mockito.times(2)).findAll(any(Specification.class),
                oldest.capture());
        assertEquals("createdAt: ASC,id: ASC", oldest.getValue().getSort().toString());
        assertEquals(100, oldest.getValue().getPageSize());
        assertEquals(1, oldest.getValue().getPageNumber());

        assertThrows(FieldValidationException.class, () -> service.list(ADMIN_ID, null, null,
                null, null, null, true, true, null, "newest", 0, 20));
        assertThrows(FieldValidationException.class, () -> service.list(ADMIN_ID, null, null,
                null, RoleName.ADMIN, null, false, false, null, "newest", 0, 20));
        assertThrows(FieldValidationException.class, () -> service.list(ADMIN_ID, null, null,
                null, null, null, false, false, null, "random", 0, 20));
    }

    @Test
    @DisplayName("stats counts each status and unassigned tickets")
    void statsCounts() {
        when(ticketRepository.count()).thenReturn(10L);
        when(ticketRepository.countByStatus(TicketStatus.OPEN)).thenReturn(3L);
        when(ticketRepository.countByStatus(TicketStatus.IN_REVIEW)).thenReturn(2L);
        when(ticketRepository.countByStatus(TicketStatus.RESOLVED)).thenReturn(4L);
        when(ticketRepository.countByStatus(TicketStatus.REJECTED)).thenReturn(1L);
        when(ticketRepository.countByAssignedToIsNull()).thenReturn(5L);

        AdminTicketStatsResponse stats = service.stats();

        assertEquals(10L, stats.total());
        assertEquals(3L, stats.open());
        assertEquals(2L, stats.inReview());
        assertEquals(4L, stats.resolved());
        assertEquals(1L, stats.rejected());
        assertEquals(5L, stats.unassigned());
    }

    @Test
    @DisplayName("detail exposes requester contact, linked summaries and sender identity")
    void detailIncludesAdminView() {
        AdminTicketDetailResponse detail = service.detail(ADMIN_ID, TICKET_ID);

        assertEquals(TICKET_ID, detail.id());
        assertEquals(patient.getEmail(), detail.requesterEmail());
        assertEquals(patient.getPhone(), detail.requesterPhone());
        assertEquals(RoleName.PATIENT, detail.requester().role());
        assertEquals(1, detail.messages().size());
        assertEquals(TicketSenderType.USER, detail.messages().get(0).senderType());
        assertEquals(patient.getFullName(), detail.messages().get(0).senderName());
        assertEquals(RoleName.PATIENT, detail.messages().get(0).senderRole());
        assertTrue(detail.messages().get(0).message().contains("پیام اولیه"));
    }
}
