# ۹. معماری ایمیل و اعلان‌ها

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام کلاس‌ها، رویدادها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند.

## الف) وضعیت فعلی (As-Is)

- ماژول ویدیو (`SessionService`، `Jaas*`) هیچ تماسی با `NotificationService` یا `EmailNotificationSender` ندارد؛ نه برای شروع تماس، نه برای ورود/خروج و نه برای خطای ارائه‌دهنده ایمیل یا اعلان درون‌برنامه‌ای ساخته نمی‌شود.
- رویدادهای وب‌هوک `JaaS` (`JaasWebhookController`، `JaasWebhookProcessingScheduler`) فقط به `jaas_webhook_events` و `jaas_participant_connections` می‌نویسند و هیچ اعلانی تولید نمی‌کنند.
- **در کد فعلی وجود ندارد:** اعلان شروع/پایان تماس، اعلان `failover`، اعلان `reconnect` یا ارسال لینک جایگزین مشترک از طریق ایمیل. (انواع اعلان فعلی با مهاجرت `V38` شامل اعلان‌های تیکت هم شده‌اند.)

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- PRD برای ویدیو الزام ایمیل تعریف نکرده است؛ `failover` و `reconnect` عمدتاً از طریق پاسخ API و لاگ قابل مشاهده‌اند. اگر اعلان کاربر لازم شد، باید از `NotificationService` به‌صورت اعلان درون‌برنامه‌ای (ردیف `notifications`) باشد و نه ارسال مستقیم ایمیل از ماژول `video`.
- هیچ راز ارائه‌دهنده، `JWT` یا لینک حاوی توکن نباید در متن ایمیل/اعلان قرار بگیرد؛ لینک جایگزین مشترک نیز лишь پس از کنترل مجوز و در پاسخ API برگردانده می‌شود.
- شکست اعلان هرگز نباید تراکنش انتخاب/`failover` را برگشت بدهد (همان معناشناسی فعلی: ردیف اعلان در تراکنش، ایمیل best-effort).

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود اعلان رویدادهای ویدیو | در صورت نیاز PRD، افزودن نوع اعلان و صدا زدن `NotificationService` از سرویس ویدیو |
| خطر نشت توکن در متن اعلان | قاعدهٔ بازبینی: هیچ توکن/راز/لینک دارای توکن در ایمیل نرود |

---

محصول دو سطح اعلان دارد — **فید درون‌برنامه‌ای** (پایدار، ردیف‌های دیتابیس) و **ایمیل** (best effort) —
و دقیقاً یک کلاس مالک هر دو است: `NotificationService`. هیچ کلاس دیگری در کد مجاز به استفاده از پورت
ایمیل نیست.

## ۹.۱ اجزا

| لایه | کلاس | مسئولیت |
|---|---|---|
| فراخوان‌ها | `OtpService`، `AppointmentService`، `ReminderDispatchScheduler`، `AdminService` | تصمیم می‌گیرند *چه زمانی* چیزی باید اعلام شود |
| هاب | `notification/service/NotificationService` | نوشتن ردیف درون‌برنامه‌ای؛ ارسال ایمیل؛ تصمیم اینکه شکست ارسال کشنده است یا نه |
| مقادیر پیام | `notification/email/EmailTemplates`، `EmailMessage` | متن و محتوای هر ایمیل |
| پورت | `notification/email/EmailNotificationSender` | `EmailSendResult send(EmailMessage)` |
| آداپتور (لاگ) | `notification/email/LoggingEmailNotificationSender` | `@Profile("!prod")`، فقط لاگ |
| آداپتور (SMTP) | `notification/email/SmtpEmailNotificationSender` | `@Primary` + `@ConditionalOnProperty(prefix="spring.mail", name="host")` |
| پیکربندی انتقال | `notification/email/MailConfig` | `JavaMailSenderImpl` با STARTTLS و timeout |
| نتیجه | `notification/email/EmailSendResult` | `sent()` / `failed(reason)`؛ آداپتور هرگز پرتاب نمی‌کند |

