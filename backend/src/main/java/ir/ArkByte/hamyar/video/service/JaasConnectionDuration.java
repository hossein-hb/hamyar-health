package ir.ArkByte.hamyar.video.service;

import java.time.Duration;

/**
 * The duration of one stored participant connection, or the reason it has none.
 *
 * <p>{@code duration} is the exact difference between the stored JaaS timestamps and is
 * {@code null} for every status other than {@link JaasConnectionDurationStatus#COMPLETE}. A
 * {@code null} is never replaced by the current time or by another guess, so a caller can tell an
 * unknown duration from a zero one.</p>
 *
 * <p>{@code connectionId} is the row id of {@code jaas_participant_connections}. It identifies one
 * connection, not one person: the same person can own several rows.</p>
 */
public record JaasConnectionDuration(Long connectionId,
                                     JaasConnectionDurationStatus status,
                                     Duration duration) {
}
