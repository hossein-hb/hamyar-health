package ir.ArkByte.hamyar.notification.email;

/**
 * The single outbound port of the product.
 *
 * <p>Email is the only notification channel (decision 4): there is intentionally no SMS, push or
 * generic "message" abstraction. A real provider (SMTP/SendGrid/SES) will replace the stub through
 * this interface without touching the dispatch service.</p>
 */
public interface EmailNotificationSender {

    /**
     * Sends one message.
     *
     * @return the outcome; a failure must be returned, not thrown, so one bad recipient cannot stop
     *         the remaining ones
     */
    EmailSendResult send(EmailMessage message);
}
