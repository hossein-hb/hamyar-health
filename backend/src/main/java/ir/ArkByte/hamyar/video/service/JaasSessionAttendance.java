package ir.ArkByte.hamyar.video.service;

/**
 * Attendance of the two parties of one virtual session.
 *
 * <p>{@code doctor} and {@code patient} are independent summaries of the same visit. They are never
 * merged, and one never borrows the connections of the other. A summary is {@code null} only when
 * the appointment relationship cannot be used: the session row is missing, or one account holds both
 * sides of the appointment, which gives no unambiguous role.</p>
 *
 * <p>{@code unresolvedConnectionCount} counts the connections of the visit that belong to neither
 * summary: no verified identity, or a stored identity that does not match the appointment. They
 * contribute to no attendance, and they are reported here so a partial result is visible.</p>
 *
 * <p>{@code connectionCount} is every connection of the visit, so
 * {@code connectionCount - unresolvedConnectionCount} is the number that the two summaries share.</p>
 */
public record JaasSessionAttendance(Long virtualSessionId,
                                    JaasParticipantAttendance doctor,
                                    JaasParticipantAttendance patient,
                                    int unresolvedConnectionCount,
                                    int connectionCount) {

    /** True when at least one connection of the visit could not be assigned to a party. */
    public boolean hasUnresolvedConnections() {
        return unresolvedConnectionCount > 0;
    }
}
