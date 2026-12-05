package ir.ArkByte.hamyar.notification.email;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * The real sender of the product: it hands every message to the SMTP transport of
 * {@link MailConfig}, so the one-time codes of registration and password reset - and every
 * family-contact email - leave the server instead of being written to the log.
 *
 * <p>It is the primary {@link EmailNotificationSender} whenever a mail host is configured, which is
 * always the case in this project's {@code application.properties}; the logging stub stays for
 * tests and for a local run without mail settings.</p>
 *
 * <p>Failures are returned, not thrown (see the port), so one bad recipient cannot stop the rest of
 * a batch. The message body may hold a one-time code, so it is never logged.</p>
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "spring.mail", name = "host")
public class SmtpEmailNotificationSender implements EmailNotificationSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailNotificationSender.class);

    /** Display name of the sender; the address itself is the authenticated mailbox. */
    private static final String FROM_NAME = "هم‌یار";
    /** SMTP servers echo their answer; keep the delivery record short and on one line. */
    private static final int MAX_REASON_LENGTH = 200;

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpEmailNotificationSender(JavaMailSender mailSender, MailProperties properties,
                                       @Value("${spring.mail.from:}") String configuredFrom) {
        this.mailSender = mailSender;
        // Gmail only accepts a From address that belongs to the authenticated account, so the
        // configured mailbox is the default and spring.mail.from is the explicit override.
        this.from = configuredFrom != null && !configuredFrom.isBlank()
                ? configuredFrom
                : properties.getUsername();
    }

    @Override
    public EmailSendResult send(EmailMessage message) {
        if (from == null || from.isBlank()) {
            log.error("email not sent: no sender address (spring.mail.username is empty)");
            return EmailSendResult.failed("no sender address configured (spring.mail.username)");
        }
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper =
                    new MimeMessageHelper(mime, false, StandardCharsets.UTF_8.name());
            helper.setFrom(from, FROM_NAME);
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.body() == null ? "" : message.body(), false);
            mailSender.send(mime);
            log.info("email sent: to={} subject={}", message.to(), message.subject());
            return EmailSendResult.sent();
        } catch (MessagingException | UnsupportedEncodingException | RuntimeException exception) {
            // MailException is a RuntimeException; both end up here, never in the caller's face.
            String reason = reasonOf(exception);
            log.warn("email delivery to {} failed: {}", message.to(), reason);
            return EmailSendResult.failed(reason);
        }
    }

    private static String reasonOf(Exception exception) {
        String message = exception.getMessage();
        String text = message == null || message.isBlank()
                ? exception.getClass().getSimpleName()
                : exception.getClass().getSimpleName() + ": "
                        + message.replaceAll("\\s+", " ").trim();
        return text.length() <= MAX_REASON_LENGTH ? text : text.substring(0, MAX_REASON_LENGTH);
    }
}
