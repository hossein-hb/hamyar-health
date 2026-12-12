package ir.ArkByte.hamyar.video.service;

import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.appointment.domain.Appointment;
import ir.ArkByte.hamyar.appointment.domain.VirtualSession;
import ir.ArkByte.hamyar.appointment.repository.VirtualSessionRepository;
import ir.ArkByte.hamyar.user.domain.RoleName;

/**
 * Decides whether one JaaS participant is the doctor or the patient of the bound appointment.
 *
 * <p>The trust boundary has three links, and all three must hold:</p>
 * <ol>
 *   <li>The webhook body was signed by JaaS and passed the HMAC check at intake (P2-01).</li>
 *   <li>The event names the current room of exactly one live virtual session (P2-03).</li>
 *   <li>{@code data.id} is the {@code userId} of the JWT that JaaS verified before the participant
 *       joined. That token is signed with this installation's private key, and
 *       {@link JaasTokenIssuer} writes the Hamyar user id into {@code context.user.id}. A browser
 *       cannot change the value without a token signed by that key.</li>
 * </ol>
 *
 * <p>Even then the value is not trusted on its own. It is compared with the two ids that the
 * appointment row owns: the user of its doctor and its patient. Equality with the doctor gives
 * {@link RoleName#DOCTOR}, equality with the patient gives {@link RoleName#PATIENT}, and anything
 * else is unresolved. A patient therefore cannot become the doctor, because the two comparisons are
 * separate and the role is never read from the payload.</p>
 *
 * <p>The lookup is one query that fetches the session with its appointment, doctor, doctor's user
 * and patient, so no lazy load follows. The resolver writes nothing.</p>
 */
@Component
public class JaasParticipantIdentityResolver {

    /** A Hamyar user id as the token carries it: decimal digits, no sign, no leading zero. */
    private static final Pattern USER_ID = Pattern.compile("[1-9][0-9]{0,18}");

    private final VirtualSessionRepository virtualSessionRepository;

    public JaasParticipantIdentityResolver(VirtualSessionRepository virtualSessionRepository) {
        this.virtualSessionRepository = virtualSessionRepository;
    }

    /**
     * The verified identity of the participant, or {@code null} when it cannot be established.
     *
     * @param virtualSessionId the session that the room binding selected
     * @param jaasUserId      the raw {@code data.id} of the event; may be absent or unusable
     */
    public JaasParticipantIdentity resolve(Long virtualSessionId, String jaasUserId) {
        Long userId = parse(jaasUserId);
        if (userId == null || virtualSessionId == null) {
            return null;
        }
        VirtualSession session = virtualSessionRepository
                .findWithParticipantsById(virtualSessionId)
                .orElse(null);
        if (session == null) {
            return null;
        }
        Appointment appointment = session.getAppointment();
        Long doctorUserId = appointment.getDoctor().getUser().getId();
        Long patientUserId = appointment.getPatient().getId();
        if (doctorUserId == null || patientUserId == null || doctorUserId.equals(patientUserId)) {
            // One account on both sides of the appointment cannot give an unambiguous role.
            return null;
        }
        if (userId.equals(doctorUserId)) {
            return new JaasParticipantIdentity(userId, RoleName.DOCTOR);
        }
        if (userId.equals(patientUserId)) {
            return new JaasParticipantIdentity(userId, RoleName.PATIENT);
        }
        return null;
    }

    /** The id as a positive long, or {@code null} when the value is not one. */
    private static Long parse(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        if (!USER_ID.matcher(trimmed).matches()) {
            return null;
        }
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException exception) {
            // Nineteen digits can still overflow; such a value is not an id of this installation.
            return null;
        }
    }
}
