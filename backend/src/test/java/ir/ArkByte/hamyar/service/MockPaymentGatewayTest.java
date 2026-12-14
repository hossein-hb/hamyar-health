package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Map;

import ir.ArkByte.hamyar.payment.domain.Payment;
import ir.ArkByte.hamyar.payment.gateway.MockPaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentInitResult;
import ir.ArkByte.hamyar.payment.gateway.PaymentVerifyResult;
import ir.ArkByte.hamyar.payment.gateway.RefundResult;
import ir.ArkByte.hamyar.support.TestFixtures;
import ir.ArkByte.hamyar.user.domain.RoleName;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MockPaymentGatewayTest {

    private final MockPaymentGateway gateway = new MockPaymentGateway("http://localhost:8080");

    @Test
    @DisplayName("mock initiation generates an unpredictable authority and simulated URL")
    void initiationCreatesAuthorityAndUrl() {
        Payment payment = new Payment(TestFixtures.user(1L, RoleName.PATIENT),
                new BigDecimal("50000.00"), "Top-up", "MOCK");
        TestFixtures.setField(payment, "id", 40L);

        PaymentInitResult result = gateway.initiate(payment);

        assertNotNull(result.authority());
        assertTrue(result.authority().length() >= 40);
        URI callback = URI.create(result.gatewayUrl());
        assertEquals("http", callback.getScheme());
        assertEquals("localhost", callback.getHost());
        assertEquals(8080, callback.getPort());
        assertEquals("/payments/callback", callback.getPath());
        assertTrue(callback.getQuery().contains("paymentId=40"));
        assertTrue(callback.getQuery().contains("authority=" + result.authority()));
        assertTrue(callback.getQuery().contains("success=true"));
    }

    @Test
    @DisplayName("custom callback base URL keeps its path prefix and appends the callback route")
    void customCallbackBaseUrlIsUsed() {
        MockPaymentGateway customGateway = new MockPaymentGateway(
                "https://payments.example.test/hamyar/");
        Payment payment = new Payment(TestFixtures.user(1L, RoleName.PATIENT),
                new BigDecimal("50000.00"), "Top-up", "MOCK");
        TestFixtures.setField(payment, "id", 41L);

        URI callback = URI.create(customGateway.initiate(payment).gatewayUrl());

        assertEquals("https", callback.getScheme());
        assertEquals("payments.example.test", callback.getHost());
        assertEquals("/hamyar/payments/callback", callback.getPath());
    }

    @Test
    @DisplayName("invalid or missing callback base URLs are rejected")
    void invalidCallbackBaseUrlIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MockPaymentGateway(" "));
        assertThrows(IllegalArgumentException.class,
                () -> new MockPaymentGateway("file:///tmp/callback"));
        assertThrows(IllegalArgumentException.class,
                () -> new MockPaymentGateway("https://gateway.example.test/callback?token=secret"));
        assertThrows(IllegalArgumentException.class,
                () -> new MockPaymentGateway("http://localhost:70000"));
    }

    @Test
    @DisplayName("mock refund returns an explicit simulated confirmation without claiming money transfer")
    void refundReturnsTypedSimulatedConfirmation() {
        Payment payment = new Payment(TestFixtures.user(1L, RoleName.PATIENT),
                new BigDecimal("50000.00"), "Top-up", "MOCK");
        TestFixtures.setField(payment, "id", 42L);

        RefundResult result = gateway.refund(payment, new BigDecimal("12000.00"), "refund-key-42");

        assertTrue(result.confirmed());
        assertTrue(result.simulated());
        assertTrue(result.reference().startsWith("MOCK-REFUND-42-"));
        assertTrue(result.message().contains("no money was transferred"));
    }

    @Test
    @DisplayName("mock refund rejects invalid requests without confirming them")
    void refundRejectsInvalidRequest() {
        Payment payment = new Payment(TestFixtures.user(1L, RoleName.PATIENT),
                new BigDecimal("50000.00"), "Top-up", "MOCK");

        RefundResult result = gateway.refund(payment, BigDecimal.ZERO, "");

        assertFalse(result.confirmed());
        assertTrue(result.simulated());
        assertEquals("INVALID_REQUEST", result.failureCode());
    }

    @Test
    @DisplayName("mock verification requires the exact authority as well as a success result")
    void verificationDoesNotTrustSuccessAlone() {
        Payment payment = new Payment(TestFixtures.user(1L, RoleName.PATIENT),
                new BigDecimal("50000.00"), "Top-up", "MOCK");
        payment.applyGatewayInit("secret-authority", null, "/payments/callback");

        PaymentVerifyResult tampered = gateway.verify(payment,
                Map.of("authority", "wrong", "success", "true"));
        PaymentVerifyResult verified = gateway.verify(payment,
                Map.of("authority", "secret-authority", "success", "true"));
        PaymentVerifyResult malformedResult = gateway.verify(payment,
                Map.of("authority", "secret-authority", "success", "yes"));

        assertFalse(tampered.authorityValid());
        assertFalse(tampered.successful());
        assertTrue(verified.authorityValid());
        assertTrue(verified.successful());
        assertFalse(malformedResult.authorityValid());
        assertFalse(malformedResult.successful());
    }
}
