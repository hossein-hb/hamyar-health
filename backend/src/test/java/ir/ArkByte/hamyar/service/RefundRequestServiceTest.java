package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;
import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.doctor.domain.Doctor;
import ir.ArkByte.hamyar.payment.domain.CommissionPolicy;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentFundingSource;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.domain.RefundRequest;
import ir.ArkByte.hamyar.payment.domain.RefundRequestEvent;
import ir.ArkByte.hamyar.payment.domain.RefundRequestStatus;
import ir.ArkByte.hamyar.payment.domain.RefundStatus;
import ir.ArkByte.hamyar.payment.domain.RefundTransaction;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.repository.RefundRequestEventRepository;
import ir.ArkByte.hamyar.payment.repository.RefundRequestRepository;
import ir.ArkByte.hamyar.payment.repository.RefundTransactionRepository;
import ir.ArkByte.hamyar.payment.service.CancellationFinancialLedgerService;
import ir.ArkByte.hamyar.payment.service.RefundRequestService;
import ir.ArkByte.hamyar.payment.service.RefundRequestStateService;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.user.domain.User;
import ir.ArkByte.hamyar.user.repository.UserRepository;
import ir.ArkByte.hamyar.wallet.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RefundRequestServiceTest {

    private static final Instant NOW = Instant.parse("2027-01-01T10:00:00Z");
    private static final long PATIENT_ID = 10L;
    private static final long ADMIN_ID = 99L;
    private static final long PAYMENT_ID = 501L;
    private static final long REQUEST_ID = 801L;

    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final RefundTransactionRepository refunds = mock(RefundTransactionRepository.class);
    private final RefundRequestRepository requests = mock(RefundRequestRepository.class);
    private final RefundRequestEventRepository events = mock(RefundRequestEventRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final WalletService walletService = mock(WalletService.class);
    private final CancellationFinancialLedgerService ledgers =
            mock(CancellationFinancialLedgerService.class);
    private final PaymentGateway gateway = mock(PaymentGateway.class);

    private final List<RefundRequestEvent> recordedEvents = new ArrayList<>();
    private RefundTransaction savedRefund;
    private User patient;
    private User admin;
    private Payment gatewayPayment;
    private RefundRequestService service;

    @BeforeEach
    void setUp() {
        patient = TestFixtures.user(PATIENT_ID, RoleName.PATIENT);
        admin = TestFixtures.user(ADMIN_ID, RoleName.ADMIN);
        when(users.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(requests.saveAndFlush(any(RefundRequest.class))).thenAnswer(invocation -> {
            RefundRequest request = invocation.getArgument(0);
            if (request.getId() == null) {
                TestFixtures.setField(request, "id", REQUEST_ID);
            }
            return request;
        });
        when(requests.save(any(RefundRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(events.save(any(RefundRequestEvent.class))).thenAnswer(invocation -> {
            RefundRequestEvent event = invocation.getArgument(0);
            TestFixtures.setField(event, "id", (long) (recordedEvents.size() + 1));
            recordedEvents.add(event);
            return event;
        });
        when(refunds.saveAndFlush(any(RefundTransaction.class))).thenAnswer(invocation -> {
            RefundTransaction refund = invocation.getArgument(0);
            if (refund.getId() == null) {
                TestFixtures.setField(refund, "id", 901L);
            }
            savedRefund = refund;
            return refund;
        });
        when(refunds.save(any(RefundTransaction.class))).thenAnswer(invocation -> {
            RefundTransaction refund = invocation.getArgument(0);
            if (refund.getId() == null) {
                TestFixtures.setField(refund, "id", 901L);
            }
            savedRefund = refund;
            return refund;
        });
        when(refunds.findByRefundRequestId(anyLong()))
                .thenAnswer(invocation -> Optional.ofNullable(savedRefund));
        when(refunds.findByRefundRequestIdForUpdate(anyLong()))
                .thenAnswer(invocation -> Optional.ofNullable(savedRefund));

        gatewayPayment = buildPayment(PaymentFundingSource.GATEWAY, PAYMENT_ID);
        stubPayment(gatewayPayment);
        service = new RefundRequestService(payments, refunds, requests, events, users,
                walletService, ledgers, gateway, new RefundRequestStateService(events),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createStoresPendingRequestForOwnerWithoutExecutingRefund() {
        var response = service.create(PATIENT_ID, PAYMENT_ID, new BigDecimal("100000"),
                "  درخواست استرداد  ", " key-1 ");

        assertEquals(REQUEST_ID, response.id());
        assertEquals(RefundRequestStatus.PENDING_REVIEW, response.status());
        assertEquals(new BigDecimal("100000.00"), response.amount());
        assertEquals("درخواست استرداد", response.reason());
        assertEquals(601L, response.appointmentId());
        assertEquals(BigDecimal.ZERO.setScale(2), gatewayPayment.getRefundReservedAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), gatewayPayment.getAmountRefunded());
        assertEquals(1, recordedEvents.size());
        assertEquals(RefundRequestStatus.PENDING_REVIEW, recordedEvents.get(0).getToStatus());
        assertNull(recordedEvents.get(0).getFromStatus());
        assertEquals("PATIENT:10", recordedEvents.get(0).getActorLabel());
        verify(refunds, never()).saveAndFlush(any());
        verify(ledgers, never()).finalizeRefundRequest(any(), any());
    }

    @Test
    void createRejectsForeignPaymentWithoutRevealingIt() {
        assertThrows(ResourceNotFoundException.class, () -> service.create(11L, PAYMENT_ID,
                new BigDecimal("100000.00"), "دلیل", "key-1"));

        verify(requests, never()).saveAndFlush(any());
        verify(events, never()).save(any());
    }

    @Test
    void createRejectsAmountAboveRefundablePayment() {
        assertThrows(BusinessRuleViolationException.class, () -> service.create(PATIENT_ID,
                PAYMENT_ID, new BigDecimal("400000.01"), "دلیل", "key-1"));

        verify(requests, never()).saveAndFlush(any());
    }

    @Test
    void createRequiresIdempotencyKeyAndReplaysSameRequest() {
        assertThrows(BusinessRuleViolationException.class, () -> service.create(PATIENT_ID,
                PAYMENT_ID, new BigDecimal("100000.00"), "دلیل", " "));

        RefundRequest existing = requestFor(gatewayPayment, REQUEST_ID, new BigDecimal("100000.00"),
                "دلیل", "key-1");
        when(requests.findByRequesterIdAndIdempotencyKey(PATIENT_ID, "key-1"))
                .thenReturn(Optional.of(existing));

        var replay = service.create(PATIENT_ID, PAYMENT_ID, new BigDecimal("100000.00"),
                "دلیل", "key-1");

        assertEquals(REQUEST_ID, replay.id());
        assertEquals(RefundRequestStatus.PENDING_REVIEW, replay.status());
        verify(requests, never()).saveAndFlush(any());
        verify(events, never()).save(any());
    }

    @Test
    void createRejectsCancelledAppointment() {
        gatewayPayment.getAppointment().setStatus(
                ir.ArkByte.hamyar.appointment.domain.AppointmentStatus.CANCELLED);

        assertThrows(ConflictException.class, () -> service.create(PATIENT_ID, PAYMENT_ID,
                new BigDecimal("100000.00"), "دلیل", "key-cancelled"));

        verify(requests, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsDuplicateOpenRequestForSamePayment() {
        when(requests.existsByPaymentIdAndStatusIn(eq(PAYMENT_ID), any())).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.create(PATIENT_ID, PAYMENT_ID,
                new BigDecimal("100000.00"), "دلیل", "key-2"));

        verify(requests, never()).saveAndFlush(any());
    }

    @Test
    void rejectRecordsDecisionWithoutChangingPaymentOrLedgers() {
        RefundRequest pending = stubPendingRequest(gatewayPayment, REQUEST_ID,
                new BigDecimal("100000.00"));

        var response = service.reject(ADMIN_ID, REQUEST_ID, "  سند کافی نیست ");

        assertEquals(RefundRequestStatus.REJECTED, pending.getStatus());
        assertEquals(ADMIN_ID, pending.getReviewer().getId());
        assertEquals("سند کافی نیست", pending.getDecisionReason());
        assertEquals(NOW, pending.getDecidedAt());
        assertEquals(RefundRequestStatus.REJECTED, response.status());
        assertEquals(BigDecimal.ZERO.setScale(2), gatewayPayment.getRefundReservedAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), gatewayPayment.getAmountRefunded());
        assertEquals(1, recordedEvents.size());
        assertEquals(RefundRequestStatus.REJECTED, recordedEvents.get(0).getToStatus());
        assertEquals("ADMIN:99", recordedEvents.get(0).getActorLabel());
        verify(refunds, never()).saveAndFlush(any());
        verify(ledgers, never()).finalizeRefundRequest(any(), any());
    }

    @Test
    void secondDecisionOnAlreadyReviewedRequestIsRejectedAsConflict() {
        RefundRequest decided = stubPendingRequest(gatewayPayment, REQUEST_ID,
                new BigDecimal("100000.00"));
        decided.reject(admin, "قبلاً رد شده", NOW.minusSeconds(60));

        assertThrows(ConflictException.class, () -> service.approve(ADMIN_ID, REQUEST_ID, "تأیید"));
        assertThrows(ConflictException.class, () -> service.reject(ADMIN_ID, REQUEST_ID, "رد مجدد"));

        verify(refunds, never()).saveAndFlush(any());
    }

    @Test
    void approveAutomatedGatewayReservesAndQueuesButNeverCompletesEarly() {
        when(gateway.supportsAutomatedRefunds()).thenReturn(true);
        RefundRequest pending = stubPendingRequest(gatewayPayment, REQUEST_ID,
                new BigDecimal("100000.00"));

        var response = service.approve(ADMIN_ID, REQUEST_ID, "تأیید شد");

        assertEquals(RefundRequestStatus.APPROVED, pending.getStatus());
        assertEquals("SIMULATED", pending.getExecutionMode());
        assertEquals(RefundRequestStatus.APPROVED, response.status());
        assertEquals(new BigDecimal("100000.00"), gatewayPayment.getRefundReservedAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), gatewayPayment.getAmountRefunded());
        assertEquals(PaymentStatus.APPROVED, gatewayPayment.getStatus());
        assertEquals("SIMULATED", savedRefund.getExecutionMode());
        assertEquals(RefundStatus.PENDING, savedRefund.getStatus());
        assertEquals(REQUEST_ID, savedRefund.getRefundRequest().getId());
        assertEquals(1, recordedEvents.size());
        assertEquals(RefundRequestStatus.APPROVED, recordedEvents.get(0).getToStatus());
        verify(ledgers, never()).finalizeRefundRequest(any(), any());
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
    }

    @Test
    void approveUnsupportedProviderEntersManualProcessingAndManualCompletionFinalizes() {
        when(gateway.supportsAutomatedRefunds()).thenReturn(false);
        RefundRequest pending = stubPendingRequest(gatewayPayment, REQUEST_ID,
                new BigDecimal("100000.00"));

        var approved = service.approve(ADMIN_ID, REQUEST_ID, "تأیید شد");

        assertEquals(RefundRequestStatus.MANUAL_PROCESSING, approved.status());
        assertEquals("MANUAL", pending.getExecutionMode());
        assertEquals("MANUAL", savedRefund.getExecutionMode());
        assertEquals(RefundStatus.PENDING, savedRefund.getStatus());
        assertEquals(2, recordedEvents.size());
        assertEquals(RefundRequestStatus.MANUAL_PROCESSING, recordedEvents.get(1).getToStatus());
        verify(ledgers, never()).finalizeRefundRequest(any(), any());

        var completed = service.completeManual(ADMIN_ID, REQUEST_ID, " BANK-REF-77 ", "واریز شد");

        assertEquals(RefundRequestStatus.SUCCEEDED, completed.status());
        assertEquals(RefundRequestStatus.SUCCEEDED, pending.getStatus());
        assertEquals(RefundStatus.SUCCEEDED, savedRefund.getStatus());
        assertEquals("BANK-REF-77", savedRefund.getGatewayReference());
        assertEquals(new BigDecimal("100000.00"), gatewayPayment.getAmountRefunded());
        assertEquals(BigDecimal.ZERO.setScale(2), gatewayPayment.getRefundReservedAmount());
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, gatewayPayment.getStatus());
        verify(ledgers).finalizeRefundRequest(gatewayPayment, pending);
        assertEquals(3, recordedEvents.size());
        assertEquals(RefundRequestStatus.SUCCEEDED, recordedEvents.get(2).getToStatus());
        assertEquals("ADMIN:99", recordedEvents.get(2).getActorLabel());
    }

    @Test
    void approveWalletFundedPaymentCreditsWalletAndCompletesAtomically() {
        Payment walletPayment = buildPayment(PaymentFundingSource.WALLET, 502L);
        stubPayment(walletPayment);
        RefundRequest pending = stubPendingRequest(walletPayment, 802L,
                new BigDecimal("100000.00"));

        var response = service.approve(ADMIN_ID, 802L, "تأیید شد");

        assertEquals(RefundRequestStatus.SUCCEEDED, response.status());
        assertEquals("WALLET", response.executionMode());
        assertEquals(RefundStatus.SUCCEEDED, savedRefund.getStatus());
        assertEquals("WALLET", savedRefund.getExecutionMode());
        assertNull(savedRefund.getGatewayReference());
        assertEquals(new BigDecimal("100000.00"), walletPayment.getAmountRefunded());
        assertEquals(BigDecimal.ZERO.setScale(2), walletPayment.getRefundReservedAmount());
        assertEquals(PaymentStatus.PARTIALLY_REFUNDED, walletPayment.getStatus());
        verify(walletService).lockWalletForUpdate(PATIENT_ID);
        verify(walletService).credit(eq(PATIENT_ID), eq(new BigDecimal("100000.00")),
                eq("REFUND_REQUEST"), eq(802L), any());
        verify(ledgers).finalizeRefundRequest(walletPayment, pending);
        assertEquals(2, recordedEvents.size());
        assertEquals(RefundRequestStatus.SUCCEEDED, recordedEvents.get(1).getToStatus());
    }

    @Test
    void approveRevalidatesRefundableAmountAfterAnotherReservation() {
        RefundRequest pending = stubPendingRequest(gatewayPayment, REQUEST_ID,
                new BigDecimal("350000.00"));
        gatewayPayment.reserveRefund(new BigDecimal("100000.00"));

        assertThrows(BusinessRuleViolationException.class,
                () -> service.approve(ADMIN_ID, REQUEST_ID, "تأیید"));

        assertEquals(RefundRequestStatus.PENDING_REVIEW, pending.getStatus());
        verify(refunds, never()).saveAndFlush(any());
    }

    private Payment buildPayment(PaymentFundingSource source, long id) {
        Doctor doctor = TestFixtures.doctor(33L, TestFixtures.user(22L, RoleName.DOCTOR),
                TestFixtures.specialty(3, "Cardiology"));
        Appointment appointment = TestFixtures.appointment(601L, patient, doctor,
                TestFixtures.slot(44L, doctor), null);
        CommissionPolicy commission = new CommissionPolicy(1L, new BigDecimal("10.00"), admin);
        Payment payment = new Payment(patient, new BigDecimal("400000.00"), "Appointment payment",
                source == PaymentFundingSource.WALLET ? "INTERNAL_WALLET" : "MOCK", appointment,
                doctor, commission, new BigDecimal("10.00"), new BigDecimal("360000.00"),
                new BigDecimal("40000.00"), source);
        TestFixtures.setField(payment, "id", id);
        payment.approve(null, source == PaymentFundingSource.WALLET ? null : "REF-1",
                NOW.minusSeconds(60));
        return payment;
    }

    private void stubPayment(Payment payment) {
        when(payments.findByIdForUpdate(payment.getId())).thenReturn(Optional.of(payment));
    }

    private RefundRequest requestFor(Payment payment, long id, BigDecimal amount, String reason,
                                     String key) {
        RefundRequest request = new RefundRequest(payment, patient, amount, reason, key);
        TestFixtures.setField(request, "id", id);
        return request;
    }

    private RefundRequest stubPendingRequest(Payment payment, long id, BigDecimal amount) {
        RefundRequest request = requestFor(payment, id, amount, "دلیل", "key-" + id);
        when(requests.findById(id)).thenReturn(Optional.of(request));
        when(requests.findByIdForUpdate(id)).thenReturn(Optional.of(request));
        return request;
    }
}
