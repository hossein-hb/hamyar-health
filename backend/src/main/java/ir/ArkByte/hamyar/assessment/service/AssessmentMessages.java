package ir.ArkByte.hamyar.assessment.service;

/**
 * Fixed safety copy returned with every assessment (API 4.1, NFR-03).
 *
 * <p>The exact wording is specified by the API contract; it is kept in one place so the emergency
 * message and the non-diagnostic disclaimer can never drift between endpoints.</p>
 */
public final class AssessmentMessages {

    /** Returned when warning signs are detected; directs the user to emergency services (115). */
    public static final String EMERGENCY_MESSAGE =
            "علائم شما ممکن است فوری باشد؛ لطفاً بلافاصله با اورژانس ۱۱۵ تماس بگیرید "
                    + "یا به نزدیک‌ترین مرکز اورژانس مراجعه کنید.";

    /** Always returned: the assessment is educational, never a diagnosis. */
    public static final String DISCLAIMER =
            "این ارزیابی صرفاً راهنمایی اولیه است و جایگزین تشخیص پزشک نیست.";

    private AssessmentMessages() {
    }
}
