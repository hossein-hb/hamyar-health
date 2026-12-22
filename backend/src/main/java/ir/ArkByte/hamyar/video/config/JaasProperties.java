package ir.ArkByte.hamyar.video.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JaaS (Jitsi as a Service) settings of the video visits; prefix {@code hamyar.jaas}.
 *
 * <p>JaaS is the only meeting provider. The signer refuses to start when the feature is enabled
 * without the App ID, the API key id ({@code kid}) and the PKCS#8 private key. Enabling or disabling
 * JaaS does not change whether persisted session information can be retrieved:
 * {@code GET /appointments/{id}/session} still answers 200 with the stored session data and null
 * {@code joinUrl} and {@code meeting} when the feature is disabled, and the link endpoint can store
 * a link without exposing it as a joinable meeting. Only an enabled JaaS configuration produces a
 * usable meeting connection. No value here is ever written to a response except the App ID and the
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

    /**
     * Attempts one stored event gets before it ends as {@code FAILED}. A claim counts as an attempt, so
     * a worker that dies mid-flight also spends one and a poison event cannot loop forever.
     */
    private int webhookProcessingMaxAttempts = 5;

    /**
     * How long a claim may stay {@code PROCESSING} before another worker takes it back. It must be
     * longer than one attempt normally needs, or a slow handler would be processed twice.
     */
    private long webhookProcessingClaimLeaseSeconds = 300;

    /** Base of the exponential back-off between attempts, in seconds. */
    private long webhookProcessingRetryBaseSeconds = 30;

    /** Largest number of due events one poll takes. */
    private int webhookProcessingBatchSize = 50;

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

    public int getWebhookProcessingMaxAttempts() {
        return webhookProcessingMaxAttempts;
    }

    public void setWebhookProcessingMaxAttempts(int webhookProcessingMaxAttempts) {
        this.webhookProcessingMaxAttempts = Math.max(1, webhookProcessingMaxAttempts);
    }

    public long getWebhookProcessingClaimLeaseSeconds() {
        return webhookProcessingClaimLeaseSeconds;
    }

    public void setWebhookProcessingClaimLeaseSeconds(long webhookProcessingClaimLeaseSeconds) {
        this.webhookProcessingClaimLeaseSeconds = Math.max(1, webhookProcessingClaimLeaseSeconds);
    }

    public long getWebhookProcessingRetryBaseSeconds() {
        return webhookProcessingRetryBaseSeconds;
    }

    public void setWebhookProcessingRetryBaseSeconds(long webhookProcessingRetryBaseSeconds) {
        this.webhookProcessingRetryBaseSeconds = Math.max(0, webhookProcessingRetryBaseSeconds);
    }

    public int getWebhookProcessingBatchSize() {
        return webhookProcessingBatchSize;
    }

    public void setWebhookProcessingBatchSize(int webhookProcessingBatchSize) {
        this.webhookProcessingBatchSize = Math.max(1, webhookProcessingBatchSize);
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
