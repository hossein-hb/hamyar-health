package ir.ArkByte.hamyar.video.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Provider exclusivity at startup (D1). */
class VideoProviderConfigurationValidatorTest {

    private static final String JITSI_SECRET =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String JAAS_PRIVATE_KEY =
            "-----BEGIN PRIVATE KEY-----\nnot-a-real-key\n-----END PRIVATE KEY-----";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(JaasConfig.class, SelfHostedJitsiConfig.class,
                    VideoProviderConfigurationValidator.class);

    @Test
    @DisplayName("JaaS enabled and Self-hosted disabled starts")
    void jaasEnabledSelfHostedDisabledStarts() {
        runner.withPropertyValues(
                        "hamyar.jaas.enabled=true",
                        "hamyar.jitsi.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(VideoProviderConfigurationValidator.class);
                });
    }

    @Test
    @DisplayName("JaaS disabled and Self-hosted enabled starts")
    void jaasDisabledSelfHostedEnabledStarts() {
        runner.withPropertyValues(
                        "hamyar.jaas.enabled=false",
                        "hamyar.jitsi.enabled=true")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(VideoProviderConfigurationValidator.class);
                });
    }

    @Test
    @DisplayName("both providers disabled starts")
    void bothDisabledStarts() {
        runner.withPropertyValues(
                        "hamyar.jaas.enabled=false",
                        "hamyar.jitsi.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(VideoProviderConfigurationValidator.class);
                });
    }

    @Test
    @DisplayName("both providers enabled fails startup with a clear error and no credentials")
    void bothEnabledFails() {
        runner.withPropertyValues(
                        "hamyar.jaas.enabled=true",
                        "hamyar.jaas.private-key=" + JAAS_PRIVATE_KEY,
                        "hamyar.jitsi.enabled=true",
                        "hamyar.jitsi.app-secret=" + JITSI_SECRET)
                .run(context -> {
                    assertThat(context).hasFailed();
                    IllegalStateException failure = rootCause(context.getStartupFailure());
                    assertThat(failure.getMessage())
                            .contains("JAAS_ENABLED")
                            .contains("HAMYAR_JITSI_ENABLED")
                            .contains("cannot both be true")
                            .doesNotContain(JITSI_SECRET)
                            .doesNotContain(JAAS_PRIVATE_KEY);
                });
    }

    @Test
    @DisplayName("Self-hosted validation still rejects a missing domain independently")
    void selfHostedValidationStillWorks() {
        SelfHostedJitsiProperties properties = new SelfHostedJitsiProperties();
        properties.setEnabled(true);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                properties::validate);
        assertThat(failure.getMessage()).contains("HAMYAR_JITSI_DOMAIN");
    }

    @Test
    @DisplayName("JaaS validation still rejects a missing private key independently")
    void jaasValidationStillWorks() {
        JaasProperties properties = new JaasProperties();
        properties.setEnabled(true);
        properties.setAppId("vpaas-magic-cookie-test");
        properties.setApiKeyId("vpaas-magic-cookie-test/4f4910");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new ir.ArkByte.hamyar.video.service.JaasTokenIssuer(properties,
                        tools.jackson.databind.json.JsonMapper.builder().build()));
        assertThat(failure.getMessage()).contains("JAAS_PRIVATE_KEY");
    }

    private static IllegalStateException rootCause(Throwable failure) {
        Throwable root = failure;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        assertThat(root).isInstanceOf(IllegalStateException.class);
        return (IllegalStateException) root;
    }
}
