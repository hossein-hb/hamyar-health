package ir.ArkByte.hamyar.common.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Time sources of the application.
 *
 * <p>Timestamps are stored in UTC (ERD D11). Services take a {@link Clock} so their time-window
 * rules (session links, cancellation deadlines, "today") can be tested with a fixed instant, and
 * a {@link ZoneId} because the calendar-day endpoints and the weekly slot generator are expressed
 * in the users' local time. Both are overridable with {@code hamyar.time-zone}.</p>
 */
@Configuration
public class TimeConfig {

    /** The application clock; always UTC. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * Zone used to turn {@code YYYY-MM-DD} requests and {@code HH:mm} availability windows into
     * instants. Defaults to the Iranian calendar zone the product targets.
     */
    @Bean
    public ZoneId applicationZone(@Value("${hamyar.time-zone:Asia/Tehran}") String zone) {
        return ZoneId.of(zone);
    }
}
