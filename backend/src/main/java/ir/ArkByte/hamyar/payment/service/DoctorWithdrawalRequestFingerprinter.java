package ir.ArkByte.hamyar.payment.service;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Stores a keyed digest for retry comparison without persisting bank details. */
@Component
public final class DoctorWithdrawalRequestFingerprinter {

    private static final String ALGORITHM = "HmacSHA256";
    private static final byte[] DOMAIN = "hamyar:doctor-withdrawal:fingerprint-key:v1"
            .getBytes(StandardCharsets.UTF_8);
    private final SecretKeySpec key;

    public DoctorWithdrawalRequestFingerprinter(@Value("${hamyar.auth.jwt-secret}") String applicationSecret) {
        try {
            Mac derivation = Mac.getInstance(ALGORITHM);
            derivation.init(new SecretKeySpec(applicationSecret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            this.key = new SecretKeySpec(derivation.doFinal(DOMAIN), ALGORITHM);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Withdrawal request fingerprinting is unavailable", exception);
        }
    }

    public String fingerprint(BigDecimal amount, String cardNumber, String iban) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream data = new DataOutputStream(bytes)) {
                writePart(data, amount.setScale(2).toPlainString());
                writePart(data, cardNumber);
                writePart(data, iban);
            }
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(bytes.toByteArray()));
        } catch (GeneralSecurityException | IOException exception) {
            throw new IllegalStateException("Withdrawal request fingerprinting is unavailable", exception);
        }
    }

    private static void writePart(DataOutputStream data, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        data.writeInt(bytes.length);
        data.write(bytes);
    }
}
