package ir.ArkByte.hamyar.video.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Interval arithmetic shared by the duration and attendance calculations (P2-05, P2-07).
 *
 * <p>An interval is one valid connection: both edges come from the stored JaaS event timestamps, and
 * the leave is never earlier than the join. The union merges overlapping and touching intervals, so
 * a moment that two connections share is counted once. The sum of the individual durations is a
 * different number and is computed by the caller.</p>
 *
 * <p>The input list is not modified: the method sorts its own copy, so a caller can keep the original
 * order.</p>
 */
final class JaasConnectionIntervals {

    private JaasConnectionIntervals() {
    }

    /** One valid connection interval. */
    record Interval(Instant start, Instant end) {
    }

    /** Length of the union of the intervals; zero for an empty list. */
    static Duration unionLength(List<Interval> intervals) {
        if (intervals.isEmpty()) {
            return Duration.ZERO;
        }
        List<Interval> sorted = new ArrayList<>(intervals);
        sorted.sort(Comparator.comparing(Interval::start));

        Instant start = sorted.get(0).start();
        Instant end = sorted.get(0).end();
        Duration total = Duration.ZERO;

        for (int index = 1; index < sorted.size(); index++) {
            Interval next = sorted.get(index);
            if (next.start().isAfter(end)) {
                total = total.plus(Duration.between(start, end));
                start = next.start();
                end = next.end();
            } else if (next.end().isAfter(end)) {
                end = next.end();
            }
        }
        return total.plus(Duration.between(start, end));
    }
}
