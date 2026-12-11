package ir.ArkByte.hamyar.video;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.video.domain.JaasParticipantConnection;
import ir.ArkByte.hamyar.video.repository.JaasParticipantConnectionRepository;
import ir.ArkByte.hamyar.video.service.JaasConnectionDuration;
import ir.ArkByte.hamyar.video.service.JaasConnectionDurationService;
import ir.ArkByte.hamyar.video.service.JaasConnectionDurationStatus;
import ir.ArkByte.hamyar.video.service.JaasSessionConnectionSummary;

/**
 * Duration calculation over the stored participant connections (P2-05), against a real database.
 *
 * <p>The rows are inserted directly, because the calculation reads only the stored timestamps. The
 * table has no foreign key in the test schema (the entity keeps a plain id), so no visit has to be
 * seeded for a duration test.</p>
 */
@DataJpaTest
@Import(JaasConnectionDurationService.class)
class JaasConnectionDurationServiceTest {

    private static final Long SESSION_ID = 501L;
    private static final Long OTHER_SESSION_ID = 502L;
    private static final Long DUPLICATE_SESSION_ID = 503L;
    private static final String MEETING_SESSION = "bcf942bf-e274-4a2b-bd7d-b34c44106add";
    private static final Instant T0 = Instant.parse("2026-01-15T10:00:00Z");

    @Autowired
    private JaasParticipantConnectionRepository connectionRepository;

    @Autowired
    private JaasConnectionDurationService service;

    @BeforeEach
    void cleanConnections() {
        connectionRepository.deleteAll();
    }

    @Test
    @DisplayName("a completed connection has the exact difference of its two event timestamps")
    void completedConnectionHasItsExactDuration() {
        JaasParticipantConnection row = connection("a@8x8.vc", T0, T0.plusSeconds(1800));

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(1, summary.connectionCount());
        assertEquals(1, summary.completedCount());
        assertEquals(0, summary.openCount());
        assertEquals(0, summary.unknownJoinCount());
        assertEquals(0, summary.invalidCount());
        assertEquals(Duration.ofMinutes(30), summary.totalConnectionDuration());
        assertEquals(Duration.ofMinutes(30), summary.wallClockConnectedDuration());
        assertFalse(summary.hasIncompleteOrInvalidConnections());

        JaasConnectionDuration connection = summary.connections().get(0);
        assertEquals(row.getId(), connection.connectionId());
        assertEquals(JaasConnectionDurationStatus.COMPLETE, connection.status());
        assertEquals(Duration.ofMinutes(30), connection.duration());
    }

    @Test
    @DisplayName("a connection with equal join and leave times is valid and lasts zero")
    void zeroLengthConnectionIsValid() {
        connection("a@8x8.vc", T0, T0);

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(1, summary.completedCount());
        assertEquals(Duration.ZERO, summary.totalConnectionDuration());
        assertEquals(Duration.ZERO, summary.wallClockConnectedDuration());
        assertEquals(Duration.ZERO, summary.connections().get(0).duration());
        assertEquals(JaasConnectionDurationStatus.COMPLETE, summary.connections().get(0).status());
    }

    @Test
    @DisplayName("a connection without a join time has an unknown duration and is not counted")
    void connectionWithoutJoinHasUnknownDuration() {
        connection("a@8x8.vc", null, T0);

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(1, summary.connectionCount());
        assertEquals(0, summary.completedCount());
        assertEquals(1, summary.unknownJoinCount());
        assertEquals(Duration.ZERO, summary.totalConnectionDuration());
        assertEquals(Duration.ZERO, summary.wallClockConnectedDuration());
        assertNull(summary.connections().get(0).duration());
        assertEquals(JaasConnectionDurationStatus.UNKNOWN_JOIN,
                summary.connections().get(0).status());
        assertTrue(summary.hasIncompleteOrInvalidConnections());
    }

    @Test
    @DisplayName("a connection without a leave time is open and gets no duration from the clock")
    void connectionWithoutLeaveIsOpen() {
        connection("a@8x8.vc", T0, null);

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(1, summary.openCount());
        assertEquals(0, summary.completedCount());
        assertEquals(Duration.ZERO, summary.totalConnectionDuration());
        assertEquals(Duration.ZERO, summary.wallClockConnectedDuration());
        assertNull(summary.connections().get(0).duration());
        assertEquals(JaasConnectionDurationStatus.OPEN, summary.connections().get(0).status());
    }

    @Test
    @DisplayName("a leave before its join is invalid, is not swapped and is not counted")
    void connectionThatLeavesBeforeItJoinsIsInvalid() {
        connection("a@8x8.vc", T0.plusSeconds(600), T0);

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(1, summary.invalidCount());
        assertEquals(0, summary.completedCount());
        assertEquals(Duration.ZERO, summary.totalConnectionDuration());
        assertEquals(Duration.ZERO, summary.wallClockConnectedDuration());
        assertNull(summary.connections().get(0).duration());
        assertEquals(JaasConnectionDurationStatus.INVALID, summary.connections().get(0).status());
        assertTrue(summary.hasIncompleteOrInvalidConnections());
    }

    @Test
    @DisplayName("several completed connections add up to the total connection time")
    void severalConnectionsAddUp() {
        connection("a@8x8.vc", T0, T0.plusSeconds(1800));
        connection("b@8x8.vc", T0.plusSeconds(3600), T0.plusSeconds(4500));

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(2, summary.completedCount());
        assertEquals(Duration.ofMinutes(45), summary.totalConnectionDuration());
        assertEquals(Duration.ofMinutes(45), summary.wallClockConnectedDuration());
    }

