package ir.ArkByte.hamyar.ticket.domain;

/** Topic group of a support ticket. */
public enum TicketCategory {
    WALLET_TRANSACTION("تراکنش کیف پول"),
    APPOINTMENT_SESSION("نوبت و جلسه"),
    OTHER("سایر");

    private final String label;

    TicketCategory(String label) {
        this.label = label;
    }

    /** Persian label shown to the user. */
    public String label() {
        return label;
    }
}
