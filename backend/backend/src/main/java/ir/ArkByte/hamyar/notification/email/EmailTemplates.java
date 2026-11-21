package ir.ArkByte.hamyar.notification.email;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import ir.ArkByte.hamyar.notification.domain.DeliveryType;
import ir.ArkByte.hamyar.notification.domain.FamilyContact;

/**
 * Text of every email the product sends (decision 4).
 *
 * <p>Privacy rule: when the contact's {@code includeDetails} is false the body carries no medical
 * detail at all - no doctor name, no reason, no reminder title. The default of the setting is
 * false, so the safe text is also the default text.</p>
 *
 * <p>The final wording is a product decision; this class is the single place to change it.</p>
 */
public final class EmailTemplates {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.of("Asia/Tehran"));

    private EmailTemplates() {
    }

    /**
     * Message asking the contact to confirm the address.
     *
     * @param token        single-use verification code
     * @param optOutToken  long-lived code that lets the contact stop all messages
     */
    public static EmailMessage verification(FamilyContact contact, String token,
                                           String optOutToken) {
        String body = "سلام " + contact.getFullName() + "،\n\n"
                + "شما به عنوان مخاطب خانواده در همراه‌یار ثبت شده‌اید. "
                + "برای تأیید و دریافت یادآوری‌ها، کد زیر را در برنامه وارد کنید:\n\n"
                + token + "\n\n"
                + "این کد فقط یک بار قابل استفاده است و پس از ۲۴ ساعت منقضی می‌شود.\n\n"
                + "اگر نمی‌خواهید پیامی دریافت کنید، کد لغو رضایت را در برنامه وارد کنید:\n"
                + optOutToken + "\n\n"
                + "اگر شما این درخواست را نداده‌اید، این پیام را نادیده بگیرید.";
        return new EmailMessage(contact.getEmail(), "تأیید مخاطب خانواده در همراه‌یار", body);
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

    /** Test message requested by the owner from the app. */
    public static EmailMessage test(FamilyContact contact) {
        String body = "سلام " + contact.getFullName() + "،\n\n"
                + "این یک پیام آزمایشی از همراه‌یار است. "
                + "اگر آن را دریافت کرده‌اید، ارسال ایمیل به این نشانی درست کار می‌کند.";
        return new EmailMessage(contact.getEmail(), "پیام آزمایشی همراه‌یار", body);
    }

    /** Appointment event (booked, rescheduled, cancelled), honouring {@code includeDetails}. */
    public static EmailMessage appointment(FamilyContact contact, DeliveryType type,
                                           String details, Instant when) {
        String subject = switch (type) {
            case APPOINTMENT_BOOKED -> "نوبت جدید در همراه‌یار";
            case APPOINTMENT_RESCHEDULED -> "تغییر زمان نوبت در همراه‌یار";
            case APPOINTMENT_CANCELLED -> "لغو نوبت در همراه‌یار";
            default -> "اطلاع‌رسانی همراه‌یار";
        };
        String safeDetails = details == null ? "" : details;
        String body = "سلام " + contact.getFullName() + "،\n\n"
                + genericAppointmentLine(type, when)
                + (safeDetails.isBlank() ? "" : "\n\n" + safeDetails);
        return new EmailMessage(contact.getEmail(), subject, body);
    }

    /** Reminder email; {@code title} is only included when the contact asked for details. */
    public static EmailMessage reminder(FamilyContact contact, String title, Instant remindAt) {
        String body = "سلام " + contact.getFullName() + "،\n\n"
                + "یادآوری همراه‌یار برای " + DATE_TIME.format(remindAt) + " برنامه‌ریزی شده است."
                + (title == null || title.isBlank() ? "" : "\n\n" + title);
        return new EmailMessage(contact.getEmail(), "یادآوری همراه‌یار", body);
    }

    private static String genericAppointmentLine(DeliveryType type, Instant when) {
        String moment = when == null ? "" : " در " + DATE_TIME.format(when);
        return switch (type) {
            case APPOINTMENT_BOOKED -> "یک نوبت جدید" + moment + " برای شما ثبت شد.";
            case APPOINTMENT_RESCHEDULED -> "زمان یک نوبت" + moment + " تغییر کرد.";
            case APPOINTMENT_CANCELLED -> "یک نوبت لغو شد.";
            default -> "یک به‌روزرسانی در همراه‌یار ثبت شد.";
        };
    }
}
