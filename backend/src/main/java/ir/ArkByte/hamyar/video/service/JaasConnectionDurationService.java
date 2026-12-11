package ir.ArkByte.hamyar.video.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.video.domain.JaasParticipantConnection;
import ir.ArkByte.hamyar.video.repository.JaasParticipantConnectionRepository;

/**
 * Calculates connection durations from the stored JaaS participant connections (P2-05).
 *
 * <p>Only the timestamps that P2-04 stored from the signed events are used: {@code joined_at} and
 * {@code left_at}. Receipt and processing times of the inbox play no part, and the current time is
 * never read, so a summary is a pure function of the stored rows.</p>
 *
 * <p>A connection is counted only when both timestamps exist and the leave is not earlier than the
 * join. A missing join, a missing leave and a leave before the join are classified and left out of
 * the totals; they are never repaired by swapping, clamping or guessing. A connection with equal
 * timestamps is valid and has a duration of zero.</p>
 *
 * <p>Two aggregates are reported, and they answer different questions. The total connection time
 * adds the durations of the complete connections, so overlapping connections count separately. The
 * wall-clock connected duration merges the same intervals and counts a moment when at least one
 * connection was open once. Neither is a person's attendance: the rows identify connections, and
 * P2-04 stores no verified Hamyar user identity.</p>
 *
 * <p>One query reads the connections of the visit; the calculation runs in memory, so there is no
 * per-row query.</p>
 */
@Service
@Transactional(readOnly = true)
public class JaasConnectionDurationService {

    private final JaasParticipantConnectionRepository connectionRepository;

    public JaasConnectionDurationService(JaasParticipantConnectionRepository connectionRepository) {
        this.connectionRepository = connectionRepository;
    }

    /**
     * Summarises the connections of one virtual session.
     *
     * <p>A visit without stored connections gives a summary with zero counts and zero durations; an
     * unknown id gives the same empty summary, because this method reports the stored rows and does
     * not look the visit up.</p>
     */
    public JaasSessionConnectionSummary summarise(Long virtualSessionId) {
        List<JaasParticipantConnection> rows =
                connectionRepository.findByVirtualSessionIdOrderByJoinedAtAsc(virtualSessionId);

        List<JaasConnectionDuration> connections = new ArrayList<>(rows.size());
        List<Interval> intervals = new ArrayList<>(rows.size());
        Duration total = Duration.ZERO;
        int completed = 0;
        int open = 0;
        int unknownJoin = 0;
        int invalid = 0;

        for (JaasParticipantConnection row : rows) {
            Instant joinedAt = row.getJoinedAt();
            Instant leftAt = row.getLeftAt();

            if (joinedAt == null) {
                unknownJoin++;
                connections.add(new JaasConnectionDuration(row.getId(),
                        JaasConnectionDurationStatus.UNKNOWN_JOIN, null));
            } else if (leftAt == null) {
                open++;
                connections.add(new JaasConnectionDuration(row.getId(),
                        JaasConnectionDurationStatus.OPEN, null));
            } else if (leftAt.isBefore(joinedAt)) {
                invalid++;
                connections.add(new JaasConnectionDuration(row.getId(),
                        JaasConnectionDurationStatus.INVALID, null));
            } else {
                Duration duration = Duration.between(joinedAt, leftAt);
                completed++;
                total = total.plus(duration);
                intervals.add(new Interval(joinedAt, leftAt));
                connections.add(new JaasConnectionDuration(row.getId(),
                        JaasConnectionDurationStatus.COMPLETE, duration));
            }
        }

        return new JaasSessionConnectionSummary(virtualSessionId, rows.size(), completed, open,
                unknownJoin, invalid, total, unionLength(intervals), List.copyOf(connections));
    }

    /**
     * Length of the union of the intervals: overlapping and touching intervals are merged, so no
     * moment is counted twice.
     */
    private static Duration unionLength(List<Interval> intervals) {
        if (intervals.isEmpty()) {
            return Duration.ZERO;
        }
        intervals.sort(Comparator.comparing(Interval::start));

        Instant start = intervals.get(0).start();
        Instant end = intervals.get(0).end();
        Duration total = Duration.ZERO;

        for (int index = 1; index < intervals.size(); index++) {
            Interval next = intervals.get(index);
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

    /** One valid connection interval; both edges come from the stored event timestamps. */
    private record Interval(Instant start, Instant end) {
    }
}
