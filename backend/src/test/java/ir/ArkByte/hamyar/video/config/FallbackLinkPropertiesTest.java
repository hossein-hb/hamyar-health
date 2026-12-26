package ir.ArkByte.hamyar.video.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class FallbackLinkPropertiesTest {

    @Test
    @DisplayName("the default expiration margin is ten minutes")
    void defaultsToTenMinutes() {
        FallbackLinkProperties properties = new FallbackLinkProperties();

        assertEquals(Duration.ofMinutes(10), properties.getExpirationMargin());
        assertEquals(Duration.ofMinutes(10), FallbackLinkProperties.DEFAULT_EXPIRATION_MARGIN);
    }

    @Test
    @DisplayName("an explicit expiration margin overrides the default")
    void explicitOverrideBinds() {
        FallbackLinkProperties bound = bind(Map.of(
                "hamyar.fallback-link.expiration-margin", "25m"));

        assertEquals(Duration.ofMinutes(25), bound.getExpirationMargin());
    }

    @Test
    @DisplayName("positive duration formats bind correctly")
    void positiveValuesBind() {
        assertEquals(Duration.ofSeconds(30), bind(Map.of(
                "hamyar.fallback-link.expiration-margin", "30s")).getExpirationMargin());
        assertEquals(Duration.ofHours(1), bind(Map.of(
                "hamyar.fallback-link.expiration-margin", "1h")).getExpirationMargin());
        assertEquals(Duration.ofMinutes(7), bind(Map.of(
                "hamyar.fallback-link.expiration-margin", "PT7M")).getExpirationMargin());
    }

    @Test
    @DisplayName("zero and negative expiration margins are rejected")
    void invalidValuesRejected() {
        FallbackLinkProperties properties = new FallbackLinkProperties();

        assertThrows(IllegalArgumentException.class, () -> properties.setExpirationMargin(null));
        assertThrows(IllegalArgumentException.class, () -> properties.setExpirationMargin(Duration.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> properties.setExpirationMargin(Duration.ofSeconds(-1)));

        assertThrows(RuntimeException.class, () -> bind(Map.of(
                "hamyar.fallback-link.expiration-margin", "0")));
        assertThrows(RuntimeException.class, () -> bind(Map.of(
                "hamyar.fallback-link.expiration-margin", "-5m")));
    }

    @Test
    @DisplayName("FallbackLinkConfig registers the properties with the application context")
    void registrationWorks() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(FallbackLinkConfig.class);

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(FallbackLinkProperties.class);
            assertThat(context.getBean(FallbackLinkProperties.class).getExpirationMargin())
                    .isEqualTo(Duration.ofMinutes(10));
        });

        runner.withPropertyValues("hamyar.fallback-link.expiration-margin=15m")
                .run(context -> assertThat(context.getBean(FallbackLinkProperties.class)
                        .getExpirationMargin())
                        .isEqualTo(Duration.ofMinutes(15)));

        runner.withPropertyValues("hamyar.fallback-link.expiration-margin=-1m")
                .run(context -> assertThat(context).hasFailed());
    }

    private static FallbackLinkProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.fallback-link", Bindable.of(FallbackLinkProperties.class))
                .get();
    }
}
