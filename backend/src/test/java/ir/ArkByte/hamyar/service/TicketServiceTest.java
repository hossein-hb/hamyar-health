package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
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

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialAccount;
import ir.ArkByte.hamyar.payment.domain.DoctorFinancialTransaction;
import ir.ArkByte.hamyar.payment.repository.DoctorFinancialTransactionRepository;
import ir.ArkByte.hamyar.common.exception.FieldValidationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.common.web.PageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.CreateTicketRequest;
import ir.ArkByte.hamyar.ticket.api.dto.TicketDetailResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketMessageResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketMetaResponse;
import ir.ArkByte.hamyar.ticket.api.dto.TicketSummaryResponse;
import ir.ArkByte.hamyar.ticket.domain.Ticket;
import ir.ArkByte.hamyar.ticket.domain.TicketCategory;
import ir.ArkByte.hamyar.ticket.domain.TicketIssueType;
import ir.ArkByte.hamyar.ticket.domain.TicketMessage;
import ir.ArkByte.hamyar.ticket.domain.TicketSenderType;
import ir.ArkByte.hamyar.ticket.domain.TicketStatus;
import ir.ArkByte.hamyar.ticket.mapper.TicketMapper;
import ir.ArkByte.hamyar.ticket.repository.TicketMessageRepository;
import ir.ArkByte.hamyar.ticket.repository.TicketRepository;
import ir.ArkByte.hamyar.ticket.service.TicketService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.domain.Wallet;
import ir.ArkByte.hamyar.wallet.domain.WalletTransaction;
import ir.ArkByte.hamyar.wallet.domain.WalletTransactionType;
import ir.ArkByte.hamyar.wallet.repository.WalletTransactionRepository;
import ir.ArkByte.hamyar.support.TestFixtures;

