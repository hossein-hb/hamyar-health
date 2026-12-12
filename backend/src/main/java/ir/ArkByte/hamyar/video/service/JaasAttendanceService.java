package ir.ArkByte.hamyar.video.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;
import ir.ArkByte.hamyar.video.domain.JaasParticipantConnection;
import ir.ArkByte.hamyar.video.repository.JaasParticipantConnectionRepository;

/**
 * Attendance of the doctor and the patient of one virtual session (P2-07).
 *
 * <p>The grouping key is the verified identity that P2-06 stored: the visit, the Hamyar user and the
 * role in the appointment. A connection reaches a summary only when its stored user and role equal
 * the ones that the appointment row owns, so an unresolved connection, a connection of another user
 * and a connection whose stored role contradicts the appointment stay outside both summaries. The
 * role is never read from a webhook payload, and {@code participantId} and {@code participantJid}
 * never take part in the grouping.</p>
 *
 * <p>The attended duration of a participant is the union of that participant's valid intervals, not
 * the sum of their durations: a reconnect that overlaps the previous connection is counted once, and
 * a gap between two connections is not attendance. The union comes from
 * {@link JaasConnectionIntervals}, the same code that the visit-wide wall-clock duration uses.</p>
 *
 * <p>Only the stored JaaS event timestamps are used. The current time is never read, so the result is
 * a pure function of the rows. Two queries serve the whole visit: the connections, and the session
 * with its appointment and both parties.</p>
 */
@Service
@Transactional(readOnly = true)
public class JaasAttendanceService {

    private final JaasParticipantConnectionRepository connectionRepository;
    private final VirtualSessionRepository virtualSessionRepository;

    public JaasAttendanceService(JaasParticipantConnectionRepository connectionRepository,
                                 VirtualSessionRepository virtualSessionRepository) {
        this.connectionRepository = connectionRepository;
        this.virtualSessionRepository = virtualSessionRepository;
    }

    /**
     * Summarises the attendance of both parties of one virtual session.
     *
     * <p>A visit without connections gives two empty summaries with zero counts, not a claim that
     * nobody attended. A session that cannot be loaded, or an appointment whose two sides are the
     * same account, gives no summaries at all: the connections are then reported as unresolved
     * instead of being guessed into a role.</p>
     */
    public JaasSessionAttendance summarise(Long virtualSessionId) {
        List<JaasParticipantConnection> rows =
                connectionRepository.findByVirtualSessionIdOrderByJoinedAtAsc(virtualSessionId);
        VirtualSession session = virtualSessionRepository
                .findWithParticipantsById(virtualSessionId)
                .orElse(null);
        if (session == null) {
            return new JaasSessionAttendance(virtualSessionId, null, null, rows.size(), rows.size());
        }

        Appointment appointment = session.getAppointment();
        Long doctorUserId = appointment.getDoctor().getUser().getId();
        Long patientUserId = appointment.getPatient().getId();
        if (doctorUserId == null || patientUserId == null || doctorUserId.equals(patientUserId)) {
            // One account on both sides gives no unambiguous role, so nothing is assigned.
            return new JaasSessionAttendance(virtualSessionId, null, null, rows.size(), rows.size());
        }

        List<JaasParticipantConnection> doctorRows = new ArrayList<>();
        List<JaasParticipantConnection> patientRows = new ArrayList<>();
        int unresolved = 0;

        for (JaasParticipantConnection row : rows) {
            Long userId = row.getParticipantUserId();
            RoleName role = row.getParticipantRole();
            if (userId == null || role == null) {
                unresolved++;
            } else if (role == RoleName.DOCTOR && userId.equals(doctorUserId)) {
                doctorRows.add(row);
            } else if (role == RoleName.PATIENT && userId.equals(patientUserId)) {
                patientRows.add(row);
            } else {
                // A stored identity that the appointment does not confirm is not used.
                unresolved++;
            }
        }

        return new JaasSessionAttendance(virtualSessionId,
                attendanceOf(doctorUserId, RoleName.DOCTOR, doctorRows),
                attendanceOf(patientUserId, RoleName.PATIENT, patientRows),
                unresolved, rows.size());
    }

    /** The attendance of one party, from the connections that belong to it. */
    private static JaasParticipantAttendance attendanceOf(Long userId, RoleName role,
                                                          List<JaasParticipantConnection> rows) {
        List<JaasConnectionIntervals.Interval> intervals = new ArrayList<>(rows.size());
        Instant firstJoinAt = null;
        Instant lastLeaveAt = null;
        int completed = 0;
        int open = 0;
        int unknownJoin = 0;
        int invalid = 0;

        for (JaasParticipantConnection row : rows) {
            Instant joinedAt = row.getJoinedAt();
            Instant leftAt = row.getLeftAt();

            if (joinedAt == null) {
                unknownJoin++;
            } else if (leftAt == null) {
                open++;
            } else if (leftAt.isBefore(joinedAt)) {
                invalid++;
            } else {
                completed++;
                intervals.add(new JaasConnectionIntervals.Interval(joinedAt, leftAt));
                if (firstJoinAt == null || joinedAt.isBefore(firstJoinAt)) {
                    firstJoinAt = joinedAt;
                }
                if (lastLeaveAt == null || leftAt.isAfter(lastLeaveAt)) {
                    lastLeaveAt = leftAt;
                }
            }
        }

        Duration attended = JaasConnectionIntervals.unionLength(intervals);
        return new JaasParticipantAttendance(userId, role, firstJoinAt, lastLeaveAt, attended,
                rows.size(), completed, open, unknownJoin, invalid);
    }
}
