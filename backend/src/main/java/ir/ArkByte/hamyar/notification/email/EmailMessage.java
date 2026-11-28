package ir.ArkByte.hamyar.notification.email;

import java.util.Objects;

/**
 * One outbound email; the sender never sees anything but these three values.
 *
 * <p>A class rather than a record because the DTO conventions of {@code DtoRulesTest} apply to every
 * record of the project, and this is an internal transport object, not a request or a response.</p>
 */
public final class EmailMessage {

    private final String to;
    private final String subject;
    private final String body;

    public EmailMessage(String to, String subject, String body) {
        this.to = to;
        this.subject = subject;
        this.body = body;
    }

    public String to() {
        return to;
    }

    public String subject() {
        return subject;
    }

    public String body() {
        return body;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof EmailMessage message)) {
            return false;
        }
        return Objects.equals(to, message.to) && Objects.equals(subject, message.subject)
                && Objects.equals(body, message.body);
    }

    @Override
    public int hashCode() {
        return Objects.hash(to, subject, body);
    }

    @Override
    public String toString() {
        // The body may hold a one-time token, so it never reaches a log through toString().
        return "EmailMessage{to=" + to + ", subject=" + subject + "}";
    }
}
