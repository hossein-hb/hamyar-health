package ir.ArkByte.hamyar.video.service;

import java.time.Duration;
import java.util.List;

/**
 * Duration metrics of the participant connections of one virtual session.
 *
 * <p>Every value is derived from the stored JaaS event timestamps; nothing depends on the current
 * time, so the same rows always give the same summary.</p>
 *
 * <ul>
 *   <li>{@code connectionCount}: all stored connections of the visit.</li>
 *   <li>{@code completedCount}, {@code openCount}, {@code unknownJoinCount}, {@code invalidCount}:
 *       how those connections were classified. They add up to {@code connectionCount}.</li>
 *   <li>{@code totalConnectionDuration}: the sum of the durations of the complete connections. Two
 *       connections that overlap contribute twice, because this is connection time, not wall-clock
 *       time.</li>
 *   <li>{@code wallClockConnectedDuration}: the length of the union of the same intervals, so a
 *       moment when at least one connection was open counts once. It is a property of the visit, not
 *       of a person: the stored rows carry no verified Hamyar user identity.</li>
 *   <li>{@code connections}: the classification and duration of each connection, in the order of the
 *       query.</li>
 * </ul>
 *
 * <p>Neither duration is an attendance figure. Attendance percentage, a minimum threshold and a
 * person-level total need a verified participant identity, which this task does not create.</p>
 */
public record JaasSessionConnectionSummary(Long virtualSessionId,
                                           int connectionCount,
                                           int completedCount,
                                           int openCount,
                                           int unknownJoinCount,
                                           int invalidCount,
                                           Duration totalConnectionDuration,
                                           Duration wallClockConnectedDuration,
                                           List<JaasConnectionDuration> connections) {

    /** True when at least one connection could not be counted, so the totals are partial. */
    public boolean hasIncompleteOrInvalidConnections() {
        return openCount > 0 || unknownJoinCount > 0 || invalidCount > 0;
    }
}
