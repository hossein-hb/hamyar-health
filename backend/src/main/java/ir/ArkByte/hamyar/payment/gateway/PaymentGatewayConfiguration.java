package ir.ArkByte.hamyar.payment.gateway;

import java.util.Arrays;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/** Selects the simulated gateway only for dev/test defaults or explicit opt-in. */
@Configuration(proxyBeanMethods = false)
public class PaymentGatewayConfiguration {

    private static final String MOCK_ENABLED_PROPERTY = "hamyar.payment.mock.enabled";
    private static final Set<String> DEFAULT_MOCK_PROFILES = Set.of("dev", "test");

    @Bean
    @Conditional(MockGatewayActivationCondition.class)
    public MockPaymentGateway mockPaymentGateway(
            @Value("${hamyar.payment.mock.callback-base-url}")
            String callbackBaseUrl) {
        return new MockPaymentGateway(callbackBaseUrl);
    }

    static final class MockGatewayActivationCondition implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            Environment environment = context.getEnvironment();
            Boolean explicitlyEnabled = environment.getProperty(MOCK_ENABLED_PROPERTY, Boolean.class);
            if (explicitlyEnabled != null) {
                return explicitlyEnabled;
            }

            String[] profiles = environment.getActiveProfiles();
            if (profiles.length == 0) {
                String configuredDefaults = environment.getProperty("spring.profiles.default");
                profiles = StringUtils.hasText(configuredDefaults)
                        ? StringUtils.commaDelimitedListToStringArray(configuredDefaults)
                        : environment.getDefaultProfiles();
            }
            return profiles.length > 0
                    && Arrays.stream(profiles).allMatch(DEFAULT_MOCK_PROFILES::contains);
        }
    }
}
