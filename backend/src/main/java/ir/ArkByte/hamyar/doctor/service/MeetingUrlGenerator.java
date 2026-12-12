package ir.ArkByte.hamyar.doctor.service;

import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import ir.ArkByte.hamyar.video.config.JaasProperties;

/**
 * Creates the JaaS room of a virtual or {@code BOTH} slot when the doctor does not supply a link
 * (API 3.4.9, ERD D5/D13).
 *
 * <p>The room name is 128 random bits under a stable {@code hamyar-} prefix. That prefix is what lets
 * {@link #isGenerated(String)} recognise an auto-generated link: on cancellation or reschedule the
 * service replaces exactly those rooms so a rebooked patient never receives the previous URL
 * (NFR-04). {@link #roomOf(String)} is stricter and only accepts a managed room of the configured
 * JaaS App ID, so a legacy {@code meet.jit.si} link or a doctor-typed URL is never signed.</p>
 */
@Component
public class MeetingUrlGenerator {

    /** A managed room: the prefix and 128 random bits in lower-case hex. */
    private static final Pattern MANAGED_ROOM = Pattern.compile("^hamyar-[0-9a-f]{32}$");

    /** A link this project generated, including the 16-hex rooms of earlier releases. */
    private static final Pattern GENERATED_ROOM = Pattern.compile("^hamyar-[0-9a-f]+$");

    private final JaasProperties jaasProperties;

    public MeetingUrlGenerator(JaasProperties jaasProperties) {
        this.jaasProperties = jaasProperties;
    }

    /** A fresh room URL for a new virtual slot. */
    public String generate() {
        return url(newRoom());
    }

    /** A fresh, unguessable room name. */
    public String newRoom() {
        return "hamyar-" + UUID.randomUUID().toString().replace("-", "");
    }

    /** The public URL of one room under the configured JaaS tenant. */
    public String url(String room) {
        return jaasProperties.roomBaseUrl() + "/" + room;
    }

    /**
     * The room of a stored link, or {@code null} when the link is not a managed room of the current
     * JaaS tenant (legacy host, another App ID, doctor-supplied URL, no link).
     */
    public String roomOf(String meetingUrl) {
        if (meetingUrl == null) {
            return null;
        }
        String base = jaasProperties.roomBaseUrl() + "/";
        if (!meetingUrl.startsWith(base)) {
            return null;
        }
        String room = meetingUrl.substring(base.length());
        return MANAGED_ROOM.matcher(room).matches() ? room : null;
    }

    /** Whether the URL is one of the generated rooms rather than a doctor-supplied link. */
    public boolean isGenerated(String meetingUrl) {
        if (meetingUrl == null || !meetingUrl.startsWith("https://")) {
            return false;
        }
        int lastSlash = meetingUrl.lastIndexOf('/');
        return lastSlash > "https://".length()
                && GENERATED_ROOM.matcher(meetingUrl.substring(lastSlash + 1)).matches();
    }
}
