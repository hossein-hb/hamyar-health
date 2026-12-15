package ir.ArkByte.hamyar.ticket.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.audit.service.AuditService;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.notification.domain.NotificationEntityType;
import ir.ArkByte.hamyar.notification.domain.NotificationType;
import ir.ArkByte.hamyar.notification.service.NotificationService;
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
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.mapper.AdminTicketMapper;
import ir.ArkByte.hamyar.ticket.repository.TicketMessageRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketSpecifications;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;

/**
 * Administrator handling of support tickets.
 *
 * <p>Status transitions are strictly OPEN to IN_REVIEW or REJECTED and IN_REVIEW to RESOLVED or
 * REJECTED; every other transition (including a closed ticket or the current status) is 409
 * BIZ-004. Moving to IN_REVIEW assigns the current administrator when the ticket has no assignee.
 * Reaching RESOLVED or REJECTED sets {@code resolvedAt} and stores the mandatory note as an
 * administrator message in the same transaction. Replies are only allowed on OPEN or IN_REVIEW
 * tickets and always assign the current administrator, which lets another administrator take over
 * a ticket. No wallet or payment state is changed here.</p>
 */
@Service
@Transactional(readOnly = true)
public class AdminTicketService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_TEXT = 2000;

    private final TicketRepository ticketRepository;
    private final TicketMessageRepository ticketMessageRepository;
    private final UserRepository userRepository;
    private final AdminTicketMapper adminTicketMapper;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final Clock clock;

    public AdminTicketService(TicketRepository ticketRepository,
                              TicketMessageRepository ticketMessageRepository,
                              UserRepository userRepository,
                              AdminTicketMapper adminTicketMapper,
                              NotificationService notificationService,
                              AuditService auditService,
                              Clock clock) {
        this.ticketRepository = ticketRepository;
        this.ticketMessageRepository = ticketMessageRepository;
        this.userRepository = userRepository;
        this.adminTicketMapper = adminTicketMapper;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.clock = clock;
    }

    /** Paginated ticket list with optional filters; default order is newest first. */
    public PageResponse<AdminTicketSummaryResponse> list(Long adminId, TicketStatus status,
                                                         TicketCategory category,
                                                         TicketIssueType issueType,
                                                         RoleName userRole,
                                                         TicketPriority priority,
                                                         Boolean assignedToMe,
                                                         Boolean unassigned,
                                                         String q, String sort,
                                                         int page, int size) {
        boolean mine = Boolean.TRUE.equals(assignedToMe);
        boolean nobody = Boolean.TRUE.equals(unassigned);
        if (mine && nobody) {
            throw new FieldValidationException("assignedToMe",
                    "فیلتر assignedToMe و unassigned نمی‌توانند هم‌زمان فعال باشند");
        }
        if (userRole != null && userRole != RoleName.PATIENT && userRole != RoleName.DOCTOR) {
            throw new FieldValidationException("userRole", "نقش ثبت‌کننده فقط PATIENT یا DOCTOR است");
        }
        String order = sort == null || sort.isBlank() ? "newest" : sort.trim().toLowerCase(Locale.ROOT);
        Sort sorting;
        if ("newest".equals(order)) {
            sorting = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        } else if ("oldest".equals(order)) {
            sorting = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
        } else {
            throw new FieldValidationException("sort", "مرتب‌سازی فقط newest یا oldest است");
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize, sorting);
        Page<Ticket> tickets = ticketRepository.findAll(
                TicketSpecifications.adminSearch(mine ? adminId : null, nobody, status, category,
                        issueType, userRole, priority, q),
                pageable);
        Map<Long, Long> counts = messageCounts(tickets.getContent());
        return PageMapper.toPageResponse(tickets,
                ticket -> adminTicketMapper.toSummary(ticket, counts.getOrDefault(ticket.getId(), 0L)));
    }

    /** Counts of tickets per status plus tickets without an assignee. */
    public AdminTicketStatsResponse stats() {
        return new AdminTicketStatsResponse(
                ticketRepository.count(),
                ticketRepository.countByStatus(TicketStatus.OPEN),
                ticketRepository.countByStatus(TicketStatus.IN_REVIEW),
                ticketRepository.countByStatus(TicketStatus.RESOLVED),
                ticketRepository.countByStatus(TicketStatus.REJECTED),
                ticketRepository.countByAssignedToIsNull());
    }

    /** Full ticket detail for an administrator; an unknown id is 404 RES-001. */
    public AdminTicketDetailResponse detail(Long adminId, Long ticketId) {
        Ticket ticket = requireTicket(ticketId);
        List<TicketMessage> messages =
                ticketMessageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId);
        return adminTicketMapper.toDetail(ticket, messages);
    }

    /** Moves a ticket through an allowed transition, optionally records a note and notifies the user. */
    @Transactional
    public AdminTicketDetailResponse updateStatus(Long adminId, Long ticketId,
                                                   UpdateTicketStatusRequest request) {
        if (request == null || request.status() == null) {
            throw new FieldValidationException("status", "وضعیت جدید تیکت الزامی است");
        }
        TicketStatus target = request.status();
        String note = request.note() == null ? "" : request.note().trim();
        if (note.length() > MAX_TEXT) {
            throw new FieldValidationException("note", "توضیح تیکت حداکثر ۲۰۰۰ کاراکتر است");
        }

        Ticket ticket = requireTicket(ticketId);
        TicketStatus current = ticket.getStatus();
        if (!isAllowedTransition(current, target)) {
            throw ConflictException.invalidState(
                    "تغییر وضعیت از " + current + " به " + target + " مجاز نیست");
        }
        if ((target == TicketStatus.RESOLVED || target == TicketStatus.REJECTED) && note.isEmpty()) {
            throw new FieldValidationException("note", "ثبت توضیح برای این وضعیت الزامی است");
        }

        User admin = requireAdmin(adminId);
        Instant now = clock.instant();
        List<TicketMessage> messages = new ArrayList<>(
                ticketMessageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId));

        ticket.setStatus(target);
        if (target == TicketStatus.IN_REVIEW && ticket.getAssignedTo() == null) {
            ticket.setAssignedTo(admin);
        }
        if (target == TicketStatus.RESOLVED || target == TicketStatus.REJECTED) {
            ticket.setResolvedAt(now);
        }
        if (!note.isEmpty()) {
            TicketMessage savedMessage = ticketMessageRepository.save(
                    new TicketMessage(ticket, admin, note));
            messages.add(savedMessage);
        }
        ticket.setUpdatedAt(now);
        ticketRepository.save(ticket);
        auditService.recordActor(adminId);
        notificationService.notify(ticket.getUser(), NotificationType.TICKET_UPDATED,
                "به‌روزرسانی وضعیت تیکت",
                "وضعیت تیکت #" + ticketId + " به «" + statusLabel(target) + "» تغییر کرد.",
                NotificationEntityType.TICKET, ticketId);
        return adminTicketMapper.toDetail(ticket, messages);
    }

    /** Changes or clears the priority of an OPEN or IN_REVIEW ticket. */
    @Transactional
    public AdminTicketDetailResponse updatePriority(Long adminId, Long ticketId,
                                                    UpdateTicketPriorityRequest request) {
        Ticket ticket = requireTicket(ticketId);
        if (!isActive(ticket.getStatus())) {
            throw ConflictException.invalidState("تغییر اولویت تیکت بسته مجاز نیست");
        }
        ticket.setPriority(request == null ? null : request.priority());
        ticket.setUpdatedAt(clock.instant());
        ticketRepository.save(ticket);
        auditService.recordActor(adminId);
        List<TicketMessage> messages =
                ticketMessageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId);
        return adminTicketMapper.toDetail(ticket, messages);
    }

    /** Adds an administrator reply; an OPEN ticket becomes IN_REVIEW and the current admin takes it. */
    @Transactional
    public AdminTicketMessageResponse reply(Long adminId, Long ticketId, ReplyTicketRequest request) {
        if (request == null || request.message() == null || request.message().trim().isEmpty()) {
            throw new FieldValidationException("message", "متن پاسخ الزامی است");
        }
        String text = request.message().trim();
        if (text.length() > MAX_TEXT) {
            throw new FieldValidationException("message", "متن پاسخ حداکثر ۲۰۰۰ کاراکتر است");
        }

        Ticket ticket = requireTicket(ticketId);
        if (!isActive(ticket.getStatus())) {
            throw ConflictException.invalidState("این تیکت بسته شده و پاسخ جدید مجاز نیست");
        }

        User admin = requireAdmin(adminId);
        Instant now = clock.instant();
        if (ticket.getStatus() == TicketStatus.OPEN) {
            ticket.setStatus(TicketStatus.IN_REVIEW);
        }
        ticket.setAssignedTo(admin);
        ticket.setUpdatedAt(now);
        Ticket savedTicket = ticketRepository.save(ticket);
        TicketMessage savedMessage = ticketMessageRepository.save(
                new TicketMessage(savedTicket, admin, text));
        auditService.recordActor(adminId);
        notificationService.notify(savedTicket.getUser(), NotificationType.TICKET_UPDATED,
                "پاسخ جدید به تیکت شما",
                "پاسخ جدیدی به تیکت #" + ticketId + " ثبت شد.",
                NotificationEntityType.TICKET, ticketId);
        return adminTicketMapper.toMessage(savedMessage);
    }

    private Ticket requireTicket(Long ticketId) {
        return ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("تیکت یافت نشد"));
    }

    private User requireAdmin(Long adminId) {
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("ادمین یافت نشد"));
        if (admin.getRole() == null || admin.getRole().getName() != RoleName.ADMIN) {
            throw new ForbiddenOperationException("فقط ادمین می‌تواند تیکت‌ها را رسیدگی کند");
        }
        return admin;
    }

    private static boolean isAllowedTransition(TicketStatus current, TicketStatus target) {
        return switch (current) {
            case OPEN -> target == TicketStatus.IN_REVIEW || target == TicketStatus.REJECTED;
            case IN_REVIEW -> target == TicketStatus.RESOLVED || target == TicketStatus.REJECTED;
            case RESOLVED, REJECTED -> false;
        };
    }

    private static boolean isActive(TicketStatus status) {
        return status == TicketStatus.OPEN || status == TicketStatus.IN_REVIEW;
    }

    private static String statusLabel(TicketStatus status) {
        return switch (status) {
            case OPEN -> "باز";
            case IN_REVIEW -> "در حال بررسی";
            case RESOLVED -> "حل‌شده";
            case REJECTED -> "ردشده";
        };
    }

    private Map<Long, Long> messageCounts(List<Ticket> tickets) {
        if (tickets.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = tickets.stream().map(Ticket::getId).toList();
        Map<Long, Long> counts = new HashMap<>();
        for (var row : ticketMessageRepository.countByTicketIds(ids)) {
            counts.put(row.getTicketId(), row.getTotal());
        }
        return counts;
    }
}
