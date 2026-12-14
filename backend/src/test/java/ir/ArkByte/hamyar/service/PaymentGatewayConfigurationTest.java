package ir.ArkByte.hamyar.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.assertj.core.api.Assertions.assertThat;

import ir.ArkByte.hamyar.payment.gateway.MockPaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentGateway;
import ir.ArkByte.hamyar.payment.gateway.PaymentGatewayConfiguration;
import ir.ArkByte.hamyar.payment.gateway.UnavailableProductionPaymentGateway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class PaymentGatewayConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PaymentGatewayConfiguration.class,
                    UnavailableProductionPaymentGateway.class)
            .withPropertyValues("hamyar.payment.mock.callback-base-url=http://localhost:8080");

    @Test
    void devProfileActivatesMockGateway() {
        assertMockGateway("dev");
    }

    @Test
    void testProfileActivatesMockGateway() {
        assertMockGateway("test");
    }

    @Test
    void prodProfileUsesFailClosedGatewayInsteadOfMock() {
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .run(context -> {
                    assertFalse(context.containsBean("mockPaymentGateway"));
                    assertInstanceOf(UnavailableProductionPaymentGateway.class,
                            context.getBean(PaymentGateway.class));
                });
    }

    @Test
    void productionProfileDoesNotActivateMockGateway() {
        assertNoMockGateway("production");
    }

    @Test
    void stagingProfileDoesNotActivateMockGateway() {
        assertNoMockGateway("staging");
    }

    @Test
    void unknownProfileDoesNotActivateMockAndRequiredGatewayCausesStartupFailure() {
        runner.withUserConfiguration(RequiresGatewayConfiguration.class)
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("preview"))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseInstanceOf(org.springframework.beans.factory.NoSuchBeanDefinitionException.class);
                });
    }

    @Test
    void explicitOptInCannotActivateMockInProduction() {
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("hamyar.payment.mock.enabled=true")
                .run(context -> assertFalse(context.containsBean("mockPaymentGateway")));
    }

    @Test
    void productionConfigurationWithMockDisabledUsesOnlyFailClosedGateway() {
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("hamyar.payment.mock.enabled=false")
                .run(context -> {
                    assertFalse(context.containsBean("mockPaymentGateway"));
                    assertInstanceOf(UnavailableProductionPaymentGateway.class,
                            context.getBean(PaymentGateway.class));
                });
    }

    @Test
    void productionDefaultProfileCannotBeOverriddenByExplicitMockOptIn() {
        runner.withInitializer(context -> context.getEnvironment().setDefaultProfiles("production"))
                .withPropertyValues("hamyar.payment.mock.enabled=true")
                .run(context -> assertFalse(context.containsBean("mockPaymentGateway")));
    }

    @Test
    void productionMockOptInCannotSatisfyRequiredGatewayDependency() {
        runner.withUserConfiguration(RequiresGatewayConfiguration.class)
                .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("hamyar.payment.mock.enabled=true")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseInstanceOf(org.springframework.beans.factory.NoSuchBeanDefinitionException.class);
                });
    }

    @Test
    void defaultDevProfileActivatesMockWithoutExtraConfiguration() {
        runner.withInitializer(context -> context.getEnvironment().setDefaultProfiles("dev"))
                .run(context -> assertInstanceOf(MockPaymentGateway.class,
                        context.getBean(PaymentGateway.class)));
    }

    private void assertMockGateway(String profile) {
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
                .withPropertyValues("hamyar.payment.mock.enabled=true")
                .run(context -> {
                    assertTrue(context.containsBean("mockPaymentGateway"));
                    assertInstanceOf(MockPaymentGateway.class, context.getBean(PaymentGateway.class));
                });
    }

    private void assertNoMockGateway(String profile) {
        runner.withInitializer(context -> context.getEnvironment().setActiveProfiles(profile))
                .run(context -> assertFalse(context.containsBean("mockPaymentGateway")));
    }

    @Configuration(proxyBeanMethods = false)
    static class RequiresGatewayConfiguration {

        @Bean
        Object paymentServiceRequiresGateway(PaymentGateway gateway) {
            return new Object();
        }
    }
}
