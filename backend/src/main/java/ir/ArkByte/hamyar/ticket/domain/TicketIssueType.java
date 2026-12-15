package ir.ArkByte.hamyar.ticket.domain;

/** Specific problem type inside a ticket category. */
public enum TicketIssueType {
    FAILED_WITHDRAWAL,
    MONEY_DEDUCTED,
    FAILED_DEPOSIT,
    FAILED_REFUND,
    DOCTOR_NO_SHOW,
    POOR_INTERNET_QUALITY,
    REFUND_REQUEST,
    OTHER
}
