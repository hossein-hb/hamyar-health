package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ForbiddenOperationException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.PaymentPurpose;
import ir.ArkByte.hamyar.payment.api.dto.PaymentResponse;
import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.payment.domain.PaymentLog;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.appointment.repository.AppointmentRepository;
import ir.ArkByte.hamyar.appointment.service.AppointmentService;
import ir.ArkByte.hamyar.payment.service.AppointmentAllocationService;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialService;
import ir.ArkByte.hamyar.payment.service.CommissionPolicyService;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentInitResult;
import ir.ArkByte.hamyar.payment.gateway.PaymentVerifyResult;
import ir.ArkByte.hamyar.payment.mapper.PaymentMapper;
import ir.ArkByte.hamyar.payment.repository.PaymentLogRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final long PAYMENT_ID = 901L;
    private static final long USER_ID = 10L;
    private static final String AUTHORITY = "opaque-authority";

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentLogRepository logRepository;
    @Mock private UserRepository userRepository;
    @Mock private WalletService walletService;
    @Mock private PaymentGateway gateway;
    @Mock private AppointmentRepository appointmentRepository;
    @Mock private CommissionPolicyService commissionPolicyService;
    @Mock private AppointmentAllocationService appointmentAllocationService;
    @Mock private CancellationFinancialService cancellationFinancialService;
    @Mock private AppointmentService appointmentService;
    @Mock private EntityManager entityManager;

    private PaymentService paymentService;
    private User user;
    private Payment payment;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(paymentRepository, logRepository, userRepository,
                walletService, new PaymentMapper(), gateway,
                Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC), appointmentRepository,
                commissionPolicyService, appointmentAllocationService, cancellationFinancialService,
                appointmentService, entityManager);
        user = TestFixtures.user(USER_ID, RoleName.PATIENT);
        payment = new Payment(user, new BigDecimal("50000.00"), "Wallet top-up", "MOCK");
        TestFixtures.setField(payment, "id", PAYMENT_ID);
        payment.applyGatewayInit(AUTHORITY, null, "/payments/callback");
        lenient().when(logRepository.save(any(PaymentLog.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(paymentRepository.findForCallbackById(PAYMENT_ID)).thenReturn(Optional.of(payment));
        lenient().when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        lenient().when(appointmentService.expireIfDue(any(Appointment.class), any(Instant.class)))
                .thenAnswer(invocation -> {
                    Appointment target = invocation.getArgument(0);
                    if (target.getStatus() == ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT
                            && target.getPaymentExpiresAt() != null
                            && !TestFixtures.NOW.isBefore(target.getPaymentExpiresAt())) {
                        target.expire();
                        return true;
                    }
                    return false;
                });
    }

    private Appointment appointmentPaymentFixture(
            ir.ArkByte.hamyar.appointment.domain.AppointmentStatus status, Instant expiresAt) {
        Doctor doctor = TestFixtures.doctor(30L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(50L, user, doctor,
                TestFixtures.slot(40L, doctor), null);
        appointment.setStatus(status);
        appointment.setPaymentExpiresAt(expiresAt);
        appointment.snapshotPrice(new BigDecimal("500000.00"));
        return appointment;
    }

    private CommissionPolicy stubWalletPayment(Appointment appointment, Payment existingPayment) {
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        lenient().when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        lenient().when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));
        lenient().when(paymentRepository.findAppointmentPaymentsForUpdate(eq(50L),
                eq(PaymentPurpose.APPOINTMENT), any()))
                .thenReturn(existingPayment == null ? List.of() : List.of(existingPayment));
        lenient().when(commissionPolicyService.requireActivePolicy()).thenReturn(policy);
        lenient().when(commissionPolicyService.calculateCommission(any(), eq(policy)))
                .thenAnswer(invocation -> {
                    BigDecimal amount = invocation.getArgument(0);
                    return amount.multiply(policy.getRate())
                            .divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
                });
        lenient().when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", PAYMENT_ID);
            return created;
        });
        return policy;
    }

    private Payment appointmentGatewayPayment(Appointment appointment, CommissionPolicy policy) {
        Doctor doctor = appointment.getDoctor();
        Payment appointmentPayment = new Payment(user, new BigDecimal("500000.00"),
                "Appointment", "MOCK", appointment, doctor, policy, new BigDecimal("10.00"),
                new BigDecimal("450000.00"), new BigDecimal("50000.00"));
        TestFixtures.setField(appointmentPayment, "id", PAYMENT_ID);
        appointmentPayment.applyGatewayInit(AUTHORITY, null, "/payments/callback");
        when(paymentRepository.findForCallbackById(PAYMENT_ID)).thenReturn(Optional.of(appointmentPayment));
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(appointmentPayment));
        when(appointmentRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(appointment));
        when(gateway.verify(eq(appointmentPayment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "mock-ref", "Verified"));
        return appointmentPayment;
    }

    @Test
    @DisplayName("initiation persists a pending Toman payment and logs the event")
    void initiateCreatesPendingPayment() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(gateway.gatewayName()).thenReturn("MOCK");
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", PAYMENT_ID);
            return created;
        });
        when(gateway.initiate(any(Payment.class)))
                .thenReturn(new PaymentInitResult(AUTHORITY, null, "http://localhost:18080/payments/callback"));

        var response = paymentService.initiate(USER_ID, new BigDecimal("50000.00"), "Top-up");

        assertEquals(PaymentStatus.PENDING, response.status());
        assertEquals(0, response.amount().compareTo(new BigDecimal("50000.00")));
        assertEquals("IRT", response.currency());
        verify(logRepository).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("only patients may initiate wallet top-ups")
    void nonPatientsCannotInitiateWalletTopUps() {
        for (RoleName role : new RoleName[] {RoleName.DOCTOR, RoleName.ADMIN}) {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(TestFixtures.user(USER_ID, role)));

            assertThrows(ForbiddenOperationException.class,
                    () -> paymentService.initiate(USER_ID, new BigDecimal("50000.00"), "Top-up"));
        }

        verify(paymentRepository, never()).saveAndFlush(any(Payment.class));
        verify(gateway, never()).initiate(any(Payment.class));
    }

    @Test
    @DisplayName("gateway initiation failures are not reported as successful payments")
    void failedGatewayInitiationPropagates() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(gateway.gatewayName()).thenReturn("MOCK");
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", PAYMENT_ID);
            return created;
        });
        when(gateway.initiate(any(Payment.class)))
                .thenThrow(new IllegalStateException("gateway unavailable"));

        assertThrows(IllegalStateException.class,
                () -> paymentService.initiate(USER_ID, new BigDecimal("50000.00"), "Top-up"));
    }

    @Test
    @DisplayName("verified callback approves and credits exactly once")
    void successfulCallbackCreditsWallet() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "gateway-ref", "Verified"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(result.accepted());
        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        verify(walletService).credit(USER_ID, new BigDecimal("50000.00"), "PAYMENT", PAYMENT_ID,
                "Wallet credit from approved payment " + PAYMENT_ID);
        verify(logRepository, org.mockito.Mockito.times(3)).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("appointment initiation uses the immutable appointment price and configured commission")
    void appointmentInitiationSnapshotsPriceAndAllocation() {
        Doctor doctor = TestFixtures.doctor(30L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
        var slot = TestFixtures.slot(40L, doctor);
        Appointment appointment = TestFixtures.appointment(50L, user, doctor, slot, null);
        appointment.snapshotPrice(new BigDecimal("500000.00"));
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));
        when(paymentRepository.existsByAppointmentIdAndPurposeAndStatusIn(eq(50L),
                eq(PaymentPurpose.APPOINTMENT), any())).thenReturn(false);
        when(commissionPolicyService.requireActivePolicy()).thenReturn(policy);
        when(commissionPolicyService.calculateCommission(any(), eq(policy)))
                .thenAnswer(invocation -> {
                    BigDecimal amount = invocation.getArgument(0);
                    return amount.multiply(policy.getRate())
                            .divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
                });
        when(gateway.gatewayName()).thenReturn("MOCK");
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", PAYMENT_ID);
            return created;
        });
        when(gateway.initiate(any(Payment.class)))
                .thenReturn(new PaymentInitResult(AUTHORITY, null, "https://mock.invalid/pay"));

        paymentService.initiateAppointment(USER_ID, 50L);

        var captor = forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(captor.capture());
        Payment created = captor.getValue();
        assertEquals(PaymentPurpose.APPOINTMENT, created.getPurpose());
        assertEquals(0, created.getAmount().compareTo(new BigDecimal("500000.00")));
        assertEquals(0, created.getDoctorAllocationAmount().compareTo(new BigDecimal("450000.00")));
        assertEquals(0, created.getHamyarCommissionAmount().compareTo(new BigDecimal("50000.00")));
        assertEquals(50L, created.getAppointment().getId());
    }

    @Test
    @DisplayName("wallet appointment payment debits the snapshot price and allocates the configured split")
    void walletAppointmentPaymentUsesTheInternalWalletAndExistingAllocationFlow() {
        Doctor doctor = TestFixtures.doctor(30L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(50L, user, doctor,
                TestFixtures.slot(40L, doctor), null);
        appointment.snapshotPrice(new BigDecimal("500000.00"));
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));
        when(paymentRepository.findAppointmentPaymentsForUpdate(eq(50L),
                eq(PaymentPurpose.APPOINTMENT), any())).thenReturn(java.util.List.of());
        when(commissionPolicyService.requireActivePolicy()).thenReturn(policy);
        when(commissionPolicyService.calculateCommission(any(), eq(policy)))
                .thenAnswer(invocation -> {
                    BigDecimal amount = invocation.getArgument(0);
                    return amount.multiply(policy.getRate())
                            .divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
                });
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", PAYMENT_ID);
            return created;
        });

        PaymentResponse response = paymentService.payAppointmentFromWallet(USER_ID, 50L);

        assertEquals(PaymentStatus.APPROVED, response.status());
        assertEquals(PaymentPurpose.APPOINTMENT, response.purpose());
        assertEquals(ir.ArkByte.hamyar.payment.domain.PaymentFundingSource.WALLET,
                response.fundingSource());
        var captor = forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(captor.capture());
        Payment created = captor.getValue();
        assertEquals(new BigDecimal("500000.00"), created.getCapturedAmount());
        assertEquals(new BigDecimal("450000.00"), created.getDoctorAllocationAmount());
        assertEquals(new BigDecimal("50000.00"), created.getHamyarCommissionAmount());
        verify(walletService).debit(USER_ID, new BigDecimal("500000.00"),
                "APPOINTMENT_PAYMENT", PAYMENT_ID, "Wallet payment for appointment 50");
        verify(appointmentAllocationService).allocate(created);
        verify(appointmentService, never()).finalizeConfirmation(appointment);
        verify(gateway, never()).initiate(any());
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("wallet payment confirms a pending-payment appointment and finalizes post-payment effects")
    void walletPaymentConfirmsPendingPaymentAppointment() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW.plusSeconds(900));
        stubWalletPayment(appointment, null);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse response = paymentService.payAppointmentFromWallet(USER_ID, 50L);

        assertEquals(PaymentStatus.APPROVED, response.status());
        assertEquals(50L, response.appointmentId());
        assertEquals(ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CONFIRMED,
                response.appointmentStatus());
        assertEquals(ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CONFIRMED,
                appointment.getStatus());
        assertEquals(null, appointment.getPaymentExpiresAt());
        verify(walletService).debit(USER_ID, new BigDecimal("500000.00"),
                "APPOINTMENT_PAYMENT", PAYMENT_ID, "Wallet payment for appointment 50");
        verify(appointmentAllocationService).allocate(any(Payment.class));
        verify(appointmentService).finalizeConfirmation(appointment);
    }

    @Test
    @DisplayName("wallet payment after the payment window expires the appointment and keeps the wallet untouched")
    void walletPaymentAfterDeadlineExpiresAndRejects() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW);
        stubWalletPayment(appointment, null);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals("مهلت پرداخت این نوبت تمام شده است", exception.getMessage());
        assertEquals(ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED, appointment.getStatus());
        verify(appointmentService).expireIfDue(appointment, TestFixtures.NOW);
        verify(walletService, never()).debit(any(), any(), any(), any(), any());
        verify(appointmentAllocationService, never()).allocate(any());
        verify(appointmentService, never()).finalizeConfirmation(any());
    }

    @Test
    @DisplayName("wallet payment rejects EXPIRED, CANCELLED and COMPLETED appointments")
    void walletPaymentRejectsClosedAppointments() {
        var statuses = List.of(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED,
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CANCELLED,
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.COMPLETED);
        var expectedMessages = List.of(
                "مهلت پرداخت این نوبت تمام شده است",
                "این نوبت لغو شده است و امکان پرداخت وجود ندارد",
                "این نوبت تکمیل شده است و امکان پرداخت وجود ندارد");
        for (int i = 0; i < statuses.size(); i++) {
            Appointment appointment = appointmentPaymentFixture(statuses.get(i), TestFixtures.NOW);
            stubWalletPayment(appointment, null);

            ConflictException exception = assertThrows(ConflictException.class,
                    () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

            assertEquals("BIZ-004", exception.getCode());
            assertEquals(expectedMessages.get(i), exception.getMessage());
        }
        verify(walletService, never()).debit(any(), any(), any(), any(), any());
        verify(appointmentAllocationService, never()).allocate(any());
        verify(appointmentService, never()).finalizeConfirmation(any());
    }

    @Test
    @DisplayName("insufficient wallet balance keeps the appointment pending payment for a later retry")
    void insufficientBalanceKeepsPendingPaymentHold() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW.plusSeconds(900));
        stubWalletPayment(appointment, null);
        doThrow(new BusinessRuleViolationException("موجودی کیف پول برای این برداشت کافی نیست"))
                .when(walletService).debit(eq(USER_ID), eq(new BigDecimal("500000.00")),
                        eq("APPOINTMENT_PAYMENT"), eq(PAYMENT_ID), any());

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        assertEquals("BIZ-010", exception.getCode());
        assertEquals("موجودی کیف پول برای این برداشت کافی نیست", exception.getMessage());
        assertEquals(ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                appointment.getStatus());
        assertEquals(TestFixtures.NOW.plusSeconds(900), appointment.getPaymentExpiresAt());
        verify(appointmentAllocationService, never()).allocate(any());
        verify(appointmentService, never()).finalizeConfirmation(any());
    }

    @Test
    @DisplayName("retrying a wallet payment after an existing attempt is a clear 409 and never debits twice")
    void duplicateWalletPaymentIsRejectedWithoutDebit() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW.plusSeconds(900));
        Payment existing = new Payment(user, new BigDecimal("500000.00"), "existing", "INTERNAL_WALLET",
                appointment, appointment.getDoctor(), null, null, null, null,
                ir.ArkByte.hamyar.payment.domain.PaymentFundingSource.WALLET);
        stubWalletPayment(appointment, existing);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals("برای این نوبت قبلاً تلاش پرداخت ثبت شده است", exception.getMessage());
        verify(walletService, never()).debit(any(), any(), any(), any(), any());
        verify(appointmentAllocationService, never()).allocate(any());
        verify(appointmentService, never()).finalizeConfirmation(any());
    }

    @Test
    @DisplayName("wallet payment propagates a finalize failure so the transaction rolls back")
    void walletPaymentPropagatesFinalizeFailure() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW.plusSeconds(900));
        stubWalletPayment(appointment, null);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new IllegalStateException("finalize failed"))
                .when(appointmentService).finalizeConfirmation(appointment);

        assertThrows(IllegalStateException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        verify(walletService).debit(USER_ID, new BigDecimal("500000.00"),
                "APPOINTMENT_PAYMENT", PAYMENT_ID, "Wallet payment for appointment 50");
        verify(appointmentAllocationService).allocate(any(Payment.class));
        verify(appointmentService).finalizeConfirmation(appointment);
    }

    @Test
    @DisplayName("gateway initiation rejects EXPIRED, CANCELLED and COMPLETED appointments")
    void gatewayInitiationRejectsClosedAppointments() {
        var statuses = List.of(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED,
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CANCELLED,
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.COMPLETED);
        for (var status : statuses) {
            Appointment appointment = appointmentPaymentFixture(status, TestFixtures.NOW);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                    .thenReturn(Optional.of(appointment));

            ConflictException exception = assertThrows(ConflictException.class,
                    () -> paymentService.initiateAppointment(USER_ID, 50L));

            assertEquals("BIZ-004", exception.getCode());
        }
        verify(gateway, never()).initiate(any());
    }

    @Test
    @DisplayName("gateway initiation after the deadline expires the appointment and answers 409")
    void gatewayInitiationAfterDeadlineExpires() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> paymentService.initiateAppointment(USER_ID, 50L));

        assertEquals("BIZ-004", exception.getCode());
        assertEquals("مهلت پرداخت این نوبت تمام شده است", exception.getMessage());
        assertEquals(ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED, appointment.getStatus());
        verify(gateway, never()).initiate(any());
    }

    @Test
    @DisplayName("gateway callback within the window approves, allocates and confirms the appointment")
    void gatewayCallbackWithinWindowConfirmsAppointment() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW.plusSeconds(900));
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        Payment appointmentPayment = appointmentGatewayPayment(appointment, policy);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(result.accepted());
        assertEquals(PaymentStatus.APPROVED, appointmentPayment.getStatus());
        assertEquals(ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CONFIRMED, appointment.getStatus());
        verify(appointmentAllocationService).allocate(appointmentPayment);
        verify(appointmentService).finalizeConfirmation(appointment);
        verify(cancellationFinancialService, never()).refundLateCollection(any(), any(), any());
    }

    @Test
    @DisplayName("gateway callback after the deadline expires the appointment and refunds the full amount")
    void gatewayCallbackAfterDeadlineExpiresAndRefunds() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW);
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        Payment appointmentPayment = appointmentGatewayPayment(appointment, policy);

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(result.accepted());
        assertEquals(PaymentStatus.APPROVED, appointmentPayment.getStatus());
        assertEquals(ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED, appointment.getStatus());
        verify(cancellationFinancialService).refundLateCollection(appointmentPayment, appointment,
                TestFixtures.NOW);
        verify(appointmentAllocationService, never()).allocate(any());
        verify(appointmentService, never()).finalizeConfirmation(any());
    }

    @Test
    @DisplayName("gateway callback on an EXPIRED or CANCELLED appointment refunds the full amount")
    void gatewayCallbackOnExpiredOrCancelledRefunds() {
        var statuses = List.of(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.EXPIRED,
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CANCELLED);
        for (var status : statuses) {
            Appointment appointment = appointmentPaymentFixture(status, TestFixtures.NOW);
            CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                    TestFixtures.user(99L, RoleName.ADMIN));
            Payment appointmentPayment = appointmentGatewayPayment(appointment, policy);

            var result = paymentService.processCallback(PAYMENT_ID,
                    java.util.Map.of("authority", AUTHORITY, "success", "true"));

            assertTrue(result.accepted());
            assertEquals(PaymentStatus.APPROVED, appointmentPayment.getStatus());
            verify(cancellationFinancialService).refundLateCollection(appointmentPayment, appointment,
                    TestFixtures.NOW);
        }
        verify(appointmentAllocationService, never()).allocate(any());
        verify(appointmentService, never()).finalizeConfirmation(any());
    }

    @Test
    @DisplayName("repeated successful appointment callback is idempotent and confirms only once")
    void repeatedGatewayCallbackDoesNotConfirmTwice() {
        Appointment appointment = appointmentPaymentFixture(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.PENDING_PAYMENT,
                TestFixtures.NOW.plusSeconds(900));
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        Payment appointmentPayment = appointmentGatewayPayment(appointment, policy);
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        var first = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));
        var repeated = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(first.accepted());
        assertTrue(repeated.accepted());
        verify(appointmentAllocationService, org.mockito.Mockito.times(1)).allocate(appointmentPayment);
        verify(appointmentService, org.mockito.Mockito.times(1)).finalizeConfirmation(appointment);
        verify(cancellationFinancialService, never()).refundLateCollection(any(), any(), any());
    }

    @Test
    @DisplayName("wallet appointment payment fails before allocation when the wallet lacks funds")
    void walletAppointmentPaymentRollsBackOnInsufficientBalance() {
        Doctor doctor = TestFixtures.doctor(30L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(50L, user, doctor,
                TestFixtures.slot(40L, doctor), null);
        appointment.snapshotPrice(new BigDecimal("500000.00"));
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));
        when(paymentRepository.findAppointmentPaymentsForUpdate(eq(50L),
                eq(PaymentPurpose.APPOINTMENT), any())).thenReturn(java.util.List.of());
        when(commissionPolicyService.requireActivePolicy()).thenReturn(policy);
        when(commissionPolicyService.calculateCommission(any(), eq(policy)))
                .thenAnswer(invocation -> {
                    BigDecimal amount = invocation.getArgument(0);
                    return amount.multiply(policy.getRate())
                            .divide(new BigDecimal("100"), 2, java.math.RoundingMode.HALF_UP);
                });
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment created = invocation.getArgument(0);
            TestFixtures.setField(created, "id", PAYMENT_ID);
            return created;
        });
        doThrow(new BusinessRuleViolationException("insufficient wallet balance"))
                .when(walletService).debit(eq(USER_ID), eq(new BigDecimal("500000.00")),
                        eq("APPOINTMENT_PAYMENT"), eq(PAYMENT_ID), any());

        assertThrows(BusinessRuleViolationException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        verify(appointmentAllocationService, never()).allocate(any());
        verify(gateway, never()).initiate(any());
    }

    @Test
    @DisplayName("wallet appointment payment hides another patient's appointment")
    void walletAppointmentPaymentChecksOwnershipInService() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        verify(walletService, never()).debit(any(), any(), any(), any(), any());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("wallet appointment payment rejects an existing payment attempt")
    void walletAppointmentPaymentCannotDuplicateAnExistingAttempt() {
        Doctor doctor = TestFixtures.doctor(30L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(50L, user, doctor,
                TestFixtures.slot(40L, doctor), null);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));
        when(paymentRepository.findAppointmentPaymentsForUpdate(eq(50L),
                eq(PaymentPurpose.APPOINTMENT), any())).thenReturn(java.util.List.of(payment));

        assertThrows(ConflictException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        verify(walletService, never()).debit(any(), any(), any(), any(), any());
        verify(appointmentAllocationService, never()).allocate(any());
    }

    @Test
    @DisplayName("appointment payment remains disabled without an active commission policy")
    void appointmentInitiationRequiresConfiguredPolicy() {
        Doctor doctor = TestFixtures.doctor(30L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(50L, user, doctor,
                TestFixtures.slot(40L, doctor), null);
        appointment.snapshotPrice(new BigDecimal("500000.00"));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));
        when(paymentRepository.existsByAppointmentIdAndPurposeAndStatusIn(eq(50L),
                eq(PaymentPurpose.APPOINTMENT), any())).thenReturn(false);
        when(commissionPolicyService.requireActivePolicy())
                .thenThrow(new BusinessRuleViolationException(
                        "سیاست کارمزد نوبت هنوز توسط مدیر پیکربندی نشده است"));

        assertThrows(BusinessRuleViolationException.class,
                () -> paymentService.initiateAppointment(USER_ID, 50L));
        verify(gateway, never()).initiate(any());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("wallet appointment payment fails with a domain error when no active policy exists")
    void walletAppointmentPaymentRequiresConfiguredPolicy() {
        Doctor doctor = TestFixtures.doctor(30L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(50L, user, doctor,
                TestFixtures.slot(40L, doctor), null);
        appointment.snapshotPrice(new BigDecimal("500000.00"));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));
        when(paymentRepository.findAppointmentPaymentsForUpdate(eq(50L),
                eq(PaymentPurpose.APPOINTMENT), any())).thenReturn(java.util.List.of());
        when(commissionPolicyService.requireActivePolicy())
                .thenThrow(new BusinessRuleViolationException(
                        "سیاست کارمزد نوبت هنوز توسط مدیر پیکربندی نشده است"));

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        assertEquals("BIZ-010", exception.getCode());
        assertEquals("سیاست کارمزد نوبت هنوز توسط مدیر پیکربندی نشده است", exception.getMessage());
        verify(walletService, never()).debit(any(), any(), any(), any(), any());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("wallet appointment payment rejects a commission that leaves the doctor no share")
    void walletAppointmentPaymentRejectsFullCommissionRounding() {
        Doctor doctor = TestFixtures.doctor(30L, TestFixtures.user(20L, RoleName.DOCTOR),
                TestFixtures.specialty(1, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(50L, user, doctor,
                TestFixtures.slot(40L, doctor), null);
        appointment.snapshotPrice(new BigDecimal("1.00"));
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("99.99"),
                TestFixtures.user(99L, RoleName.ADMIN));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(appointmentRepository.findByIdAndPatientIdForUpdate(50L, USER_ID))
                .thenReturn(Optional.of(appointment));
        when(paymentRepository.findAppointmentPaymentsForUpdate(eq(50L),
                eq(PaymentPurpose.APPOINTMENT), any())).thenReturn(java.util.List.of());
        when(commissionPolicyService.requireActivePolicy()).thenReturn(policy);
        when(commissionPolicyService.calculateCommission(new BigDecimal("1.00"), policy))
                .thenReturn(new BigDecimal("1.00"));

        BusinessRuleViolationException exception = assertThrows(BusinessRuleViolationException.class,
                () -> paymentService.payAppointmentFromWallet(USER_ID, 50L));

        assertEquals("BIZ-010", exception.getCode());
        assertEquals("مبلغ نوبت برای این درصد کارمزد کافی نیست", exception.getMessage());
        verify(walletService, never()).debit(any(), any(), any(), any(), any());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("verified appointment payment posts internal allocations and never credits the patient wallet")
    void successfulAppointmentCallbackUsesSeparateLedgers() {
        User doctorUser = TestFixtures.user(20L, RoleName.DOCTOR);
        Doctor doctor = TestFixtures.doctor(30L, doctorUser, TestFixtures.specialty(1, "Cardiology"));
        var slot = TestFixtures.slot(40L, doctor);
        Appointment appointment = TestFixtures.appointment(50L, user, doctor, slot, null);
        appointment.snapshotPrice(new BigDecimal("500000.00"));
        CommissionPolicy policy = new CommissionPolicy(1L, new BigDecimal("10.00"),
                TestFixtures.user(99L, RoleName.ADMIN));
        Payment appointmentPayment = new Payment(user, new BigDecimal("500000.00"),
                "Appointment", "MOCK", appointment, doctor, policy, new BigDecimal("10.00"),
                new BigDecimal("450000.00"), new BigDecimal("50000.00"));
        TestFixtures.setField(appointmentPayment, "id", PAYMENT_ID);
        appointmentPayment.applyGatewayInit(AUTHORITY, null, "/payments/callback");
        when(paymentRepository.findForCallbackById(PAYMENT_ID)).thenReturn(Optional.of(appointmentPayment));
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(appointmentPayment));
        when(appointmentRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(appointment));
        when(gateway.verify(eq(appointmentPayment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "mock-ref", "Verified"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(result.accepted());
        assertEquals(PaymentPurpose.APPOINTMENT, appointmentPayment.getPurpose());
        verify(appointmentAllocationService).allocate(appointmentPayment);
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("failed callback rejects payment without crediting the wallet")
    void failedCallbackDoesNotCredit() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, false, AUTHORITY, "Gateway reported failure"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "false"));
        var duplicate = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "false"));

        assertTrue(result.accepted());
        assertTrue(duplicate.accepted());
        assertEquals(PaymentStatus.REJECTED, payment.getStatus());
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
        verify(logRepository, org.mockito.Mockito.times(3)).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("an invalid authority cannot approve a pending payment")
    void invalidAuthorityCannotApprove() {
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(false, true, null, "Invalid authority"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", "tampered", "success", "true"));

        assertFalse(result.accepted());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
        verify(logRepository, never()).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("malformed callback outcome cannot reject or credit a pending payment")
    void malformedCallbackOutcomeDoesNotChangePayment() {
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(false, false, null, "Invalid payment result"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "yes"));

        assertFalse(result.accepted());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
        verify(logRepository, never()).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("repeated successful callback is idempotent and does not duplicate lifecycle logs")
    void duplicateCallbackDoesNotCreditOrLogTwice() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "gateway-ref", "Verified"));

        var first = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));
        var repeated = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(first.accepted());
        assertTrue(repeated.accepted());
        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        verify(walletService).credit(USER_ID, new BigDecimal("50000.00"), "PAYMENT", PAYMENT_ID,
                "Wallet credit from approved payment " + PAYMENT_ID);
        verify(logRepository, org.mockito.Mockito.times(3)).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("a verified capture after expiry is processed exactly once")
    void verifiedCaptureAfterExpiryIsHonored() {
        payment.expire();
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "late-capture", "Verified"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(result.accepted());
        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        assertEquals(0, payment.getCapturedAmount().compareTo(new BigDecimal("50000.00")));
        verify(walletService).credit(USER_ID, new BigDecimal("50000.00"), "PAYMENT", PAYMENT_ID,
                "Wallet credit from approved payment " + PAYMENT_ID);
    }

    @Test
    @DisplayName("a confirmed capture can recover a locally rejected payment")
    void confirmedCaptureAfterRejectionIsNotDiscarded() {
        payment.reject("local verification attempt failed");
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "late-capture", "Verified"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(result.accepted());
        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        verify(walletService).credit(USER_ID, new BigDecimal("50000.00"), "PAYMENT", PAYMENT_ID,
                "Wallet credit from approved payment " + PAYMENT_ID);
    }

    @Test
    @DisplayName("duplicate callback after full refund is acknowledged without re-credit")
    void duplicateCallbackAfterRefundDoesNotReprocessCapture() {
        payment.approve(null, "captured", TestFixtures.NOW);
        payment.reserveRefund(new BigDecimal("50000.00"));
        payment.completeRefund(new BigDecimal("50000.00"));
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "captured", "Verified"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "true"));

        assertTrue(result.accepted());
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
        verify(logRepository, never()).save(any(PaymentLog.class));
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
        verify(appointmentAllocationService, never()).allocate(any());
    }

    @Test
    @DisplayName("refund capacity is zero until a full capture is recorded")
    void pendingPaymentCannotReserveRefund() {
        assertThrows(IllegalArgumentException.class,
                () -> payment.reserveRefund(new BigDecimal("1.00")));
    }

    @Test
    @DisplayName("manual approval requires an administrator and pending state")
    void manualApprovalRejectsTerminalState() {
        payment.reject("previously rejected");
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));

        assertThrows(ConflictException.class, () -> paymentService.approveManually(PAYMENT_ID, 99L));
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("admin cannot manually approve or credit a wallet top-up")
    void manualApprovalRejectsWalletTopUpWithoutCaptureOrCredit() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(userRepository.findById(99L)).thenReturn(Optional.of(TestFixtures.user(99L, RoleName.ADMIN)));

        assertThrows(ConflictException.class, () -> paymentService.approveManually(PAYMENT_ID, 99L));

        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertEquals(0, payment.getCapturedAmount().compareTo(BigDecimal.ZERO));
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
        verify(paymentRepository, never()).save(payment);
    }

    @Test
    @DisplayName("manual admin rejection records a reason without crediting the wallet")
    void manualRejectionLogsReason() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(userRepository.findById(99L)).thenReturn(Optional.of(TestFixtures.user(99L, RoleName.ADMIN)));

        var response = paymentService.rejectManually(PAYMENT_ID, 99L, "Reference mismatch");

        assertEquals(PaymentStatus.REJECTED, response.status());
        assertEquals("Reference mismatch", response.rejectionReason());
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
        verify(logRepository).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("owner cancellation transitions a pending payment and writes a log")
    void ownerCancellationIsLogged() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));

        var response = paymentService.cancelPending(PAYMENT_ID, USER_ID);

        assertEquals(PaymentStatus.CANCELED, response.status());
        verify(logRepository).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("expiry is a logged terminal transition and repeated expiry is harmless")
    void expiryIsIdempotentForTerminalPayments() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        paymentService.expirePending(PAYMENT_ID);
        assertEquals(PaymentStatus.EXPIRED, payment.getStatus());
        verify(logRepository).save(any(PaymentLog.class));

        paymentService.expirePending(PAYMENT_ID);
        verify(logRepository).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("wallet credit failure propagates from the verified callback transaction")
    void walletCreditFailurePropagatesFromVerifiedCallback() {
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, true, "gateway-ref", "Verified"));
        doThrow(new IllegalStateException("ledger insert failed")).when(walletService)
                .credit(USER_ID, new BigDecimal("50000.00"), "PAYMENT", PAYMENT_ID,
                        "Wallet credit from approved payment " + PAYMENT_ID);

        assertThrows(IllegalStateException.class,
                () -> paymentService.processCallback(PAYMENT_ID,
                        java.util.Map.of("authority", AUTHORITY, "success", "true")));
    }

    @Test
    @DisplayName("unknown callback references return the same generic acknowledgement")
    void unknownCallbackDoesNotRevealPaymentExistence() {
        when(paymentRepository.findForCallbackById(999L)).thenReturn(Optional.empty());

        var result = paymentService.processCallback(999L,
                java.util.Map.of("authority", "anything", "success", "true"));

        assertFalse(result.accepted());
        verify(gateway, never()).verify(any(), anyMap());
    }

    @Test
    @DisplayName("owner-scoped lookup hides another user's payment")
    void ownerCannotReadAnotherUsersPayment() {
        when(paymentRepository.findByIdAndUserId(PAYMENT_ID, 77L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> paymentService.getPayment(PAYMENT_ID, 77L, false));
    }
}
