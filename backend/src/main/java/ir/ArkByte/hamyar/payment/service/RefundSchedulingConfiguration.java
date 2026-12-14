package ir.ArkByte.hamyar.payment.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "hamyar.payment.refund", name = "scheduling-enabled",
        havingValue = "true", matchIfMissing = true)
@EnableScheduling
public class RefundSchedulingConfiguration {
}
