package ir.ArkByte.hamyar.notification.email;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * The SMTP transport behind {@link SmtpEmailNotificationSender}.
 *
 * <p>It mirrors the bean Spring Boot builds from {@code spring.mail.*}, but because the project's
 * {@code application.properties} cannot carry extra keys it also supplies the two settings Gmail's
 * submission port needs and no default provides: STARTTLS on port 587 and authentication whenever a
 * username is configured. Every value stays overridable through {@code spring.mail.*} and
 * {@code spring.mail.properties.*}; nothing here is hard-coded to a provider.</p>
 *
 * <p>The bean exists only while a host is configured, exactly like Boot's own mail auto-configuration.
 * That keeps the test context (which sets no mail host) on the logging stub.</p>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "spring.mail", name = "host")
@EnableConfigurationProperties(MailProperties.class)
public class MailConfig {

    /** Port that expects STARTTLS before the credentials are sent (Gmail's submission port). */
    private static final int STARTTLS_PORT = 587;
    /** Upper bound for connecting, reading and writing, so one dead SMTP host cannot hang a request. */
    private static final String TIMEOUT_MS = "10000";

    @Bean
    public JavaMailSender javaMailSender(MailProperties properties) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(properties.getHost());
        sender.setPort(properties.getPort() == null ? STARTTLS_PORT : properties.getPort());
        sender.setProtocol(properties.getProtocol() == null ? "smtp" : properties.getProtocol());
        sender.setDefaultEncoding(properties.getDefaultEncoding() == null
                ? StandardCharsets.UTF_8.name()
                : properties.getDefaultEncoding().name());

        boolean authenticate = properties.getUsername() != null
                && !properties.getUsername().isBlank();
        if (authenticate) {
            sender.setUsername(properties.getUsername());
            sender.setPassword(properties.getPassword());
        }

        // Start from the configured overrides, then fill in only what is still missing.
        Properties javaMail = new Properties();
        javaMail.putAll(properties.getProperties());
        javaMail.putIfAbsent("mail.transport.protocol", sender.getProtocol());
        javaMail.putIfAbsent("mail.smtp.auth", String.valueOf(authenticate));
        if (sender.getPort() == STARTTLS_PORT) {
            javaMail.putIfAbsent("mail.smtp.starttls.enable", "true");
        }
        javaMail.putIfAbsent("mail.smtp.connectiontimeout", TIMEOUT_MS);
        javaMail.putIfAbsent("mail.smtp.timeout", TIMEOUT_MS);
        javaMail.putIfAbsent("mail.smtp.writetimeout", TIMEOUT_MS);
        sender.setJavaMailProperties(javaMail);
        return sender;
    }
}
