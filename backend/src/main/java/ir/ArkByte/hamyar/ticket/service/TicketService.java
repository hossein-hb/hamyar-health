package ir.ArkByte.hamyar.ticket.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.mapper.PageMapper;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.ticket.api.dto.CreateTicketRequest;
import ir.ArkByte.hamyar.ticket.api.dto.TicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketMetaResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssuePolicy;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketMessage;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.mapper.TicketMapper;
import ir.ArkByte.hamyar.ticket.repository.TicketMessageRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketSpecifications;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.domain.WalletTransaction;
import ir.ArkByte.hamyar.wallet.repository.WalletTransactionRepository;

/**
 * User-facing ticket operations of patients and doctors.
 *
 * <p>Every rule of the ticket creation contract lives here: role/category/issue-type compatibility,
 * trimmed text bounds, ownership of the referenced wallet transaction, doctor financial transaction
 * or appointment, the category-specific reference rules and the anti-spam conflict on active
 * tickets. The initial status is always {@code OPEN}; the caller can never set status, priority or
 * assignedTo.</p>
 */
@Service
@Transactional(readOnly = true)
public class TicketService {

    private static final int SUBJECT_MAX = 150;
    private static final int DESCRIPTION_MIN = 10;
    private static final int DESCRIPTION_MAX = 2000;
    private static final int MAX_PAGE_SIZE = 100;
    private static final List<TicketStatus> ACTIVE_STATUSES =
            List.of(TicketStatus.OPEN, TicketStatus.IN_REVIEW);

    private final TicketRepository ticketRepository;
    private final TicketMessageRepository ticketMessageRepository;
    private final UserRepository userRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final DoctorFinancialTransactionRepository doctorFinancialTransactionRepository;
    private final AppointmentRepository appointmentRepository;
    private final TicketMapper ticketMapper;

    public TicketService(TicketRepository ticketRepository,
                         TicketMessageRepository ticketMessageRepository,
                         UserRepository userRepository,
                         WalletTransactionRepository walletTransactionRepository,
                         DoctorFinancialTransactionRepository doctorFinancialTransactionRepository,
                         AppointmentRepository appointmentRepository,
                         TicketMapper ticketMapper) {
        this.ticketRepository = ticketRepository;
        this.ticketMessageRepository = ticketMessageRepository;
        this.userRepository = userRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.doctorFinancialTransactionRepository = doctorFinancialTransactionRepository;
        this.appointmentRepository = appointmentRepository;
        this.ticketMapper = ticketMapper;
    }

    /** Creates a ticket owned by the caller; the new ticket starts {@code OPEN}. */
    @Transactional
    public TicketDetailResponse create(Long userId, RoleName role, CreateTicketRequest request) {
        requireTicketRole(role);
        if (request == null) {
            throw new FieldValidationException("request", "بدنه درخواست لازم است");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("کاربر یافت نشد"));

        TicketCategory category = request.category();
        TicketIssueType issueType = request.issueType();
        if (category == null) {
            throw new FieldValidationException("category", "دسته تیکت الزامی است");
        }
        if (issueType == null) {
            throw new FieldValidationException("issueType", "نوع مشکل الزامی است");
        }
        if (!TicketIssuePolicy.isAllowed(role, category, issueType)) {
            throw new FieldValidationException("issueType",
                    "نوع مشکل با دسته و نقش کاربر سازگار نیست");
        }

        String subject = request.subject() == null ? "" : request.subject().trim();
        if (subject.isEmpty()) {
            throw new FieldValidationException("subject", "عنوان تیکت الزامی است");
        }
        if (subject.length() > SUBJECT_MAX) {
            throw new FieldValidationException("subject", "عنوان تیکت حداکثر ۱۵۰ کاراکتر است");
        }
        String description = request.description() == null ? "" : request.description().trim();
        if (description.isEmpty()) {
            throw new FieldValidationException("description", "شرح مشکل الزامی است");
        }
        if (description.length() < DESCRIPTION_MIN) {
            throw new FieldValidationException("description",
                    "شرح مشکل باید حداقل ۱۰ کاراکتر باشد");
        }
        if (description.length() > DESCRIPTION_MAX) {
            throw new FieldValidationException("description",
                    "شرح مشکل حداکثر ۲۰۰۰ کاراکتر است");
        }

        WalletTransaction walletTransaction = null;
        DoctorFinancialTransaction doctorFinancialTransaction = null;
        Appointment appointment = null;
        switch (category) {
            case WALLET_TRANSACTION -> {
                if (request.appointmentId() != null) {
                    throw new FieldValidationException("appointmentId",
                            "ارجاع نوبت برای دسته تراکنش کیف پول مجاز نیست");
                }
                if (request.walletTransactionId() != null
                        && request.doctorFinancialTransactionId() != null) {
                    throw new FieldValidationException("doctorFinancialTransactionId",
                            "فقط یکی از ارجاع تراکنش کیف پول یا تراکنش مالی دکتر مجاز است");
                }
                if (role == RoleName.PATIENT) {
                    if (request.doctorFinancialTransactionId() != null) {
                        throw new FieldValidationException("doctorFinancialTransactionId",
                                "ارجاع تراکنش مالی دکتر فقط برای پزشک مجاز است");
                    }
                    if (request.walletTransactionId() != null) {
                        walletTransaction = requireOwnedTransaction(userId,
                                request.walletTransactionId());
                        if (ticketRepository.existsByUserIdAndWalletTransactionIdAndStatusIn(
                                userId, walletTransaction.getId(), ACTIVE_STATUSES)) {
                            throw ConflictException.invalidState("برای این تراکنش یک تیکت باز دارید");
                        }
                    }
                } else {
                    if (request.walletTransactionId() != null) {
                        throw new FieldValidationException("walletTransactionId",
                                "ارجاع تراکنش کیف پول فقط برای بیمار مجاز است");
                    }
                    if (request.doctorFinancialTransactionId() != null) {
                        doctorFinancialTransaction = requireOwnedDoctorFinancialTransaction(userId,
                                request.doctorFinancialTransactionId());
                        if (ticketRepository.existsByUserIdAndDoctorFinancialTransactionIdAndStatusIn(
                                userId, doctorFinancialTransaction.getId(), ACTIVE_STATUSES)) {
                            throw ConflictException.invalidState("برای این تراکنش یک تیکت باز دارید");
                        }
                    }
                }
            }
            case APPOINTMENT_SESSION -> {
                if (request.walletTransactionId() != null) {
                    throw new FieldValidationException("walletTransactionId",
                            "ارجاع تراکنش برای دسته نوبت و جلسه مجاز نیست");
                }
                if (request.doctorFinancialTransactionId() != null) {
                    throw new FieldValidationException("doctorFinancialTransactionId",
                            "ارجاع تراکنش مالی دکتر برای دسته نوبت و جلسه مجاز نیست");
                }
                if (request.appointmentId() == null) {
                    throw new FieldValidationException("appointmentId",
                            "شناسه نوبت برای این دسته الزامی است");
                }
                appointment = requireOwnedAppointment(role, userId, request.appointmentId());
                if (ticketRepository.existsByUserIdAndAppointmentIdAndStatusIn(
                        userId, appointment.getId(), ACTIVE_STATUSES)) {
                    throw ConflictException.invalidState("برای این نوبت یک تیکت باز دارید");
                }
            }
            case OTHER -> {
                if (request.walletTransactionId() != null) {
                    throw new FieldValidationException("walletTransactionId",
                            "برای دسته سایر ارجاع تراکنش مجاز نیست");
                }
                if (request.doctorFinancialTransactionId() != null) {
                    throw new FieldValidationException("doctorFinancialTransactionId",
                            "برای دسته سایر ارجاع تراکنش مالی دکتر مجاز نیست");
                }
                if (request.appointmentId() != null) {
                    throw new FieldValidationException("appointmentId",
                            "برای دسته سایر ارجاع نوبت مجاز نیست");
                }
            }
        }

        Ticket ticket = new Ticket(user, category, subject, description, issueType);
        ticket.setWalletTransaction(walletTransaction);
        ticket.setDoctorFinancialTransaction(doctorFinancialTransaction);
        ticket.setAppointment(appointment);
        Ticket saved = ticketRepository.save(ticket);
        return ticketMapper.toDetail(saved, List.of());
    }

