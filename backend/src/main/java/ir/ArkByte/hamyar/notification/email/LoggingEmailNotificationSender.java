package ir.ArkByte.hamyar.notification.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Stub email sender of the MVP: it logs and returns success, and performs <strong>no network
 * request at all</strong>.
 *
 * <p>It is not registered in the {@code prod} profile, so a production deployment without a real
 * provider fails loudly instead of silently dropping every message.</p>
 */
@Component
@Profile("!prod")
public class LoggingEmailNotificationSender implements EmailNotificationSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailNotificationSender.class);

    @Override
    public EmailSendResult send(EmailMessage message) {
        // Deliberately only a log line: no SMTP, no HTTP, no queue. The body is never logged: it may
        // carry a one-time code.
        log.info("email stub: to={} subject={} bodyLength={}", message.to(), message.subject(),
                message.body() == null ? 0 : message.body().length());
        return EmailSendResult.sent();
    }
}