```mermaid
flowchart LR
    OS["OtpService.sendCode"] -->|"sendOtp(email, code)"| NS["NotificationService"]
    AS["AppointmentService<br/>book/cancel/reschedule/complete"] -->|"notifyAppointment / notify"| NS
    RS["ReminderDispatchScheduler"] -->|"notifyReminder"| NS
    ADS["AdminService<br/>verify/reject"] -->|"notify"| NS
    NS -->|"save"| NR[("جدول notifications")]
    NS -->|"EmailTemplates + EmailMessage"| EP["EmailNotificationSender (پورت)"]
    EP --> SMTP["SmtpEmailNotificationSender<br/>@Primary"]
    EP --> LOG["LoggingEmailNotificationSender<br/>@Profile(!prod)"]
    SMTP --> MAILCFG["MailConfig → JavaMailSenderImpl"]
    MAILCFG --> GMAIL["سرور SMTP"]
```

## ۹.۲ پورت ایمیل و دو پیاده‌سازی آن

```java
public interface EmailNotificationSender {
    EmailSendResult send(EmailMessage message);
}
```

قرارداد عمداً **بدون پرتاب** است: آداپتور به‌جای بالا آوردن استثنا مقدار `EmailSendResult.failed(reason)`
برمی‌گرداند، تا یک گیرندهٔ خراب نتواند یک دسته را متوقف کند. `EmailMessage` یک کلاس ساده است (نه record،
تا قاعدهٔ نام‌گذاری DTO پروژه دست‌نخورده بماند) با `to`، `subject`، `body`؛ `toString()` آن فقط `to` و
`subject` را چاپ می‌کند چون بدنه ممکن است یک کد یک‌بارمصرف داشته باشد.

### `SmtpEmailNotificationSender`

- `from` = `spring.mail.from` وقتی تنظیم شده باشد، در غیر این صورت `spring.mail.username` (Gmail فقط Fromی
  را می‌پذیرد که به صندوق احرازشده تعلق داشته باشد). نام نمایشی `هم‌یار`.
- یک `MimeMessage` با `MimeMessageHelper(mime, false, "UTF-8")` می‌سازد — **متن ساده**، بدون HTML، بدون
  پیوست.
- `MessagingException`، `UnsupportedEncodingException` و `RuntimeException` (که شامل `MailException`
  اسپرینگ است) را می‌گیرد، گیرنده و دلیلی بریده‌شده (≤ ۲۰۰ کاراکتر) را لاگ می‌کند و `failed` برمی‌گرداند.
  **بدنه هرگز لاگ نمی‌شود.**
- وقتی آدرس فرستنده نیست، `failed("no sender address configured (spring.mail.username)")`
  برمی‌گرداند.

### `LoggingEmailNotificationSender`

- بیرون از پروفایل `prod` فعال است؛ **هیچ تماس شبکه‌ای انجام نمی‌دهد**.
- `email stub: to=… subject=… bodyLength=…` را لاگ می‌کند و `sent()` برمی‌گرداند.
- در اجرای `prod` این bean وجود ندارد، پس باید یک میزبان SMTP پیکربندی شود وگرنه context نمی‌تواند
  `NotificationService` را تأمین کند (نکتهٔ ریسک در §۹.۶).

### `MailConfig`

`@ConditionalOnProperty(prefix="spring.mail", name="host")` + `@EnableConfigurationProperties(
MailProperties.class)`. همان `JavaMailSender`ای را می‌سازد که Boot می‌ساخت، به‌همراه دو چیزی که پورت
ارسال Gmail نیاز دارد و Boot پیش‌فرض نمی‌گذارد:

