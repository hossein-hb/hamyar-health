package ir.ArkByte.hamyar.video.service;

/**
 * Classification of one stored participant connection for duration calculation.
 *
 * <p>The four values are mutually exclusive and cover every row that the table allows: the
 * {@code ck_jaas_connections_edge} constraint guarantees at least one timestamp, so a row is never
 * unclassified.</p>
 */
public enum JaasConnectionDurationStatus {

    /** Both timestamps exist and the leave is not earlier than the join; the duration is known. */
    COMPLETE,

    /** The join exists but no leave was recorded; the connection may still be open. */
    OPEN,

    /** Only a leave was recorded; the join time is unknown and is not invented. */
    UNKNOWN_JOIN,

    /** The leave is earlier than the join; the row is contradictory and is not counted. */
    INVALID
}
