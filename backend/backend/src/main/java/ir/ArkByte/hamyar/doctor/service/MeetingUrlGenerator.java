package ir.ArkByte.hamyar.doctor.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * Creates the Jitsi room of a virtual or {@code BOTH} slot when the doctor does not supply a link
 * (API 3.4.9, ERD D5/D13).
 *
 * <p>The room name is random and the prefix is stable, which lets
 * {@link #isGenerated(String)} recognise an auto-generated link: on cancellation the service
 * replaces exactly those rooms so a rebooked patient never receives the previous URL (NFR-04).</p>
 */
@Component
public class MeetingUrlGenerator {

    private static final String PREFIX = "https://meet.jit.si/hamyar-";

    /** A fresh, unguessable room URL. */
    public String generate() {
        return PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    /** Whether the URL is one of the generated rooms rather than a doctor-supplied link. */
    public boolean isGenerated(String meetingUrl) {
        return meetingUrl != null && meetingUrl.startsWith(PREFIX);
    }
}
