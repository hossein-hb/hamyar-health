package ir.ArkByte.hamyar.notification.email;

/**
 * Outcome of one send attempt, recorded in {@code notification_deliveries}.
 *
 * <p>A class rather than a record because the DTO conventions of {@code DtoRulesTest} apply to every
 * record of the project, and this is an internal result object.</p>
 */
public final class EmailSendResult {

    private static final EmailSendResult SENT = new EmailSendResult(true, null);

    private final boolean delivered;
    private final String reason;

    private EmailSendResult(boolean delivered, String reason) {
        this.delivered = delivered;
        this.reason = reason;
    }

    public static EmailSendResult sent() {
        return SENT;
    }

    public static EmailSendResult failed(String reason) {
        return new EmailSendResult(false, reason);
    }

    public boolean delivered() {
        return delivered;
    }

    public String reason() {
        return reason;
    }
}
