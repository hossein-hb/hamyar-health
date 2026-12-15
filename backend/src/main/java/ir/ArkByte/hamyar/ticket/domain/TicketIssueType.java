package ir.ArkByte.hamyar.ticket.domain;

/** Specific problem type inside a ticket category. */
public enum TicketIssueType {
    FAILED_WITHDRAWAL("برداشت ناموفق"),
    MONEY_DEDUCTED("کسر وجه از حساب"),
    FAILED_DEPOSIT("واریز ناموفق"),
    FAILED_REFUND("استرداد ناموفق"),
    EARNINGS_NOT_CREDITED("واریز نشدن درآمد جلسه به کیف پول"),
    DOCTOR_NO_SHOW("حضور نداشتن پزشک در جلسه"),
    POOR_INTERNET_QUALITY("کیفیت نامناسب اینترنت"),
    REFUND_REQUEST("درخواست استرداد وجه"),
    PATIENT_NO_SHOW("حضور نداشتن بیمار در جلسه"),
    PATIENT_POOR_INTERNET_QUALITY("کیفیت نامناسب اینترنت بیمار"),
    SESSION_TECHNICAL_ISSUE("مشکل فنی جلسه"),
    OTHER("سایر");

    private final String label;

    TicketIssueType(String label) {
        this.label = label;
    }

    /** Persian label shown to the user. */
    public String label() {
        return label;
    }
}