    @Test
    @DisplayName("reconnect rows stay separate connections and are summed one by one")
    void reconnectConnectionsStaySeparate() {
        connection("a@8x8.vc", T0, T0.plusSeconds(1200));
        connection("a-reconnect@8x8.vc", T0.plusSeconds(2400), T0.plusSeconds(3600));

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(2, summary.connectionCount());
        assertEquals(2, summary.completedCount());
        assertEquals(Duration.ofMinutes(40), summary.totalConnectionDuration());
        assertEquals(Duration.ofMinutes(40), summary.wallClockConnectedDuration());
    }

    @Test
    @DisplayName("overlapping connections count twice in the total and once in the wall clock")
    void overlappingConnectionsCountOnceInTheWallClockInterval() {
        connection("a@8x8.vc", T0, T0.plusSeconds(1800));
        connection("b@8x8.vc", T0.plusSeconds(900), T0.plusSeconds(2700));

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(Duration.ofMinutes(60), summary.totalConnectionDuration());
        assertEquals(Duration.ofMinutes(45), summary.wallClockConnectedDuration());
    }

    @Test
    @DisplayName("touching intervals are merged, so the shared moment is not counted twice")
    void touchingIntervalsAreNotCountedTwice() {
        connection("a@8x8.vc", T0, T0.plusSeconds(900));
        connection("b@8x8.vc", T0.plusSeconds(900), T0.plusSeconds(1800));

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(Duration.ofMinutes(30), summary.totalConnectionDuration());
        assertEquals(Duration.ofMinutes(30), summary.wallClockConnectedDuration());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("a duplicate delivery cannot add a second row, so the duration is not inflated")
    void duplicateDeliveryCannotAddASecondRow() {
        JaasParticipantConnection first = connection(DUPLICATE_SESSION_ID, "a@8x8.vc", T0,
                T0.plusSeconds(1800));

        JaasParticipantConnection duplicate = new JaasParticipantConnection(DUPLICATE_SESSION_ID,
                MEETING_SESSION, first.getParticipantId(), first.getParticipantJid());
        duplicate.setJoinedAt(T0);
        duplicate.setLeftAt(T0.plusSeconds(1800));

        assertThrows(DataIntegrityViolationException.class,
                () -> connectionRepository.saveAndFlush(duplicate));

        JaasSessionConnectionSummary summary = service.summarise(DUPLICATE_SESSION_ID);
        assertEquals(1, summary.connectionCount());
        assertEquals(Duration.ofMinutes(30), summary.totalConnectionDuration());
    }

    @Test
    @DisplayName("a visit without connections gives zero counts and zero durations")
    void emptyHistoryIsZero() {
        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(0, summary.connectionCount());
        assertEquals(0, summary.completedCount());
        assertEquals(Duration.ZERO, summary.totalConnectionDuration());
        assertEquals(Duration.ZERO, summary.wallClockConnectedDuration());
        assertEquals(List.of(), summary.connections());
        assertFalse(summary.hasIncompleteOrInvalidConnections());
    }

    @Test
    @DisplayName("mixed records are classified, and only the valid ones reach the totals")
    void mixedRecordsAreClassifiedAndOnlyValidOnesAreSummed() {
        connection("complete@8x8.vc", T0, T0.plusSeconds(1800));
        connection("open@8x8.vc", T0.plusSeconds(600), null);
        connection("unknown-join@8x8.vc", null, T0.plusSeconds(1200));
        connection("invalid@8x8.vc", T0.plusSeconds(2400), T0.plusSeconds(1800));

        JaasSessionConnectionSummary summary = service.summarise(SESSION_ID);

        assertEquals(4, summary.connectionCount());
        assertEquals(1, summary.completedCount());
        assertEquals(1, summary.openCount());
        assertEquals(1, summary.unknownJoinCount());
        assertEquals(1, summary.invalidCount());
        assertEquals(Duration.ofMinutes(30), summary.totalConnectionDuration());
        assertEquals(Duration.ofMinutes(30), summary.wallClockConnectedDuration());
        assertTrue(summary.hasIncompleteOrInvalidConnections());
    }

    @Test
    @DisplayName("the summary reads only the connections of the requested visit")
    void anotherSessionIsNotIncluded() {
        connection(SESSION_ID, "a@8x8.vc", T0, T0.plusSeconds(600));
        connection(OTHER_SESSION_ID, "b@8x8.vc", T0, T0.plusSeconds(1800));

        JaasSessionConnectionSummary own = service.summarise(SESSION_ID);
        JaasSessionConnectionSummary other = service.summarise(OTHER_SESSION_ID);

        assertEquals(1, own.connectionCount());
        assertEquals(Duration.ofMinutes(10), own.totalConnectionDuration());
        assertEquals(1, other.connectionCount());
        assertEquals(Duration.ofMinutes(30), other.totalConnectionDuration());
    }

    private JaasParticipantConnection connection(String participantJid, Instant joinedAt,
                                                 Instant leftAt) {
        return connection(SESSION_ID, participantJid, joinedAt, leftAt);
    }

    private JaasParticipantConnection connection(Long virtualSessionId, String participantJid,
                                                 Instant joinedAt, Instant leftAt) {
        JaasParticipantConnection connection = new JaasParticipantConnection(virtualSessionId,
                MEETING_SESSION, "c97cc007", participantJid);
        connection.setJoinedAt(joinedAt);
        connection.setLeftAt(leftAt);
        return connectionRepository.saveAndFlush(connection);
    }
}
