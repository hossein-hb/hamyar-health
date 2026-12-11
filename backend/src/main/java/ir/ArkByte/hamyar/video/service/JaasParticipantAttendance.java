package ir.ArkByte.hamyar.video.service;

import java.time.Duration;
import java.time.Instant;

import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * Attendance of one verified participant of a virtual session.
 *
 * <p>The rows behind this result are the connections whose verified identity (P2-06) is exactly this
 * user and this role. A connection of another user, an unresolved connection and a connection whose
 * stored role contradicts the appointment never reach this summary.</p>
 *
 * <ul>
 *   <li>{@code userId} and {@code role}: the party of the appointment, from the appointment row.</li>
 *   <li>{@code firstJoinAt}: the earliest join of the valid completed connections, or {@code null}
 *       when there is none. An open connection does not supply it.</li>
 *   <li>{@code lastLeaveAt}: the latest leave of the valid completed connections, or {@code null}.
 *       The current time is never used.</li>
 *   <li>{@code attendedDuration}: the union of the valid intervals, so overlapping and touching
 *       connections count once. It is not the span between the first join and the last leave: a gap
 *       between two connections is not attendance.</li>
 *   <li>{@code connectionHistoryCount}: every connection of this participant, including the ones
 *       that could not be counted.</li>
 *   <li>{@code validCompletedCount}, {@code openCount}, {@code unknownJoinCount},
 *       {@code invalidCount}: the classification of those connections; they add up to
 *       {@code connectionHistoryCount}.</li>
 * </ul>
 *
 * <p>{@code attendedDuration} is zero in two different situations, and the counts tell them apart: a
 * participant with {@code connectionHistoryCount == 0} has no recorded connection at all, while a
 * participant with {@code validCompletedCount > 0} and a zero duration was connected for no
 * measurable time. Neither case proves that the person did not attend.</p>
 */
public record JaasParticipantAttendance(Long userId,
                                        RoleName role,
                                        Instant firstJoinAt,
                                        Instant lastLeaveAt,
                                        Duration attendedDuration,
                                        int connectionHistoryCount,
                                        int validCompletedCount,
                                        int openCount,
                                        int unknownJoinCount,
                                        int invalidCount) {

    /** True when at least one connection could not be counted, so the duration is partial. */
    public boolean hasIncompleteOrInvalidConnections() {
        return openCount > 0 || unknownJoinCount > 0 || invalidCount > 0;
    }

    /** True when the participant has at least one stored connection. */
    public boolean hasConnectionHistory() {
        return connectionHistoryCount > 0;
    }
}