| تنظیم | مقدار |
|---|---|
| پورت | `spring.mail.port`، پیش‌فرض ۵۸۷ |
| `mail.smtp.auth` | `true` وقتی username تنظیم شده باشد |
| `mail.smtp.starttls.enable` | `true` وقتی پورت ۵۸۷ باشد |
| timeout اتصال/خواندن/نوشتن | ۱۰٬۰۰۰ میلی‌ثانیه هر یک |
| encoding پیش‌فرض | UTF-8 |

هر مقدار همچنان از طریق `spring.mail.*` / `spring.mail.properties.*` قابل بازنویسی است.

## ۹.۳ قالب‌ها

`EmailTemplates` تنها جایی است که متن زندگی می‌کند؛ سه سازنده دارد:

| سازنده | موضوع | بدنه |
|---|---|---|
| `otp(email, code)` | `کد تایید همراه‌یار` | خوش‌آمد، کد در خط خودش، اعتبار + «اگر شما نبودید نادیده بگیرید» |
| `appointment(email, type, details, when)` | بسته به نوع: `نوبت جدید` / `تغییر زمان نوبت` / `لغو نوبت` / `اطلاع‌رسانی همراه‌یار` | یک جملهٔ مشتق از نوع و `when` به‌همراه جزئیات فراخوان |
| `reminder(email, title, remindAt)` | `یادآوری همراه‌یار` | عنوان یادآوری و مهر زمانی آن |

قالب‌بند تاریخ `yyyy-MM-dd HH:mm` در `Asia/Tehran` است (اینجا سخت‌کد شده، برخلاف بقیهٔ برنامه که از bean
`hamyar.time-zone` استفاده می‌کند).

**موتور قالب وجود ندارد**: پوشهٔ `src/main/resources/templates/` خالی است و بدنه‌ها رشته‌های Java هستند.
ایمیل HTML، بومی‌سازی فراتر از فارسی و لینک لغو اشتراک وجود ندارد.

## ۹.۴ معناشناسی تحویل برای هر رویداد

| رویداد | ردیف درون‌برنامه‌ای | ایمیل | مدیریت شکست |
|---|---|---|---|
| کد ثبت‌نام / بازیابی رمز | — | `sendOtp` | **کشنده**: `503 SRV-003`؛ کلیدهای OTP و cooldown حذف می‌شوند تا کاربر دوباره تلاش کند |
| رزرو نوبت | بیمار + پزشک | فقط بیمار (`notifyAppointment`) | ایمیل بلعیده می‌شود + `WARN` |
| جابه‌جایی / لغو نوبت | بیمار + پزشک | فقط بیمار | ایمیل بلعیده می‌شود + `WARN` |
| تکمیل نوبت | بیمار | ندارد | — |
| سررسید یادآوری (زمان‌بند) | مالک | مالک (`notifyReminder`) | ایمیل بلعیده می‌شود؛ زمان‌بند لاگ می‌کند و ردیف را برای poll بعدی ارسال‌نشده می‌گذارد |
| تأیید / رد پزشک | پزشک | ندارد | — |
| خواندن اعلان / read-all | فقط به‌روزرسانی وضعیت | ندارد | — |

مقادیر `NotificationType` در استفاده: `REMINDER_DUE`، `APPOINTMENT_BOOKED`، `APPOINTMENT_RESCHEDULED`،
`APPOINTMENT_CANCELLED`، `APPOINTMENT_COMPLETED`، `DOCTOR_VERIFIED`، `DOCTOR_REJECTED`. enum همچنین
`TEST` و `OTP` را دارد که هیچ‌کدام توسط کد فعلی در فید نوشته نمی‌شوند (OTP فقط با ایمیل سفر می‌کند؛
توصیف `NotificationController` این را صریح بیان می‌کند).

## ۹.۵ مسیر کامل از یک سرویس تا صندوق پست

