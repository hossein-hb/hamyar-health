package ir.ArkByte.hamyar.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on the {@code @Scheduled} jobs of the application. The only job today is the reminder
 * dispatcher; keeping the switch in a configuration class makes it obvious where scheduling is
 * enabled.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