/** Business rules of the user-side ticket service for patients and doctors. */
@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private TicketMessageRepository ticketMessageRepository;
    @Mock private UserRepository userRepository;
    @Mock private WalletTransactionRepository walletTransactionRepository;
    @Mock private DoctorFinancialTransactionRepository doctorFinancialTransactionRepository;
    @Mock private AppointmentRepository appointmentRepository;

    private TicketService service;

    private User patient;
    private User otherPatient;
    private User doctorUser;
    private User admin;
    private Appointment appointment;
    private WalletTransaction patientTransaction;
    private WalletTransaction otherTransaction;
    private DoctorFinancialTransaction doctorFinancialTransaction;

    @BeforeEach
    void setUp() {
        service = new TicketService(ticketRepository, ticketMessageRepository, userRepository,
                walletTransactionRepository, doctorFinancialTransactionRepository,
                appointmentRepository, new TicketMapper());

        patient = TestFixtures.user(1L, RoleName.PATIENT);
        otherPatient = TestFixtures.user(3L, RoleName.PATIENT);
        doctorUser = TestFixtures.user(2L, RoleName.DOCTOR);
        admin = TestFixtures.user(4L, RoleName.ADMIN);

        Doctor doctor = TestFixtures.doctor(11L, doctorUser, TestFixtures.specialty(1, "Cardiology"));
        var slot = TestFixtures.slot(21L, doctor);
        appointment = TestFixtures.appointment(501L, patient, doctor, slot, null);

        patientTransaction = transaction(41L, patient);
        otherTransaction = transaction(43L, otherPatient);
        doctorFinancialTransaction = doctorFinancialTransaction(61L, doctor);

        lenient().when(userRepository.findById(1L)).thenReturn(Optional.of(patient));
        lenient().when(userRepository.findById(2L)).thenReturn(Optional.of(doctorUser));
        lenient().when(userRepository.findById(4L)).thenReturn(Optional.of(admin));
    }

    @Test
    @DisplayName("a patient opens a wallet ticket with own transaction, trimmed text and OPEN status")
    void patientCreatesWalletTicket() {
        when(walletTransactionRepository.findById(41L)).thenReturn(Optional.of(patientTransaction));
        when(ticketRepository.existsByUserIdAndWalletTransactionIdAndStatusIn(eq(1L), eq(41L), any()))
                .thenReturn(false);
        stubSave();

        TicketDetailResponse response = service.create(1L, RoleName.PATIENT, new CreateTicketRequest(
                TicketCategory.WALLET_TRANSACTION, TicketIssueType.FAILED_WITHDRAWAL,
                "  برداشت ناموفق  ", "  مبلغ از حساب کم شد ولی برداشت انجام نشد.  ", 41L, null, null));

        assertEquals(900L, response.id());
        assertEquals(TicketStatus.OPEN, response.status());
        assertEquals("برداشت ناموفق", response.subject());
        assertEquals("مبلغ از حساب کم شد ولی برداشت انجام نشد.", response.description());
        assertEquals(0, response.messageCount());
        assertNotNull(response.walletTransaction());
        assertEquals(41L, response.walletTransaction().id());
        assertNull(response.appointment());

        ArgumentCaptor<Ticket> saved = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository).save(saved.capture());
        assertNull(saved.getValue().getPriority());
        assertNull(saved.getValue().getAssignedTo());
        assertEquals(patient, saved.getValue().getUser());
    }

    @Test
    @DisplayName("a doctor opens a wallet ticket with EARNINGS_NOT_CREDITED linked to own financial transaction")
    void doctorCreatesEarningsTicket() {
        when(doctorFinancialTransactionRepository.findByIdAndDoctorUserId(61L, 2L))
                .thenReturn(Optional.of(doctorFinancialTransaction));
        when(ticketRepository.existsByUserIdAndDoctorFinancialTransactionIdAndStatusIn(
                eq(2L), eq(61L), any())).thenReturn(false);
        stubSave();

        TicketDetailResponse response = service.create(2L, RoleName.DOCTOR, new CreateTicketRequest(
                TicketCategory.WALLET_TRANSACTION, TicketIssueType.EARNINGS_NOT_CREDITED,
                "درآمد جلسه", "درآمد جلسه به کیف پول من واریز نشد.", null, 61L, null));

        assertEquals(TicketIssueType.EARNINGS_NOT_CREDITED, response.issueType());
        assertEquals(TicketStatus.OPEN, response.status());
        assertNotNull(response.doctorFinancialTransaction());
        assertEquals(61L, response.doctorFinancialTransaction().id());
        assertEquals("APPOINTMENT_EARNING", response.doctorFinancialTransaction().transactionType());
        assertNull(response.walletTransaction());
    }

    @Test
    @DisplayName("wallet transaction is patient-only and doctor financial transaction is doctor-only")
    void financialReferenceMustMatchRole() {
        assertThrows(FieldValidationException.class, () -> service.create(2L, RoleName.DOCTOR,
                new CreateTicketRequest(TicketCategory.WALLET_TRANSACTION,
                        TicketIssueType.FAILED_WITHDRAWAL, "عنوان تیکت",
                        "توضیح کامل مشکل برای تیکت", 42L, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(TicketCategory.WALLET_TRANSACTION,
                        TicketIssueType.FAILED_WITHDRAWAL, "عنوان تیکت",
                        "توضیح کامل مشکل برای تیکت", null, 61L, null)));
        assertThrows(FieldValidationException.class, () -> service.create(2L, RoleName.DOCTOR,
                new CreateTicketRequest(TicketCategory.WALLET_TRANSACTION,
                        TicketIssueType.FAILED_WITHDRAWAL, "عنوان تیکت",
                        "توضیح کامل مشکل برای تیکت", 42L, 61L, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(TicketCategory.APPOINTMENT_SESSION,
                        TicketIssueType.DOCTOR_NO_SHOW, "عنوان تیکت",
                        "توضیح کامل مشکل برای تیکت", null, 61L, 501L)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(TicketCategory.OTHER, TicketIssueType.OTHER, "عنوان تیکت",
                        "توضیح کامل مشکل برای تیکت", null, 61L, null)));
    }

    @Test
    @DisplayName("a doctor financial transaction of another doctor is not visible")
    void doctorFinancialTransactionOwnershipIsEnforced() {
        when(doctorFinancialTransactionRepository.findByIdAndDoctorUserId(62L, 2L))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.create(2L, RoleName.DOCTOR,
                new CreateTicketRequest(TicketCategory.WALLET_TRANSACTION,
                        TicketIssueType.EARNINGS_NOT_CREDITED, "عنوان تیکت",
                        "توضیح کامل مشکل برای تیکت", null, 62L, null)));
    }

    @Test
    @DisplayName("a duplicate active doctor financial ticket is 409 BIZ-004")
    void duplicateDoctorFinancialTicketIsConflict() {
        when(doctorFinancialTransactionRepository.findByIdAndDoctorUserId(61L, 2L))
                .thenReturn(Optional.of(doctorFinancialTransaction));
        when(ticketRepository.existsByUserIdAndDoctorFinancialTransactionIdAndStatusIn(
                eq(2L), eq(61L), any())).thenReturn(true);

        ConflictException conflict = assertThrows(ConflictException.class,
                () -> service.create(2L, RoleName.DOCTOR, new CreateTicketRequest(
                        TicketCategory.WALLET_TRANSACTION, TicketIssueType.EARNINGS_NOT_CREDITED,
                        "عنوان تیکت", "توضیح کامل مشکل برای تیکت", null, 61L, null)));
        assertEquals(409, conflict.getStatus().value());
        assertEquals("BIZ-004", conflict.getCode());
    }

    @Test
    @DisplayName("issue types of the other role are rejected")
    void issueTypeMustMatchRole() {
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.PATIENT_NO_SHOW, null, 501L)));
        assertThrows(FieldValidationException.class, () -> service.create(2L, RoleName.DOCTOR,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.DOCTOR_NO_SHOW, null, 501L)));
        assertThrows(FieldValidationException.class, () -> service.create(2L, RoleName.DOCTOR,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.REFUND_REQUEST, null, 501L)));
        assertThrows(FieldValidationException.class, () -> service.create(2L, RoleName.DOCTOR,
                request(TicketCategory.WALLET_TRANSACTION, TicketIssueType.FAILED_REFUND, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.WALLET_TRANSACTION, TicketIssueType.EARNINGS_NOT_CREDITED, null, null)));
    }

    @Test
    @DisplayName("issue type must belong to its category")
    void issueTypeMustMatchCategory() {
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.WALLET_TRANSACTION, TicketIssueType.DOCTOR_NO_SHOW, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.FAILED_WITHDRAWAL, null, 501L)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.OTHER, TicketIssueType.DOCTOR_NO_SHOW, null, null)));
    }

    @Test
    @DisplayName("OTHER is available to both roles in OTHER and APPOINTMENT_SESSION")
    void otherIsShared() {
        assertTrue(service.meta(RoleName.PATIENT).categories().stream()
                .anyMatch(c -> c.category() == TicketCategory.OTHER));
        assertTrue(service.meta(RoleName.DOCTOR).categories().stream()
                .anyMatch(c -> c.category() == TicketCategory.OTHER));
        stubSave();
        assertEquals(TicketStatus.OPEN, service.create(1L, RoleName.PATIENT,
                request(TicketCategory.OTHER, TicketIssueType.OTHER, null, null)).status());
        when(appointmentRepository.findByIdAndPatientId(501L, 1L)).thenReturn(Optional.of(appointment));
        when(ticketRepository.existsByUserIdAndAppointmentIdAndStatusIn(eq(1L), eq(501L), any()))
                .thenReturn(false);
        assertEquals(TicketStatus.OPEN, service.create(1L, RoleName.PATIENT,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.OTHER, null, 501L)).status());
    }

    @Test
    @DisplayName("subject and description are required and bounded after trimming")
    void textBoundsAreEnforced() {
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(TicketCategory.OTHER, TicketIssueType.OTHER, "   ",
                        "توضیح معتبر برای تیکت", null, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(TicketCategory.OTHER, TicketIssueType.OTHER, "x".repeat(151),
                        "توضیح معتبر برای تیکت", null, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(TicketCategory.OTHER, TicketIssueType.OTHER, "عنوان",
                        "  کوتاه  ", null, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(TicketCategory.OTHER, TicketIssueType.OTHER, "عنوان",
                        "x".repeat(2001), null, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(null, TicketIssueType.OTHER, "عنوان",
                        "توضیح معتبر برای تیکت", null, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                new CreateTicketRequest(TicketCategory.OTHER, null, "عنوان",
                        "توضیح معتبر برای تیکت", null, null, null)));
    }

    @Test
    @DisplayName("ADMIN cannot open or query ticket meta")
    void adminIsForbidden() {
        assertThrows(ForbiddenOperationException.class, () -> service.create(4L, RoleName.ADMIN,
                request(TicketCategory.OTHER, TicketIssueType.OTHER, null, null)));
        assertThrows(ForbiddenOperationException.class, () -> service.meta(RoleName.ADMIN));
    }

    @Test
    @DisplayName("a wallet transaction of another user is not visible")
    void transactionOwnershipIsEnforced() {
        when(walletTransactionRepository.findById(43L)).thenReturn(Optional.of(otherTransaction));

        assertThrows(ResourceNotFoundException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.WALLET_TRANSACTION, TicketIssueType.FAILED_WITHDRAWAL, 43L, null)));
    }

    @Test
    @DisplayName("APPOINTMENT_SESSION requires an owned appointment and rejects a transaction link")
    void appointmentRulesForPatient() {
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.DOCTOR_NO_SHOW, null, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.DOCTOR_NO_SHOW, 41L, 501L)));

        when(appointmentRepository.findByIdAndPatientId(501L, 1L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.DOCTOR_NO_SHOW, null, 501L)));

        when(appointmentRepository.findByIdAndPatientId(501L, 1L)).thenReturn(Optional.of(appointment));
        when(ticketRepository.existsByUserIdAndAppointmentIdAndStatusIn(eq(1L), eq(501L), any()))
                .thenReturn(false);
        stubSave();

        TicketDetailResponse response = service.create(1L, RoleName.PATIENT,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.SESSION_TECHNICAL_ISSUE, null, 501L));
        assertEquals(501L, response.appointment().id());
        assertNull(response.walletTransaction());
        verify(appointmentRepository, org.mockito.Mockito.times(2)).findByIdAndPatientId(501L, 1L);
    }

    @Test
    @DisplayName("a doctor can only link appointments where they are the doctor")
    void appointmentRulesForDoctor() {
        when(appointmentRepository.findByIdAndDoctorUserId(501L, 2L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.create(2L, RoleName.DOCTOR,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.PATIENT_NO_SHOW, null, 501L)));

        when(appointmentRepository.findByIdAndDoctorUserId(501L, 2L)).thenReturn(Optional.of(appointment));
        when(ticketRepository.existsByUserIdAndAppointmentIdAndStatusIn(eq(2L), eq(501L), any()))
                .thenReturn(false);
        stubSave();

        TicketDetailResponse response = service.create(2L, RoleName.DOCTOR,
                request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.PATIENT_NO_SHOW, null, 501L));
        assertEquals(TicketIssueType.PATIENT_NO_SHOW, response.issueType());
        assertEquals(501L, response.appointment().id());
        verify(appointmentRepository, org.mockito.Mockito.times(2)).findByIdAndDoctorUserId(501L, 2L);
    }

    @Test
    @DisplayName("references not allowed by the category are rejected")
    void referenceRulesAreEnforced() {
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.WALLET_TRANSACTION, TicketIssueType.FAILED_DEPOSIT, 41L, 501L)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.OTHER, TicketIssueType.OTHER, 41L, null)));
        assertThrows(FieldValidationException.class, () -> service.create(1L, RoleName.PATIENT,
                request(TicketCategory.OTHER, TicketIssueType.OTHER, null, 501L)));
    }

    @Test
    @DisplayName("an active duplicate ticket for the same transaction or appointment is 409 BIZ-004")
    void duplicateActiveTicketIsConflict() {
        when(walletTransactionRepository.findById(41L)).thenReturn(Optional.of(patientTransaction));
        when(ticketRepository.existsByUserIdAndWalletTransactionIdAndStatusIn(eq(1L), eq(41L), any()))
                .thenReturn(true);
        ConflictException transactionConflict = assertThrows(ConflictException.class,
                () -> service.create(1L, RoleName.PATIENT,
                        request(TicketCategory.WALLET_TRANSACTION, TicketIssueType.MONEY_DEDUCTED, 41L, null)));
        assertEquals(409, transactionConflict.getStatus().value());
        assertEquals("BIZ-004", transactionConflict.getCode());

        when(appointmentRepository.findByIdAndPatientId(501L, 1L)).thenReturn(Optional.of(appointment));
        when(ticketRepository.existsByUserIdAndAppointmentIdAndStatusIn(eq(1L), eq(501L), any()))
                .thenReturn(true);
        ConflictException appointmentConflict = assertThrows(ConflictException.class,
                () -> service.create(1L, RoleName.PATIENT,
                        request(TicketCategory.APPOINTMENT_SESSION, TicketIssueType.DOCTOR_NO_SHOW, null, 501L)));
        assertEquals("BIZ-004", appointmentConflict.getCode());
    }

    @Test
    @DisplayName("the list is scoped to the caller and returns message counts")
    void listIsOwnedAndCountsMessages() {
        Ticket ticket = new Ticket(patient, TicketCategory.OTHER, "عنوان", "توضیح کامل مشکل",
                TicketIssueType.OTHER);
        TestFixtures.setField(ticket, "id", 71L);
        TestFixtures.setField(ticket, "createdAt", TestFixtures.NOW);
        TestFixtures.setField(ticket, "updatedAt", TestFixtures.NOW);
        Page<Ticket> page = new PageImpl<>(List.of(ticket));
        when(ticketRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(Pageable.class))).thenReturn(page);
        TicketMessageRepository.TicketMessageCount count = new TicketMessageRepository.TicketMessageCount() {
            @Override
            public Long getTicketId() {
                return 71L;
            }

            @Override
            public long getTotal() {
                return 2L;
            }
        };
        when(ticketMessageRepository.countByTicketIds(List.of(71L))).thenReturn(List.of(count));

        PageResponse<TicketSummaryResponse> response = service.list(1L, TicketStatus.OPEN,
                TicketCategory.OTHER, 0, 20);

        assertEquals(1, response.content().size());
        assertEquals(71L, response.content().get(0).id());
        assertEquals(2L, response.content().get(0).messageCount());
    }

    @Test
    @DisplayName("a ticket of another user is 404 and admin replies are labelled as support")
    void detailIsOwnedAndHidesAdminIdentity() {
        when(ticketRepository.findByIdAndUserId(71L, 99L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.detail(99L, 71L));

        Ticket ticket = new Ticket(patient, TicketCategory.OTHER, "عنوان", "توضیح کامل مشکل",
                TicketIssueType.OTHER);
        TestFixtures.setField(ticket, "id", 71L);
        when(ticketRepository.findByIdAndUserId(71L, 1L)).thenReturn(Optional.of(ticket));
        TestFixtures.setField(ticket, "resolvedAt", TestFixtures.NOW);
        TicketMessage userMessage = new TicketMessage(ticket, patient, "پیام کاربر");
        TestFixtures.setField(userMessage, "id", 81L);
        TestFixtures.setField(userMessage, "createdAt", TestFixtures.NOW);
        TicketMessage adminMessage = new TicketMessage(ticket, admin, "پاسخ ادمین");
        TestFixtures.setField(adminMessage, "id", 82L);
        TestFixtures.setField(adminMessage, "createdAt", TestFixtures.NOW);
        when(ticketMessageRepository.findByTicketIdOrderByCreatedAtAscIdAsc(71L))
                .thenReturn(List.of(userMessage, adminMessage));

        TicketDetailResponse detail = service.detail(1L, 71L);

        assertEquals(2, detail.messageCount());
        List<TicketMessageResponse> messages = detail.messages();
        assertEquals(TicketSenderType.USER, messages.get(0).senderType());
        assertEquals(TicketSenderType.SUPPORT, messages.get(1).senderType());
        assertEquals("پشتیبان همیار", messages.get(1).senderLabel());
        assertFalse(messages.get(1).senderLabel().contains(admin.getFullName()));
        assertEquals(TestFixtures.NOW, detail.resolvedAt());
    }

    @Test
    @DisplayName("meta only lists issue types allowed for the caller role")
    void metaIsRoleSpecific() {
        TicketMetaResponse patientMeta = service.meta(RoleName.PATIENT);
        TicketMetaResponse doctorMeta = service.meta(RoleName.DOCTOR);

        List<TicketIssueType> patientTypes = patientMeta.categories().stream()
                .flatMap(c -> c.issueTypes().stream())
                .map(i -> i.issueType()).toList();
        List<TicketIssueType> doctorTypes = doctorMeta.categories().stream()
                .flatMap(c -> c.issueTypes().stream())
                .map(i -> i.issueType()).toList();

        assertTrue(patientTypes.contains(TicketIssueType.DOCTOR_NO_SHOW));
        assertTrue(patientTypes.contains(TicketIssueType.SESSION_TECHNICAL_ISSUE));
        assertFalse(patientTypes.contains(TicketIssueType.PATIENT_NO_SHOW));
        assertFalse(patientTypes.contains(TicketIssueType.EARNINGS_NOT_CREDITED));

        assertTrue(doctorTypes.contains(TicketIssueType.PATIENT_NO_SHOW));
        assertTrue(doctorTypes.contains(TicketIssueType.EARNINGS_NOT_CREDITED));
        assertTrue(doctorTypes.contains(TicketIssueType.SESSION_TECHNICAL_ISSUE));
        assertFalse(doctorTypes.contains(TicketIssueType.DOCTOR_NO_SHOW));
        assertFalse(doctorTypes.contains(TicketIssueType.REFUND_REQUEST));

        assertTrue(patientMeta.categories().stream()
                .flatMap(c -> c.issueTypes().stream())
                .allMatch(option -> !option.label().isBlank()));
    }

    private void stubSave() {
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(call -> {
            Ticket saved = call.getArgument(0);
            TestFixtures.setField(saved, "id", 900L);
            TestFixtures.setField(saved, "createdAt", TestFixtures.NOW);
            TestFixtures.setField(saved, "updatedAt", TestFixtures.NOW);
            return saved;
        });
    }

    private static CreateTicketRequest request(TicketCategory category, TicketIssueType issueType,
                                               Long walletTransactionId, Long appointmentId) {
        return new CreateTicketRequest(category, issueType, "عنوان تیکت",
                "توضیح کامل مشکل برای تیکت", walletTransactionId, null, appointmentId);
    }

    private static DoctorFinancialTransaction doctorFinancialTransaction(long id, Doctor doctor) {
        DoctorFinancialAccount account = new DoctorFinancialAccount(doctor);
        TestFixtures.setField(account, "id", 71L);
        DoctorFinancialTransaction transaction = new DoctorFinancialTransaction(account, null, null,
                DoctorFinancialTransaction.Type.APPOINTMENT_EARNING, new BigDecimal("100000.00"),
                new BigDecimal("100000.00"), BigDecimal.ZERO, "PAYMENT", 99L);
        TestFixtures.setField(transaction, "id", id);
        TestFixtures.setField(transaction, "createdAt", TestFixtures.NOW);
        return transaction;
    }

    private static WalletTransaction transaction(long id, User owner) {
        Wallet wallet = new Wallet(owner);
        TestFixtures.setField(wallet, "id", id + 100);
        WalletTransaction transaction = new WalletTransaction(wallet, WalletTransactionType.DEBIT,
                new BigDecimal("50000.00"), new BigDecimal("10000.00"), "APPOINTMENT_PAYMENT", 501L,
                "پرداخت نوبت");
        TestFixtures.setField(transaction, "id", id);
        TestFixtures.setField(transaction, "createdAt", TestFixtures.NOW);
        return transaction;
    }
}
