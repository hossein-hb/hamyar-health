package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
import java.util.Optional;

import ir.ArkByte.hamyar.common.exception.ConflictException;
import ir.ArkByte.hamyar.common.exception.ResourceNotFoundException;
import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.domain.PaymentLog;
import ir.ArkByte.hamyar.payment.domain.PaymentStatus;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentInitResult;
import ir.ArkByte.hamyar.payment.gateway.PaymentVerifyResult;
import ir.ArkByte.hamyar.payment.mapper.PaymentMapper;
import ir.ArkByte.hamyar.payment.repository.PaymentLogRepository;
import ir.ArkByte.hamyar.payment.repository.PaymentRepository;
import ir.ArkByte.hamyar.payment.service.PaymentService;
import ir.ArkByte.hamyar.support.TestFixtures;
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

    private PaymentService paymentService;
    private User user;
    private Payment payment;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(paymentRepository, logRepository, userRepository,
                walletService, new PaymentMapper(), gateway,
                Clock.fixed(TestFixtures.NOW, ZoneOffset.UTC));
        user = TestFixtures.user(USER_ID, RoleName.PATIENT);
        payment = new Payment(user, new BigDecimal("50000.00"), "Wallet top-up", "MOCK");
        TestFixtures.setField(payment, "id", PAYMENT_ID);
        payment.applyGatewayInit(AUTHORITY, null, "/payments/callback");
        lenient().when(logRepository.save(any(PaymentLog.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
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
    @DisplayName("failed callback rejects payment without crediting the wallet")
    void failedCallbackDoesNotCredit() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gateway.verify(eq(payment), anyMap()))
                .thenReturn(new PaymentVerifyResult(true, false, AUTHORITY, "Gateway reported failure"));

        var result = paymentService.processCallback(PAYMENT_ID,
                java.util.Map.of("authority", AUTHORITY, "success", "false"));

        assertTrue(result.accepted());
        assertEquals(PaymentStatus.REJECTED, payment.getStatus());
        verify(walletService, never()).credit(any(), any(), any(), any(), any());
        verify(logRepository, org.mockito.Mockito.times(3)).save(any(PaymentLog.class));
    }

    @Test
    @DisplayName("an invalid authority cannot approve a pending payment")
    void invalidAuthorityCannotApprove() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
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
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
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
    @DisplayName("manual admin approval credits and records the approving admin")
    void manualApprovalCreditsWallet() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        User admin = TestFixtures.user(99L, RoleName.ADMIN);
        when(userRepository.findById(99L)).thenReturn(Optional.of(admin));

        var response = paymentService.approveManually(PAYMENT_ID, 99L);

        assertEquals(PaymentStatus.APPROVED, response.status());
        assertEquals(99L, response.approvedByUserId());
        assertThrows(ConflictException.class,
                () -> paymentService.approveManually(PAYMENT_ID, 99L));
        verify(walletService).credit(USER_ID, new BigDecimal("50000.00"), "PAYMENT", PAYMENT_ID,
                "Wallet credit from approved payment " + PAYMENT_ID);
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
    @DisplayName("wallet credit failure propagates so the enclosing approval transaction can roll back")
    void walletCreditFailurePropagatesFromApproval() {
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(userRepository.findById(99L)).thenReturn(Optional.of(TestFixtures.user(99L, RoleName.ADMIN)));
        doThrow(new IllegalStateException("ledger insert failed")).when(walletService)
                .credit(USER_ID, new BigDecimal("50000.00"), "PAYMENT", PAYMENT_ID,
                        "Wallet credit from approved payment " + PAYMENT_ID);

        assertThrows(IllegalStateException.class,
                () -> paymentService.approveManually(PAYMENT_ID, 99L));
    }

    @Test
    @DisplayName("unknown callback references return the same generic acknowledgement")
    void unknownCallbackDoesNotRevealPaymentExistence() {
        when(paymentRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());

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
