package ir.ArkByte.hamyar.notification.domain;

/**
 * Channel used to reach a family contact.
 *
 * <p>Email is the only channel of the product (decision 4): there is deliberately no SMS constant,
 * so an {@code SMS} value in a request body fails deserialisation with 400 and the database CHECK
 * accepts only {@code EMAIL}.</p>
 */
public enum NotificationChannel {
    EMAIL
}
