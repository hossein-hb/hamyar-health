package ir.ArkByte.hamyar.video.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SelfHostedJitsiPropertiesTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    @DisplayName("self-hosted Jitsi is disabled by default and has no required credentials")
    void disabledByDefault() {
        SelfHostedJitsiProperties properties = new SelfHostedJitsiProperties();

        assertFalse(properties.isEnabled());
        assertEquals("", properties.getDomain());
        assertEquals("", properties.getAppId());
        assertEquals("", properties.getAppSecret());
        properties.validate();
    }

    @Test
    @DisplayName("the default token lifetime is one hour")
    void defaultTtlIsOneHour() {
        assertEquals(3600, new SelfHostedJitsiProperties().getTokenTtlSeconds());
    }

    @Test
    @DisplayName("properties bind under hamyar.jitsi and the context registers one bean")
    void bindingAndRegistrationWork() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(SelfHostedJitsiConfig.class)
                .withPropertyValues(
                        "hamyar.jitsi.enabled=true",
                        "hamyar.jitsi.domain=meet.example.test",
                        "hamyar.jitsi.app-id=hamyar",
                        "hamyar.jitsi.app-secret=" + SECRET,
                        "hamyar.jitsi.token-ttl-seconds=1800");

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(SelfHostedJitsiProperties.class);
            SelfHostedJitsiProperties properties =
                    context.getBean(SelfHostedJitsiProperties.class);
            assertTrue(properties.isEnabled());
            assertEquals("meet.example.test", properties.getDomain());
            assertEquals("hamyar", properties.getAppId());
            assertEquals(SECRET, properties.getAppSecret());
            assertEquals(1800, properties.getTokenTtlSeconds());
        });
    }

    @Test
    @DisplayName("a complete enabled configuration is valid")
    void validEnabledConfigurationIsAccepted() {
        SelfHostedJitsiProperties properties = validProperties();

        properties.validate();
    }

    @Test
    @DisplayName("a missing domain is rejected when enabled")
    void missingDomainRejected() {
        SelfHostedJitsiProperties properties = validProperties();
        properties.setDomain("");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                properties::validate);
        assertTrue(failure.getMessage().contains("HAMYAR_JITSI_DOMAIN"));
    }

    @Test
    @DisplayName("the domain must be a hostname only")
    void invalidDomainFormsRejected() {
        for (String domain : new String[] {"https://meet.example.test", "meet.example.test/",
                "meet.example.test/path", "meet.example.test:8443", "meet_example.test",
                "meet..example.test", "-meet.example.test"}) {
            SelfHostedJitsiProperties properties = validProperties();
            properties.setDomain(domain);

            assertThrows(IllegalStateException.class, properties::validate, domain);
        }
    }

    @Test
    @DisplayName("a missing App ID is rejected when enabled")
    void missingAppIdRejected() {
        SelfHostedJitsiProperties properties = validProperties();
        properties.setAppId("");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                properties::validate);
        assertTrue(failure.getMessage().contains("HAMYAR_JITSI_APP_ID"));
    }

    @Test
    @DisplayName("a missing secret is rejected when enabled")
    void missingSecretRejected() {
        SelfHostedJitsiProperties properties = validProperties();
        properties.setAppSecret("");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                properties::validate);
        assertTrue(failure.getMessage().contains("HAMYAR_JITSI_APP_SECRET"));
    }

    @Test
    @DisplayName("blank required values are rejected when enabled")
    void blankValuesRejected() {
        SelfHostedJitsiProperties blankDomain = validProperties();
        blankDomain.setDomain("   ");
        assertThrows(IllegalStateException.class, blankDomain::validate);

        SelfHostedJitsiProperties blankAppId = validProperties();
        blankAppId.setAppId("   ");
        assertThrows(IllegalStateException.class, blankAppId::validate);

        SelfHostedJitsiProperties blankSecret = validProperties();
        blankSecret.setAppSecret("   ");
        assertThrows(IllegalStateException.class, blankSecret::validate);
    }

    @Test
    @DisplayName("a secret shorter than 32 UTF-8 bytes is rejected when enabled")
    void shortSecretRejected() {
        SelfHostedJitsiProperties properties = validProperties();
        properties.setAppSecret("0123456789abcdef0123456789abcde");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                properties::validate);
        assertTrue(failure.getMessage().contains("32 UTF-8 bytes"));
    }

    @Test
    @DisplayName("a disabled configuration accepts an out-of-range TTL during binding")
    void disabledConfigurationBindsOutOfRangeTtl() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(SelfHostedJitsiConfig.class)
                .withPropertyValues(
                        "hamyar.jitsi.enabled=false",
                        "hamyar.jitsi.token-ttl-seconds=86401");

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            SelfHostedJitsiProperties properties =
                    context.getBean(SelfHostedJitsiProperties.class);
            assertFalse(properties.isEnabled());
            assertEquals("", properties.getDomain());
            assertEquals("", properties.getAppId());
            assertEquals("", properties.getAppSecret());
            assertEquals(86_401, properties.getTokenTtlSeconds());
            properties.validate();
        });
    }

    @Test
    @DisplayName("a disabled configuration accepts invalid TTL with missing credentials")
    void disabledConfigurationAcceptsInvalidTtlWithoutCredentials() {
        SelfHostedJitsiProperties properties = new SelfHostedJitsiProperties();
        properties.setEnabled(false);
        properties.setTokenTtlSeconds(0);

        assertFalse(properties.isEnabled());
        assertEquals("", properties.getDomain());
        assertEquals("", properties.getAppId());
        assertEquals("", properties.getAppSecret());
        assertEquals(0, properties.getTokenTtlSeconds());
        properties.validate();
    }

    @Test
    @DisplayName("an enabled configuration rejects a token lifetime below 60 seconds")
    void ttlBelowMinimumRejectedWhenEnabled() {
        SelfHostedJitsiProperties properties = validProperties();
        properties.setTokenTtlSeconds(59);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                properties::validate);
        assertTrue(failure.getMessage().contains("HAMYAR_JITSI_TOKEN_TTL"));
    }

    @Test
    @DisplayName("an enabled configuration rejects a token lifetime above 86400 seconds")
    void ttlAboveMaximumRejectedWhenEnabled() {
        SelfHostedJitsiProperties properties = validProperties();
        properties.setTokenTtlSeconds(86_401);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                properties::validate);
        assertTrue(failure.getMessage().contains("HAMYAR_JITSI_TOKEN_TTL"));
    }

    @Test
    @DisplayName("valid enabled token lifetime boundaries are accepted")
    void validTtlBoundariesAcceptedWhenEnabled() {
        SelfHostedJitsiProperties low = validProperties();
        low.setTokenTtlSeconds(60);
        low.validate();

        SelfHostedJitsiProperties high = validProperties();
        high.setTokenTtlSeconds(86_400);
        high.validate();
    }

    @Test
    @DisplayName("toString never exposes the secret")
    void toStringHidesTheSecret() {
        SelfHostedJitsiProperties properties = validProperties();

        assertFalse(properties.toString().contains(SECRET));
        assertTrue(properties.toString().contains("appSecret=***"));
    }

    @Test
    @DisplayName("validation errors never contain the secret")
    void validationMessagesHideTheSecret() {
        String shortSecret = "short-secret-value";
        SelfHostedJitsiProperties properties = validProperties();
        properties.setAppSecret(shortSecret);
        IllegalStateException shortFailure = assertThrows(IllegalStateException.class,
                properties::validate);
        assertFalse(shortFailure.getMessage().contains(shortSecret));

        SelfHostedJitsiProperties blankSecret = validProperties();
        blankSecret.setAppSecret("");
        IllegalStateException blankFailure = assertThrows(IllegalStateException.class,
                blankSecret::validate);
        assertFalse(blankFailure.getMessage().contains(SECRET));
    }

    @Test
    @DisplayName("Binder binds hamyar.jitsi keys")
    void binderBindsProperties() {
        SelfHostedJitsiProperties bound = new Binder(new MapConfigurationPropertySource(Map.of(
                "hamyar.jitsi.enabled", "true",
                "hamyar.jitsi.domain", "meet.example.test",
                "hamyar.jitsi.app-id", "hamyar",
                "hamyar.jitsi.app-secret", SECRET,
                "hamyar.jitsi.token-ttl-seconds", "900")))
                .bind("hamyar.jitsi", Bindable.of(SelfHostedJitsiProperties.class))
                .get();

        assertTrue(bound.isEnabled());
        assertEquals("meet.example.test", bound.getDomain());
        assertEquals("hamyar", bound.getAppId());
        assertEquals(SECRET, bound.getAppSecret());
        assertEquals(900, bound.getTokenTtlSeconds());
        bound.validate();
    }

    private static SelfHostedJitsiProperties validProperties() {
        SelfHostedJitsiProperties properties = new SelfHostedJitsiProperties();
        properties.setEnabled(true);
        properties.setDomain("meet.example.test");
        properties.setAppId("hamyar");
        properties.setAppSecret(SECRET);
        properties.setTokenTtlSeconds(1800);
        return properties;
    }
}