    /** The caller's own tickets, newest first, optionally filtered by status and category. */
    public PageResponse<TicketSummaryResponse> list(Long userId, TicketStatus status,
                                                    TicketCategory category, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<Ticket> tickets = ticketRepository.findAll(
                TicketSpecifications.ownedBy(userId, status, category), pageable);
        Map<Long, Long> counts = messageCounts(tickets.getContent());
        return PageMapper.toPageResponse(tickets,
                ticket -> ticketMapper.toSummary(ticket, counts.getOrDefault(ticket.getId(), 0L)));
    }

    /** One ticket of the caller with all admin replies; a ticket of another user is 404. */
    public TicketDetailResponse detail(Long userId, Long ticketId) {
        Ticket ticket = ticketRepository.findByIdAndUserId(ticketId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("تیکت یافت نشد"));
        List<TicketMessage> messages =
                ticketMessageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticket.getId());
        return ticketMapper.toDetail(ticket, messages);
    }

    /** Categories and issue types allowed for the caller role. */
    public TicketMetaResponse meta(RoleName role) {
        requireTicketRole(role);
        return ticketMapper.toMeta(role);
    }

    private static void requireTicketRole(RoleName role) {
        if (role != RoleName.PATIENT && role != RoleName.DOCTOR) {
            throw new ForbiddenOperationException("فقط بیمار و پزشک می‌توانند تیکت ثبت کنند");
        }
    }

    private WalletTransaction requireOwnedTransaction(Long userId, Long transactionId) {
        WalletTransaction transaction = walletTransactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("تراکنش کیف پول یافت نشد"));
        if (transaction.getWallet() == null || transaction.getWallet().getUser() == null
                || !userId.equals(transaction.getWallet().getUser().getId())) {
            throw new ResourceNotFoundException("تراکنش کیف پول یافت نشد");
        }
        return transaction;
    }

    private DoctorFinancialTransaction requireOwnedDoctorFinancialTransaction(
            Long userId, Long transactionId) {
        return doctorFinancialTransactionRepository
                .findByIdAndDoctorUserId(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("تراکنش مالی دکتر یافت نشد"));
    }

    private Appointment requireOwnedAppointment(RoleName role, Long userId, Long appointmentId) {
        Optional<Appointment> appointment = role == RoleName.PATIENT
                ? appointmentRepository.findByIdAndPatientId(appointmentId, userId)
                : appointmentRepository.findByIdAndDoctorUserId(appointmentId, userId);
        return appointment.orElseThrow(() -> new ResourceNotFoundException("نوبت یافت نشد"));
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
