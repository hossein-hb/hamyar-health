package ir.ArkByte.hamyar.appointment.domain;

/**
 * How far the attendance report of one virtual visit can be trusted (P2-08).
 *
 * <p>The value is derived at read time from the stored connections and the visit lifecycle; it is
 * never stored. It says what the <b>report</b> is, not what a person did: a complete report with no
 * connections means that no connection was recorded, which is not the same as proof that nobody
 * joined.</p>
 */
public enum AttendanceReportStatus {

    /**
     * The scheduled duration is usable, the visit is closed, and every stored connection could be
     * counted and assigned to its party.
     */
    COMPLETE,

    /**
     * At least one connection is open, has no join time, is invalid, is unresolved, or the visit is
     * not closed yet. The numbers are then a lower bound and may change after a new delivery.
     */
    INCOMPLETE,

    /**
     * The scheduled duration is missing, zero or negative, so an attendance percentage cannot be
     * computed. Durations are still reported, but a percentage would be a guess.
     */
    NOT_CALCULABLE
}
