package ir.ArkByte.hamyar.payment.gateway;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;


import ir.ArkByte.hamyar.payment.domain.Payment;
import org.springframework.web.util.UriComponentsBuilder;

/** Simulated gateway with no network calls; this is not a banking integration. */
public class MockPaymentGateway implements PaymentGateway {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final String callbackBaseUrl;

    public MockPaymentGateway(String callbackBaseUrl) {
        this.callbackBaseUrl = validateCallbackBaseUrl(callbackBaseUrl);
    }

    private static String validateCallbackBaseUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("Mock payment callback base URL must be configured");
        }
        String value = rawUrl.trim();
        final URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Mock payment callback base URL is malformed", exception);
        }
        String scheme = uri.getScheme();
        if (!uri.isAbsolute() || uri.getHost() == null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                || (uri.getPort() != -1 && (uri.getPort() < 1 || uri.getPort() > 65_535))
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException(
                    "Mock payment callback base URL must be an absolute HTTP(S) URL without credentials, query, or fragment");
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    @Override
    public String gatewayName() {
        return "MOCK";
    }

    @Override
    public boolean supportsAutomatedRefunds() {
        return true;
    }

    @Override
    public PaymentInitResult initiate(Payment payment) {
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String authority = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        String gatewayUrl = UriComponentsBuilder.fromUriString(callbackBaseUrl)
                .path("/payments/callback")
                .queryParam("paymentId", payment.getId())
                .queryParam("authority", authority)
                .queryParam("success", "true")
                .build()
                .encode()
                .toUriString();
        return new PaymentInitResult(authority, null, gatewayUrl);
    }

    @Override
    public PaymentVerifyResult verify(Payment payment, Map<String, String> callbackParams) {
        String callbackAuthority = callbackParams.get("authority");
        if (payment.getAuthority() == null || callbackAuthority == null
                || !MessageDigest.isEqual(payment.getAuthority().getBytes(StandardCharsets.UTF_8),
                        callbackAuthority.getBytes(StandardCharsets.UTF_8))) {
            return new PaymentVerifyResult(false, false, null, "Invalid payment authority.");
        }
        String success = callbackParams.get("success");
        if (!"true".equalsIgnoreCase(success) && !"false".equalsIgnoreCase(success)) {
            return new PaymentVerifyResult(false, false, null, "Invalid payment result.");
        }
        boolean approved = "true".equalsIgnoreCase(success);
        String gatewayReference = payment.getAuthority();
        return new PaymentVerifyResult(true, approved, gatewayReference,
                approved ? "Mock gateway verified the payment." : "Mock gateway reported failure.");
    }


    @Override
    public RefundResult refund(Payment payment, BigDecimal amount, String idempotencyKey) {
        if (amount == null || amount.signum() <= 0 || idempotencyKey == null || idempotencyKey.isBlank()) {
            return new RefundResult(false, null, "INVALID_REQUEST",
                    "Mock refund requires a positive amount and idempotency key.", true);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(idempotencyKey.getBytes(StandardCharsets.UTF_8));
            String reference = "MOCK-REFUND-" + payment.getId() + "-"
                    + HexFormat.of().formatHex(digest, 0, 8);
            return new RefundResult(true, reference, null,
                    "Simulated refund confirmed by Mock gateway; no money was transferred.", true);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
