package ir.ArkByte.hamyar.video.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JaaS (Jitsi as a Service) settings of the video visits; prefix {@code hamyar.jaas}.
 *
 * <p>The feature is off by default so an installation without JaaS credentials keeps the previous
 * behaviour: the session endpoint returns the stored join URL and signs nothing. Turning it on
 * requires the App ID, the API key id ({@code kid}) and the PKCS#8 private key; the signing service
 * refuses to start otherwise. No value here is ever written to a response except the App ID and the
 * public host, which the browser SDK needs.</p>
 */
@ConfigurationProperties(prefix = "hamyar.jaas")
public class JaasProperties {

    /** Public host every JaaS tenant uses; the browser SDK connects to it. */
    public static final String DEFAULT_DOMAIN = "8x8.vc";

    /** Turns token signing on; the operator enables it after the credentials are in place. */
    private boolean enabled;

    /** JaaS App ID, also the {@code sub} of every token. */
    private String appId = "";

    /** API key id of the uploaded key, sent as the {@code kid} header of every token. */
    private String apiKeyId = "";

    /** PKCS#8 RSA private key in PEM form; may carry its line breaks as {@code \n} escapes. */
    private String privateKey = "";

    /**
     * Lifetime of one signed token in seconds. It only matters for a join before the visit starts:
     * every token is also capped at 10 minutes past the end of the visit, so this value never makes
     * a token outlive its appointment. One hour covers a fetch at the start of the 15-minute early
     * window of a 30-minute visit, and the cap keeps the real lifetime at or below end+10 minutes.
     */
    private long jwtTtlSeconds = 3600;

    /** Host the browser SDK connects to. */
    private String domain = DEFAULT_DOMAIN;

    /**
     * Shared secret of the webhook endpoint, from the JaaS console ({@code whsec_...}). It signs the
     * deliveries, so it is only used by the verifier: never logged, never returned, never in a
     * response. Blank means the endpoint answers 503 instead of trusting anything.
     */
    private String webhookSecret = "";

    /**
     * Accepted difference between the signed timestamp and the server clock, in seconds. This is a
     * policy of this application: JaaS documents a signature check but no tolerance value.
     */
    private long webhookTimestampToleranceSeconds = 300;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getAppId() {
        return appId;
    }

    public void setAppId(String appId) {
        this.appId = appId == null ? "" : appId.trim();
    }

    public String getApiKeyId() {
        return apiKeyId;
    }

    public void setApiKeyId(String apiKeyId) {
        this.apiKeyId = apiKeyId == null ? "" : apiKeyId.trim();
    }

    public String getPrivateKey() {
        return privateKey;
    }

    public void setPrivateKey(String privateKey) {
        this.privateKey = privateKey == null ? "" : privateKey;
    }

    public long getJwtTtlSeconds() {
        return jwtTtlSeconds;
    }

    public void setJwtTtlSeconds(long jwtTtlSeconds) {
        this.jwtTtlSeconds = jwtTtlSeconds;
    }

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain == null || domain.isBlank() ? DEFAULT_DOMAIN : domain.trim();
    }

    public String getWebhookSecret() {
        return webhookSecret;
    }

    public void setWebhookSecret(String webhookSecret) {
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret.strip();
    }

    public long getWebhookTimestampToleranceSeconds() {
        return webhookTimestampToleranceSeconds;
    }

    public void setWebhookTimestampToleranceSeconds(long webhookTimestampToleranceSeconds) {
        this.webhookTimestampToleranceSeconds = webhookTimestampToleranceSeconds;
    }

    /** True only when a secret is in place; unsigned events are never accepted without one. */
    public boolean isWebhookConfigured() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    /** Public host with no scheme, as the browser SDK expects it. */
    public String publicDomain() {
        String host = domain == null || domain.isBlank() ? DEFAULT_DOMAIN : domain;
        return host.startsWith("https://") ? host.substring("https://".length()) : host;
    }

    /**
     * Base of a room URL, {@code https://<domain>/<appId>}. The App ID is part of the path so a
     * stored slot link stays a valid JaaS room URL without a second column.
     */
    public String roomBaseUrl() {
        String base = "https://" + publicDomain();
        return appId == null || appId.isBlank() ? base : base + "/" + appId;
    }
}
