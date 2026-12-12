package ir.ArkByte.hamyar.support;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * A throw-away RSA key pair for the JaaS tests. It is generated once per test JVM and exists only in
 * memory: no real JaaS credential ever reaches the test sources.
 */
public final class TestJaasKeys {

    private static final String LINE_BREAK = "\n";

    private static KeyPair keyPair;

    private TestJaasKeys() {
    }

    public static synchronized KeyPair keyPair() {
        if (keyPair == null) {
            try {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                keyPair = generator.generateKeyPair();
            } catch (NoSuchAlgorithmException exception) {
                throw new IllegalStateException("RSA is not available", exception);
            }
        }
        return keyPair;
    }

    /** The private half as the PKCS#8 PEM the operator would copy from the JaaS console. */
    public static String pem() {
        String body = Base64.getMimeEncoder(64, LINE_BREAK.getBytes(java.nio.charset.StandardCharsets.US_ASCII))
                .encodeToString(keyPair().getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----" + LINE_BREAK + body + LINE_BREAK
                + "-----END PRIVATE KEY-----";
    }

    /** The same PEM as one line, with the line breaks escaped as {@code \n}. */
    public static String singleLinePem() {
        return pem().replace(LINE_BREAK, "\\n");
    }
}
