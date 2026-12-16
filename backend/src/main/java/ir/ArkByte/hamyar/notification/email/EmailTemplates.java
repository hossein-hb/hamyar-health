package ir.ArkByte.hamyar.notification.email;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import ir.ArkByte.hamyar.notification.domain.NotificationType;

/**
 * Text of every e-mail the product sends to a user.
 *
 * <p>The final wording is a product decision; this class is the single place to change it. Bodies
 * never contain an OTP in a log-friendly form: the code travels inside the message only.</p>
 */
public final class EmailTemplates {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.of("Asia/Tehran"));

    private EmailTemplates() {
    }

    /**
     * One-time code of the registration or password-reset flow. The body carries nothing but the
     * code, so a forwarded message reveals no account detail.
     */
    public static EmailMessage otp(String email, String code) {
        String body = "سلام،\n\n"
                + "کد تایید شما در همراه‌یار:\n\n"
                + code + "\n\n"
                + "این کد فقط چند دقیقه معتبر است و یک بار قابل استفاده است.\n\n"
                + "اگر شما این درخواست را نداده‌اید، این پیام را نادیده بگیرید.";
        return new EmailMessage(email, "کد تایید همراه‌یار", body);
    }

    /** Appointment event (booked, rescheduled, cancelled) sent to the patient's mailbox. */
    public static EmailMessage appointment(String email, NotificationType type, String details,
                                           Instant when) {
        String subject = switch (type) {
            case APPOINTMENT_BOOKED -> "نوبت جدید در همراه‌یار";
            case APPOINTMENT_RESCHEDULED -> "تغییر زمان نوبت در همراه‌یار";
            case APPOINTMENT_CANCELLED -> "لغو نوبت در همراه‌یار";
            case APPOINTMENT_PAYMENT_EXPIRED -> "پایان مهلت پرداخت نوبت در همراه‌یار";
            default -> "اطلاع‌رسانی همراه‌یار";
        };
        String body = "سلام،\n\n"
                + appointmentLine(type, when)
                + (details == null || details.isBlank() ? "" : "\n\n" + details);
        return new EmailMessage(email, subject, body);
    }

    /** Reminder that just became due. */
    public static EmailMessage reminder(String email, String title, Instant remindAt) {
        String body = "سلام،\n\n"
                + "یادآوری همراه‌یار برای " + DATE_TIME.format(remindAt) + ":\n\n"
                + title;
        return new EmailMessage(email, "یادآوری همراه‌یار", body);
    }

    private static String appointmentLine(NotificationType type, Instant when) {
        String moment = when == null ? "" : " در " + DATE_TIME.format(when);
        return switch (type) {
            case APPOINTMENT_BOOKED -> "یک نوبت جدید" + moment + " برای شما ثبت شد.";
            case APPOINTMENT_RESCHEDULED -> "زمان یک نوبت" + moment + " تغییر کرد.";
            case APPOINTMENT_CANCELLED -> "یک نوبت لغو شد.";
            case APPOINTMENT_PAYMENT_EXPIRED -> "مهلت پرداخت یک نوبت" + moment
                    + " تمام شد و رزرو آن لغو شد.";
            default -> "یک به‌روزرسانی در همراه‌یار ثبت شد.";
        };
    }
}
