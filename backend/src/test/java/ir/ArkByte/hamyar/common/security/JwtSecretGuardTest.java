package ir.ArkByte.hamyar.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class JwtSecretGuardTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(JwtSecretGuard.class);

    @Test
    void productionProfileCreatesTheGuardAndRequiresAValidExternalSecret() {
        contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("hamyar.auth.jwt-secret=external-production-test-secret-0123456789")
                .run(context -> assertThat(context).hasSingleBean(JwtSecretGuard.class));
    }

    @Test
    void nonProductionProfileDoesNotCreateTheGuard() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(JwtSecretGuard.class));
    }

    @Test
    void productionProfileRejectsAMissingSecret() {
        contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void productionProfileRejectsTheLocalComposeFallback() {
        contextRunner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("hamyar.auth.jwt-secret="
                        + "local-only-change-this-secret-before-deploying-1234")
                .run(context -> assertThat(context).hasFailed());
    }
}