```mermaid
sequenceDiagram
    autonumber
    participant S as سرویس فراخوان
    participant N as NotificationService
    participant DB as PostgreSQL
    participant T as EmailTemplates
    participant P as EmailNotificationSender
    participant M as JavaMailSenderImpl
    participant SMTP as سرور SMTP

    S->>N: notifyAppointment(recipient, type, title, body, appointmentId, startAt)
    N->>DB: INSERT notifications (entityType=APPOINTMENT, entityId)
    N->>T: appointment(recipient.email, type, body, startAt)
    T-->>N: EmailMessage(to, subject, body)
    N->>P: send(message)
    P->>M: createMimeMessage + send
    M->>SMTP: SMTP (STARTTLS، auth)
    alt موفق
        SMTP-->>M: 250 OK
        M-->>P: void
        P-->>N: EmailSendResult.sent()
        N->>N: لاگ "email sent: to=… subject=…"
    else شکست
        SMTP-->>M: خطا
        M-->>P: MailException
        P-->>N: EmailSendResult.failed(reason)
        N->>N: WARN و بلعیدن خطا
    end
```

`sendOtp` همان مسیر است با یک تفاوت: نتیجه را **بررسی** می‌کند و وقتی ارسال انجام نشده باشد
`NotificationDeliveryException` (`503 SRV-003`) پرتاب می‌کند، چون فراخوان بدون کد نمی‌تواند ادامه دهد.

## ۹.۶ ناهمزمانی، تلاش مجدد و شکاف‌های شناخته‌شده

- **پردازش ناهمزمان وجود ندارد.** ارسال در نخ درخواست (احراز هویت) یا نخ زمان‌بند (یادآوری‌ها) انجام
  می‌شود. بدون `@Async`، بدون صف، بدون outbox. یک سرور SMTP کند (تا timeoutهای ۱۰ ثانیه) پاسخ HTTP
  `send-code` را به تأخیر می‌اندازد و poll زمان‌بند را طولانی‌تر می‌کند.
- **تلاش مجدد برای ایمیل وجود ندارد.** مسیر OTP فقط به این معنا «تلاش مجدد» می‌کند که cooldown را آزاد و
  از کاربر می‌خواهد دوباره تلاش کند. ایمیل‌های نوبت و یادآوری که شکست بخورند لاگ و گم می‌شوند؛ ردیف
  درون‌برنامه‌ای می‌ماند که رکورد پایدار است.
- **لاگ تحویل وجود ندارد.** Javadoc `EmailSendResult` می‌گوید نتیجه «در `notification_deliveries` ثبت
  می‌شود»، اما آن جدول در `V8__remove_family_contacts.sql` حذف شده است؛ این کامنت کهنه است و هیچ تاریخچهٔ
  تحویلی هیچ‌جا ذخیره نمی‌شود.
- **کوپلینگ bean در production.** `LoggingEmailNotificationSender` با `@Profile("!prod")` است و
  `SmtpEmailNotificationSender` به `spring.mail.host` نیاز دارد. چون `application.properties` مقدار
  `spring.mail.host=smtp.gmail.com` را سخت‌کد کرده، context در `prod` همیشه آداپتور SMTP را می‌گیرد —
  اما اگر آن خط روزی حذف شود، اجرای `prod` با خطای «no qualifying bean of type EmailNotificationSender»
  شکست می‌خورد نه با تنزل به لاگ. این تقریباً آگاهانه است (شکست پرسروصدا)، اما کوپلینگ ضمنی‌ای است که
  باید بدانید.
- **یک آدرس برای هر پیام.** بدون CC/BCC، بدون reply-to، بدون opt-out به‌ازای کاربر: آدرس ایمیل خود مالک
  تنها گیرنده است، چون جدول‌های مخاطب خانوادگی حذف شده‌اند.

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (عدم استفادهٔ ماژول ویدیو از ایمیل/اعلان و نبود اعلان `failover`)، ب (سیاست هدف برای اعلان اختیاری درون‌برنامه‌ای و ممنوعیت نشت توکن/راز) و ج (شکاف) اضافه شد.
