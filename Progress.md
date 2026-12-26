# وضعیت و پیشرفت پروژه (Progress)

> **راهنمای جهت‌دهی:** همهٔ توضیحات این سند فارسی و راست‌به‌چپ است و نام فازها، مسیر فایل‌ها، کلاس‌ها، `endpoint`ها و مقادیر فنی داخل بک‌تیک قرار گرفته‌اند. جدول‌ها با سرستون فارسی نوشته شده‌اند و مقادیر فنی در ستون‌ها داخل بک‌تیک‌اند. مبنای همهٔ ادعاهای «وضعیت فعلی» بازبینی مستقیم کد مخزن است.

> **یادداشت منبع:** فایل `PRD` در `backend/docs/PRD.md` قرار دارد. شماره‌گذاری و عنوان فازهای جدول زیر مطابق فهرستی است که در بازبینی اولیه آمده بود. توجه کنید که `infra/jitsi/README.md` شماره‌گذاری داخلی خودش را دارد (پشتهٔ `Jitsi` را «Phase 2» و اتصال بک‌اند را «Phase 4»)؛ این سند از شماره‌گذاری چهار فاز آن بازبینی پیروی می‌کند.

---

## ۱. خلاصهٔ وضعیت

- **این خلاصه بازبینی اولیه است؛ تغییرات و نتایج Phase 1 (Stages 1–7A) و Final Verification در بخش ۱.۱ و جزئیات Phase 2 در بخش ۲.۲ آمده است.** در آن بازبینی اولیه، کار انجام‌شده فقط به‌روزرسانی مستندات معماری بود.
- **وضعیت نهایی Phase 1:** مراحل `Stages 1–7A` و `Phase 1 Final Verification` کامل شدند. وضعیت نهایی `VERIFIED_WITH_LIMITATIONS` است؛ این وضعیت به معنای تکمیل تأیید در محیط تولید نیست. محدودیت‌های Phase 1 در بخش ۱.۱ دست‌نخورده باقی مانده‌اند.
- **وضعیت Phase 2:** پیاده‌سازی‌شده و به‌صورت رسمی بسته‌شده با وضعیت `VERIFIED_WITH_LIMITATIONS`. `Stage 2.5.4` یک بازبینی فقط‌خواندنی بود که نتیجهٔ آن `VERIFIED_WITH_LIMITATIONS` گزارش شد و تأیید مالک پس از آن Phase 2 را رسمیاً بست. پوشش مسیرهای لینک جایگزین در `EndpointRouteCoverageTest` در `Stage 2.7.1` اضافه شد؛ محدودیت‌های غیرمسدودکننده و کارهای بعدی جداگانه پیگیری می‌شوند و Phase 2 را باز نمی‌کنند.
- یکپارچه‌سازی اصلی ویدیو همچنان `JAAS` است. در Phase 2، **لینک جایگزین مشترک Google Meet** به‌صورت جریان دستی و جداگانه اضافه شد: پزشک نشانی را ثبت می‌کند و بک‌اند آن را اعتبارسنجی، ذخیره و با کنترل مجوز و انقضا برای پزشک و بیمار همان نوبت برمی‌گرداند. این قابلیت آداپتور ارائه‌دهنده، انتخاب خودکار ارائه‌دهنده یا `failover` نیست.
- لایهٔ انتزاع ارائه‌دهنده، سرویس انتخاب، پایش سلامت، `failover` و `reconnect` همچنان وجود ندارند.
- پشتهٔ `Self-hosted Jitsi` در `infra/jitsi/` آماده شده اما **اجرا نشده** و هیچ اتصالی از بک‌اند به آن وجود ندارد.
- شمارش‌های خط پایهٔ پیش از Phase 2 (`c1d9ad6`): **۲۸ کنترلر** (`*Controller.java`)، **۴۴ کلاس `@Entity`**، **۴۳ مهاجرت ردیابی‌شده** (`V1`–`V42` و `V44`) و **۱۳۴ فایل `*Test*.java`**. فایل‌های Phase 2 در `Stage 2.8.9` commit شدند و در `Stage 2.8.10` با `fast-forward` در `main` محلی ادغام شدند؛ اکنون `main` و `feature/multi-provider-phase-1-2` هر دو روی `f94ff07` هستند و `main` **۲۹ کنترلر**، **۴۴ موجودیت**، **۴۴ مهاجرت ردیابی‌شده** (`V45` نیز commit شده) و **۱۴۱ فایل تست** دارد. `V43` تنها فایل مهاجرت ردیابی‌نشده است و شمار فایل‌های مهاجرت در درخت کاری ۴۵ است. این ادغام فقط محلی بود، merge commit ساخته نشد، تغییرها به هیچ remote ارسال نشده‌اند و `origin/main` تغییر نکرده است. `V45` به پایگاه‌دادهٔ عملیاتی/تولید اعمال نشده است؛ اجرای آن در محیط جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1` و `Stage 2.8.4` شواهد تاریخی است. همچنین **۱۸ سند** در `backend/docs/backend-architecture/` (شامل `README.md` و سند `17`) وجود دارد.

### ۱.۱. به‌روزرسانی Phase 1 (Stages 1–7A) و Final Verification

- **وضعیت Phase 1:** مراحل `Stages 1–7A` کامل شدند و `Phase 1 Final Verification` انجام شد. وضعیت نهایی: `VERIFIED_WITH_LIMITATIONS`. قرارداد تأییدشدهٔ `JaaS` پیاده‌سازی شده و تست‌های رگرسیون موجود قبول شدند. این وضعیت به معنای تکمیل تأیید در محیط تولید نیست.
- `GET /appointments/{id}/session`: با `JaaS` غیرفعال، درخواست‌های مجاز و واجد شرایط `200` با اطلاعات ذخیره‌شدهٔ جلسه و `joinUrl=null` و `meeting=null` می‌دهند؛ ارتقای چرخهٔ عمر جلسه (`SCHEDULED` به `IN_PROGRESS`) مستقل از در دسترس بودن `JaaS` انجام می‌شود؛ در مسیر غیرفعال هیچ تعامل توکن یا اتاق با `JaaS` صورت نمی‌گیرد؛ با `JaaS` فعال، بک‌اند اطلاعات جلسه شامل `meeting.room`، توکن و انقضا را برمی‌گرداند؛ پزشک و بیمار همان اتاق نوبت را دریافت می‌کنند.
- `PUT /appointments/{id}/session/link`: با `JaaS` غیرفعال، پس از بررسی‌های موجود مجوز، وضعیت و اعتبارسنجی نشانی، لینک ذخیره می‌شود و پاسخ `joinUrl=null` و `meeting=null` دارد؛ با `JaaS` فعال، رفتار موجود `422 BIZ-010` حفظ می‌شود و ذخیره‌سازی ناخواسته‌ای رخ نمی‌دهد.
- فیلد `API` برابر `meeting.room` است؛ ویژگی داخلی فرانت‌اند `JaasMeeting.roomName` یک جزئیات پیاده‌سازی باقی می‌ماند و در `API` وجود ندارد.
- فرانت‌اند: اطلاعات جلسه در بارگذاری صفحهٔ نوبت برای وضعیت‌های پشتیبانی‌شده دریافت می‌شود؛ دکمهٔ ورود فقط وقتی پیکربندی معتبر جلسه در دسترس باشد نمایش داده می‌شود؛ اقدام ورود دوباره اطلاعات جلسه را تازه می‌گیرد و از توکن و اتاق تازه استفاده می‌کند؛ پیکربندی‌های منقضی یا نامعتبر رد می‌شوند؛ محافظت‌های کلیک تکراری، درخواست کهنه، جداسازی از صفحه (`unmount`) و نمونهٔ تکراری `Jitsi` با تست پوشش داده شده‌اند. تماس مرورگر واقعی تست نشده است.
- شواهد تست (اجرای تازه): مجموعهٔ رگرسیون Phase 1 بک‌اند شامل تست‌های `video`، `SessionServiceTest`، `SessionControllerTest`، `AttendanceReportControllerTest`، `AttendanceReportServiceTest`، `JaasWebhookControllerTest`، `AppointmentServiceTest`، `PaymentServiceTest`، `NotificationServiceTest` و `AuthServiceTest`: ۳۹۱ تست اجرا شد، ۰ خرابی، ۰ خطا، و ۴۰ تست به دلیل در دسترس نبودن `HAMYAR_PG_TEST_URL` رد شد (۲۰ تست `AttendanceReportPostgresIntegrationTest`، ۱۳ تست `JaasAttendanceEndToEndAcceptanceTest` و ۷ تست `JaasWebhookPostgresTransactionTest`). فرانت‌اند: ۳۹ فایل تست و ۳۰۲ تست قبول شد و `type-check` بدون خطا بود؛ تست‌های هدفمند فرانت‌اند (`AppointmentDetailPage.test.tsx`، `JaasMeeting.test.tsx` و `appointmentService.test.ts`) نیز ۳ فایل و ۵۰ تست قبول شدند. تست‌های ردشدهٔ PostgreSQL قبول‌شده محسوب نمی‌شوند.
- محدودیت‌های باقی‌مانده:
  - تست‌های یکپارچه‌سازی مبتنی بر PostgreSQL تأیید نشده‌اند.
  - رفتار `Flyway`/پایگاه‌داده تست نشد.
  - پذیرش توکن زندهٔ `JaaS` و تحویل وب‌هوک تست نشد.
  - تماس مرورگری واقعی دوکاربرهٔ پزشک/بیمار تست نشد.
  - اعتبارسنج کامل `OpenAPI 3.1` در دسترس نبود؛ تأیید با تجزیهٔ `YAML`، بررسی‌های هدفمند و بررسی‌های ارجاع داخلی انجام شد.
  - تست‌های فرانت‌اند از ماژول‌های شبیه‌سازی‌شدهٔ `API`/`Jitsi` استفاده کردند.
  - مشاهدهٔ فرانت‌اند دربارهٔ نبودن `expiresAt` یک سخت‌سازی کم‌اهمیت (`low-severity hardening`) است، نه نقص تأییدشدهٔ قرارداد بک‌اند.
  - ناسازگاری از پیش موجود طرح پاسخ‌های خطای `PUT` در `OpenAPI` یک محدودیت مستندات است، نه نقص جدید Phase 1.
- مهاجرت و محدوده: `V43__jaas_doctor_call_start.sql` خارج از محدودهٔ Phase 1 باقی می‌ماند؛ اجرا یا تغییر داده نشد؛ خط پایهٔ مهاجرت `main` باقی می‌ماند؛ هیچ عملیات پایگاه‌داده یا `Flyway` انجام نشد. رفتار Appointment Lifecycle، Payment، Authentication و Notification به‌طور عمدی تغییر نکرد. هیچ پیاده‌سازی انتخاب ارائه‌دهنده یا `failover` خودکار معرفی نشد.

---

## ۲. وضعیت فازهای PRD

| فاز | عنوان | وضعیت کلی | شواهد در کد | کار باقی‌مانده |
|---|---|---|---|---|
| ۱ | تکمیل `JaaS` | **Stages 1–7A کامل شد؛ Final Verification: `VERIFIED_WITH_LIMITATIONS`** | `JaasTokenIssuer`، `JaasRoomService`، `JaasWebhookController`، `JaasSignatureVerifier`، پردازش وب‌هوک، `JaasAttendanceService`، گزارش حضور، `SessionService`، `V19`–`V23`؛ قرارداد `JaaS` در Phase 1 Stages 1–7A پیاده‌سازی و تأیید شد (بخش ۱.۱) | در محدودهٔ تأییدشدهٔ Phase 1 کار باقی‌مانده‌ای نیست؛ محدودیت‌های تأیید در بخش ۱.۱ آمده است. قرارداد چندارائه‌دهنده‌ای، انتخاب ارائه‌دهنده، `failover` و `reconnect` هدف فازهای بعدی/معماری‌اند و شرط تکمیل Phase 1 نیستند |
| ۲ | لینک جایگزین مشترک (`Shared Fallback Link`) | **بسته‌شدهٔ رسمی با وضعیت `VERIFIED_WITH_LIMITATIONS` (تأیید مالک پس از `Stage 2.5.4`)** | `FallbackLinkController`، `FallbackLinkService`، `GoogleMeetUrlValidator`، `FallbackLinkProperties`/`FallbackLinkConfig`، DTOهای `FallbackLinkRequest`/`FallbackLinkResponse`، فیلدهای `VirtualSession` و مهاجرت `V45` (فایل‌های جدید و `V45` در `Stage 2.8.9` commit شدند و در `Stage 2.8.10` با `fast-forward` در `main` محلی ادغام شدند؛ هنوز به هیچ remote ارسال نشده‌اند)؛ مسیرهای `GET`/`PUT /appointments/{id}/session/fallback-link` و تست‌های بک‌اند/فرانت‌اند مربوط (بخش ۲.۲) | کارهای بعدی جداگانه (بخش ۲.۲)؛ محدودیت‌های تأیید و نبود E2E مرورگری واقعی همچنان برجاست و Phase 2 را باز نمی‌کند |
| ۳ | `Self-hosted Jitsi` | **شروع نشده؛ فقط زیرساخت آماده است** | `infra/jitsi/docker-compose.yaml` (چهار سرویس `web`، `prosody`، `jicofo`، `jvb`)، `infra/jitsi/README.md`، `infra/jitsi/gen-passwords.sh` و `infra/nginx/meet.conf.example` | راه‌اندازی واقعی پشته، افزودن پیکربندی `HAMYAR_JITSI_*`، آداپتور توکن `HS256` و `healthCheck` در بک‌اند |
| ۴ | انتخاب متمرکز ارائه‌دهنده و `failover` خودکار | **شروع نشده** | هیچ کدی برای `ProviderSelectionService`، `Provider`، `ProviderStatus`، `VideoProvider`، `failover` یا `reconnect` وجود ندارد (جست‌وجوی کد نتیجه‌ای نداد) | پیاده‌سازی انتخاب متمرکز، پایش سلامت، جدول `failover`، بازگشت کنترل‌شده و رویدادهای مشاهده‌پذیری |

### ۲.۱. جزئیات فاز ۱ (تکمیل `JaaS`)

**آنچه وجود دارد (تأییدشده از کد):**

- ورود به جلسه: `GET /appointments/{id}/session` در `SessionController` با پنجرهٔ ۱۵ دقیقه پیش از شروع تا پایان نوبت؛ فقط پزشک و بیمار همان نوبت از طریق `AppointmentRepository.findByIdForParty`؛ پاسخ با `Cache-Control: no-store`. با `JaaS` غیرفعال، درخواست‌های مجاز و واجد شرایط پاسخ `200` با دادهٔ ذخیره‌شده و `joinUrl=null`/`meeting=null` می‌دهند، ارتقای `SCHEDULED` به `IN_PROGRESS` مستقل از `JaaS` انجام می‌شود، و هیچ تعامل توکن یا اتاق با `JaaS` رخ نمی‌دهد. با `JaaS` فعال، پاسخ `joinUrl`، `meeting.room`، توکن و انقضا دارد و پزشک و بیمار همان اتاق نوبت را دریافت می‌کنند.
- توکن: `JaasTokenIssuer` توکن `RS256` با هدر `kid`، `iss=chat`، `aud=jitsi`، `sub=<AppId>`، `room`، `context.user` (فقط پزشک `moderator="true"`) و `features` خاموش؛ عمر محدود به ۱۰ دقیقه پس از پایان نوبت.
- اتاق: `MeetingUrlGenerator` نام `hamyar-<32 hex>` می‌سازد و `JaasRoomService.roomFor` آن را روی `availability_slots.meeting_url` تثبیت می‌کند؛ هیچ تماس خلق اتاق با `JaaS` زده نمی‌شود.
- وب‌هوک: `POST /webhooks/jaas` در `JaasWebhookController`؛ بدنهٔ خام حداکثر ۱۰۰KB، بررسی امضای `X-Jaas-Signature` با `HMAC-SHA256` و تلورانس ۳۰۰ ثانیه پیش از تجزیه؛ ذخیرهٔ `idempotent` در `jaas_webhook_events`.
- پردازش: `JaasWebhookClaimService`، `JaasWebhookEventProcessor`، `JaasWebhookProcessingScheduler` با قفل، اجارهٔ ۳۰۰ ثانیه، حداکثر ۵ تلاش و `back-off` نمایی؛ تحمل رویدادهای تکراری و خارج از ترتیب در `JaasParticipantConnectionService`.
- حضور: `JaasAttendanceService`، `AttendanceReportService` و `GET /appointments/{id}/attendance-report`.
- مهاجرت `V43__jaas_doctor_call_start.sql` خارج از محدودهٔ Phase 1 و بخشی از خط پایهٔ `main` نیست؛ اجرا یا تغییر داده نشد و هیچ عملیات پایگاه‌داده یا `Flyway` انجام نشد.
- مدل داده (در Phase 1): `VirtualSession` فیلدهای `id`، `appointment`، `startedAt`، `endedAt`، `recordingUrl`، `status`، `createdAt` و `updatedAt` را دارد؛ در Phase 2 دو فیلد nullable برای لینک جایگزین اضافه شد (بخش ۲.۲).

**قابلیت‌های خارج از محدودهٔ تأییدشدهٔ Phase 1 (هدف فازهای بعدی معماری):**

- `VirtualSession` فیلدهای `provider`، `room_name`، `meeting_url`، `provider_status`، `fallback_reason` و `failover_count` را ندارد و این فیلدها بخشی از Phase 1 نیستند.
- `endpoint`های وضعیت ارائه‌دهنده، پایان صریح جلسه و `reconnect` وجود ندارند و بخشی از Phase 1 نیستند.
- انتخاب ارائه‌دهنده و لایهٔ انتزاع وجود ندارد و `SessionService` مستقیماً به کلاس‌های `JaaS` وابسته است؛ این وضعیت با محدودهٔ تأییدشدهٔ Phase 1 سازگار است.
- رویدادهای ساختاریافته برای انتخاب/`failover`/`reconnect` و متریک وجود ندارند.

**آنچه تأیید شد:**

- موجود بودن **۱۷ فایل تست در `backend/src/test/java/ir/ArkByte/hamyar/video/`** در وضعیت فعلی (۱۵ فایل در زمان تأیید Phase 1؛ دو فایل Phase 2 یعنی `video/config/FallbackLinkPropertiesTest` و `video/service/GoogleMeetUrlValidatorTest` نیز اکنون در همان مسیر هستند)؛ از جمله `JaasTokenIssuerTest`، `JaasSignatureVerifierTest`، `JaasRoomServiceTest`، `JaasWebhookIntakeServiceTest`، `JaasWebhookProcessingTest`، `JaasWebhookPostgresTransactionTest`، `JaasAttendanceEndToEndAcceptanceTest` و `AttendanceReportPostgresIntegrationTest`.
- موجود بودن تست‌های مرتبط بیرون از پوشهٔ `video`: `controller/SessionControllerTest`، `controller/JaasWebhookControllerTest`، `controller/AttendanceReportControllerTest`، `service/SessionServiceTest` و `service/AttendanceReportServiceTest`.
- موجود بودن ابزارهای تست در `backend/pom.xml`: `Spring Boot` 4.1.2، `Java` 25، `jjwt` 0.13.0، `Testcontainers` 1.21.4 و استارترهای تست `Spring Boot`.
- **محدودیت تأیید در بازبینی اولیه:** در آن مرحله تست‌ها اجرا نشدند؛ فقط وجود و محتوای آن‌ها از روی فایل‌های تست بررسی شد. نتایج اجرای Phase 1 و محدودیت‌های تأیید در بخش ۱.۱ آمده است؛ وضعیت نهایی `VERIFIED_WITH_LIMITATIONS` است و به معنای تأیید در محیط تولید نیست.

### ۲.۲. جزئیات فاز ۲ (لینک جایگزین مشترک)

- **وضعیت:** پیاده‌سازی‌شده و به‌صورت رسمی بسته‌شده با وضعیت `VERIFIED_WITH_LIMITATIONS`. `Stage 2.5.4` یک بازبینی فقط‌خواندنی بود که نتیجهٔ آن `VERIFIED_WITH_LIMITATIONS` گزارش شد و تأیید مالک پس از آن Phase 2 را رسمیاً بست. پوشش مسیرهای لینک جایگزین در `EndpointRouteCoverageTest` در `Stage 2.7.1` اضافه شد؛ محدودیت‌های غیرمسدودکننده و کارهای بعدی ثبت‌شده جداگانه پیگیری می‌شوند. همهٔ تغییرات Phase 2 (پیاده‌سازی، تست‌ها و مستندات) در شاخهٔ `feature/multi-provider-phase-1-2` در شش commit ثبت شده‌اند و `V45` دقیقاً یک‌بار در همان شاخه commit شده است؛ این شاخه در `Stage 2.8.10` با `fast-forward` در `main` محلی ادغام شد (بدون merge commit) و هنوز به هیچ remote ارسال نشده است. `V45` به پایگاه‌دادهٔ عملیاتی/تولید اعمال نشده است؛ اجرای آن در محیط جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1` و `Stage 2.8.4` شواهد تاریخی است.
- **دامنهٔ تأییدشده:** ارائه‌دهندهٔ لینک جایگزین **Google Meet** است. پزشک همان نوبت، نشانی Google Meet را **دستی** ثبت می‌کند. هیچ اتصال یا یکپارچه‌سازی با Google Calendar یا Google Meet API وجود ندارد؛ بک‌اند فقط نشانی را اعتبارسنجی و ذخیره می‌کند. این جریان جدا از `JaaS` است و رفتار موجود `JaaS` و `SessionService.updateLink` تغییر نکرده است. این کار آداپتور ارائه‌دهنده، انتخاب خودکار ارائه‌دهنده یا `failover` نیست.
- **`GET /appointments/{id}/session/fallback-link`:** برای پزشک و بیمار همان نوبت با احراز هویت و کنترل مالکیت `findByIdForParty` در دسترس است؛ وضعیت‌های `PENDING`، `CONFIRMED` و `COMPLETED` را تا زمانی که لینک معتبر است می‌پذیرد؛ بازیابی پس از پایان نوبت تا انقضا ادامه دارد. نوبت حضوری و لینک منقضی `422 BIZ-010`، وضعیت نامجاز `409 BIZ-004`، و نبود نوبت/نشست/لینک `404 RES-001` می‌دهند. پاسخ `FallbackLinkResponse` شامل `appointmentId`، `url` و `expiresAt` است. سربرگ‌های `Cache-Control: no-store` و `Pragma: no-cache` تنظیم می‌شوند.
- **`PUT /appointments/{id}/session/fallback-link`:** فقط برای نقش `DOCTOR` با `@PreAuthorize("hasRole('DOCTOR')")` و مالکیت پزشک همان نوبت (`findByIdAndDoctorUserIdForUpdate`) مجاز است. بدنه `{ url }` است. وضعیت‌های `PENDING` و `CONFIRMED` و زمان پیش از `appointment.endAt` پذیرفته می‌شوند؛ در یا پس از `appointment.endAt` ثبت یا جایگزینی با `422 BIZ-010` رد می‌شود. اعتبارسنجی `GoogleMeetUrlValidator` فقط قالب `https://meet.google.com/xxx-xxxx-xxx` را می‌پذیرد و خطای آن `422 VAL-010` روی فیلد `url` است. نبود نشست مجازی `404 RES-001` است و نشست ساخته نمی‌شود.
- **قواعد نوشتن و هم‌زمانی:** لینک معتبر فعلی با همان `url` پاسخ یکسان (`idempotent`) می‌دهد؛ `url` معتبر متفاوت با `409 BIZ-004` رد می‌شود؛ لینک منقضی فقط پیش از `appointment.endAt` قابل جایگزینی است. برای نوشتن هم‌زمان، ابتدا ردیف نوبت و سپس ردیف نشست مجازی قفل می‌شوند (`findByIdAndDoctorUserIdForUpdate` و `findByAppointmentIdForUpdate`). `@DynamicUpdate` روی `VirtualSession` به‌روزرسانی‌های ستون‌های نامرتبط نشست را حفظ می‌کند.
- **انقضا و پیکربندی:** انقضا برابر `appointment.endAt` به‌علاوهٔ حاشیهٔ قابل تنظیم `hamyar.fallback-link.expiration-margin` است (پیش‌فرض `10m`، متغیر محیطی `HAMYAR_FALLBACK_LINK_EXPIRATION_MARGIN`؛ مقدار باید مثبت باشد). این تنظیم مستقل از تنظیمات توکن `JaaS` است.
- **پایگاه‌داده (`V45__virtual_session_fallback_link.sql`):** ستون‌های nullable `fallback_link_url VARCHAR(500)` و `fallback_link_expires_at TIMESTAMPTZ` را اضافه می‌کند و محدودیت‌های `CHECK` برای جفت‌بودن NULL و شکل نشانی دارد. `V45` **فقط** مهاجرت لینک جایگزین مشترک است و هیچ فیلد انتخاب ارائه‌دهنده یا `provider_status`/`fallback_reason`/`failover_count` اضافه نمی‌کند. `V45` در شاخهٔ `feature/multi-provider-phase-1-2` دقیقاً یک‌بار commit شده و در `Stage 2.8.10` با `fast-forward` در `main` محلی ادغام شده است؛ به پایگاه‌دادهٔ عملیاتی/تولید اعمال نشده است. `V45` در `Stage 2.2.1` و `Stage 2.8.4` در محیط‌های جداگانهٔ موقت PostgreSQL 16 تأیید شد؛ این موارد شواهد تاریخی‌اند. `V43` همچنان ردیابی‌نشده و دست‌نخورده است.
- **فرانت‌اند:** `FallbackLinkSection` در `AppointmentDetailPage` برای پزشک و بیمار در نوبت‌های `VIRTUAL` با وضعیت‌های `PENDING`/`CONFIRMED`/`COMPLETED` نمایش داده می‌شود. پزشک فقط پیش از `endAt` و در نبود لینک معتبر فرم ثبت می‌بیند؛ بیمار فقط خواندن، کپی و بازکردن دارد. تایمر انقضا بر پایهٔ `expiresAt` سرور است. این بخش از `JaaS` مستقل است.
- **شواهد تأیید (تاریخی، نه اجرای مجدد در این مرحله):**
  - فرانت‌اند در `Stage 2.3.5`: ۴۰ فایل تست و ۴۰۶ تست قبول شدند (تست‌های هدفمند: سرویس ۱۱، کامپوننت ۶۷، صفحهٔ نوبت ۷۲)؛ بررسی `TypeScript` و ساخت تولید (`npm run build`) نیز قبول شدند. هشدار موجود اندازهٔ بستهٔ `index-DwbA-d2B.js` (حدود ۸۳۵٫۳۴ kB) باقی است.
  - بک‌اند (گزارش تاریخی `Stage 2.2.1`): ۷ فایل تست و ۸۲ متد `@Test` وجود دارد: ۷۶ تست غیر PostgreSQL و ۶ تست وابسته به PostgreSQL (`HAMYAR_PG_TEST_URL`). شش تست PostgreSQL در `Stage 2.2.1` روی پایگاه‌دادهٔ موقت و جداگانهٔ PostgreSQL 16 قبول شد و مهاجرت `V45` در همان محیط و بدون `V43` اجرا شد؛ هم‌زمانی نیز در همان گزارش تاریخی به‌صورت «قبول‌شده» گزارش شد. این تست‌ها در `Stage 2.3.5`، `Stage 2.4`، `Stage 2.5.0` و `Stage 2.5.4` اجرا نشدند؛ در `Stage 2.7.1` مجموعهٔ کامل بک‌اند روی H2 اجرا شد (۱۲۵۹ تست، ۰ شکست، ۱۳۶ ردشده) و شش تست PostgreSQL-gated به دلیل تنظیم‌نبودن `HAMYAR_PG_TEST_URL` رد شدند.
  - بک‌اند در `Stage 2.7.1` (اجرای واقعی، نه اجرای مجدد در این مرحله): تست متمرکز `EndpointRouteCoverageTest` قبول شد (۱ تست) و مجموعهٔ کامل H2 با `./mvnw test` ۱۲۵۹ تست اجرا، ۰ شکست، ۰ خطا و ۱۳۶ تست ردشده داشت؛ شش تست PostgreSQL-gated لینک جایگزین اجرا نشدند.
  - **شواهد تاریخی `Stage 2.8.4` (نه اجرای مجدد در این مرحله):** یک کانتینر دورریختنی و جداگانهٔ PostgreSQL 16.16 ایجاد شد؛ `VirtualSessionFallbackLinkPostgresIntegrationTest` ۶ تست را با ۰ شکست، ۰ خطا و ۰ ردشده قبول کرد. مهاجرت‌های `V1` تا `V42`، `V44` و `V45` اعمال شدند و `V43` عمداً حذف شد؛ `V45` بدون `V43` اعمال شد و اعتبارسنجی طرح Hibernate با `ddl-auto=validate` قبول شد. بازبینی مستقل طرح، `fallback_link_url VARCHAR(500) NULL`، `fallback_link_expires_at TIMESTAMPTZ NULL` و محدودیت‌های `ck_vsessions_fallback_link_pair` و `ck_vsessions_fallback_link_url` را تأیید کرد. کانتینر و حجم ناشناس آن پس از تأیید حذف شدند؛ هیچ کد، تست، مهاجرت یا وضعیت Git در `Stage 2.8.4` تغییر نکرد.
- **محدودیت‌های باقی‌مانده:** تماس مرورگری واقعی دوکاربره (E2E) تست نشد؛ تأیید زندهٔ Google Meet انجام نشد؛ تست فرانت‌اند برای پاسخ منقضی‌شدهٔ `GET` بک‌اند به‌صورت اختصاصی وجود ندارد؛ ادعای ترتیب DOM در سطح صفحه وجود ندارد؛ تست مسیر نقش `ELDERLY` وجود ندارد؛ هشدار اندازهٔ بستهٔ فرانت‌اند باقی است؛ محدودیت‌های باقی‌ماندهٔ Phase 1 (بخش ۱.۱) همچنان جدا و بدون تغییر باقی هستند.

### ۲.۳. جزئیات فاز ۳ (`Self-hosted Jitsi`)

- **وضعیت:** شروع نشده است؛ فقط زیرساخت آماده است، اجرا نشده و به بک‌اند متصل نیست.
- `infra/jitsi/docker-compose.yaml` با نام پروژهٔ `hamyar-jitsi` چهار سرویس دارد: `web`، `prosody`، `jicofo` و `jvb` (تصاویر `ghcr.io/jitsi/*:stable-11509-2`).
- `web` روی `127.0.0.1:8000` و `127.0.0.1:8443` (پشت پروکسی لبه)، `jicofo` روی `127.0.0.1:8888` و `jvb` روی `127.0.0.1:8080`؛ تنها پورت عمومی برای رسانه **`UDP 10000` روی `jvb`** است.
- این پشته از `compose.yaml` ریشه (`hamyar-hibernate`) جداست و در `compose.yaml` ریشه هیچ سرویس `Jitsi` وجود ندارد.
- `infra/jitsi/README.md` تصریح می‌کند پشته «prepared, **not started**» است و متغیرهای بک‌اند `HAMYAR_JITSI_DOMAIN`، `HAMYAR_JITSI_APP_ID`، `HAMYAR_JITSI_APP_SECRET`، `HAMYAR_JITSI_TOKEN_TTL` و `HAMYAR_JITSI_ENABLED` هنوز به `compose.yaml` اضافه نشده‌اند.
- در کد بک‌اند هیچ آداپتور، پیکربندی `hamyar.jitsi.*` یا صدور توکن `HS256` برای `Self-hosted Jitsi` وجود ندارد.

### ۲.۴. جزئیات فاز ۴ (انتخاب متمرکز ارائه‌دهنده و `failover` خودکار)

- **وضعیت:** شروع نشده است.
- هیچ پیاده‌سازی انتخاب ارائه‌دهنده یا `failover` خودکار در Phase 1 معرفی نشد.
- هیچ‌کدام از `VideoProvider`، `ProviderSelectionService`، `Provider`، `ProviderStatus`، `healthCheck`، جدول `failover` یا `reconnect` در `backend/src` وجود ندارند.
- `application.properties` تنظیمات `hamyar.jaas.*` و `hamyar.fallback-link.expiration-margin` را دارد و هیچ تنظیمی برای انتخاب ارائه‌دهنده یا سلامت وجود ندارد.

---

## ۳. مستندات تکمیل‌شده

همهٔ ۱۷ فایل موجود در `backend/docs/backend-architecture/` به‌روزرسانی شدند و یک سند جدید (سند `17`) ساخته شد:

| # | مسیر | نوع تغییر |
|---|---|---|
| ۰ | `backend/docs/backend-architecture/README.md` | افزودن «راهنمای جهت‌دهی»، بخش‌های الف/ب/ج و تغییرات؛ اصلاح شمارش‌ها (۲۸ کنترلر، ۴۴ موجودیت، ۴۳ مهاجرت ردیابی‌شده و ردیابی‌نشدن `V43`، ۱۳۴ فایل تست) و افزودن پیوند سند ۱۷ |
| ۱ | `backend/docs/backend-architecture/01-system-overview.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات با ارجاع به کد |
| ۲ | `backend/docs/backend-architecture/02-overall-architecture.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصریح اختلاف نمودارهای قدیمی با ۴۴ موجودیت فعلی |
| ۳ | `backend/docs/backend-architecture/03-modules-and-packages.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصریح پکیج‌های `assistant`، `payment`، `wallet`، `ticket` و `video` |
| ۴ | `backend/docs/backend-architecture/04-architectural-layers.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ اصلاح شمارش‌های کهنه |
| ۵ | `backend/docs/backend-architecture/05-api-and-endpoints.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصریح `endpoint`های جلسه و وب‌هوک و قرارداد بدون تغییر شکستنی |
| ۶ | `backend/docs/backend-architecture/06-authentication-and-authorization.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصریح مجوز وب‌هوک عمومی `POST /webhooks/jaas` و مالکیت نوبت |
| ۷ | `backend/docs/backend-architecture/07-database-architecture.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصریح ۴۳ مهاجرت ردیابی‌شده، ردیابی‌نشدن `V43` و جدول‌های `JaaS` |
| ۸ | `backend/docs/backend-architecture/08-redis-and-caching.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات |
| ۹ | `backend/docs/backend-architecture/09-email-and-notifications.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات |
| ۱۰ | `backend/docs/backend-architecture/10-configuration-and-startup.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصریح پیکربندی فعلی `hamyar.jaas.*` و نبود `HAMYAR_JITSI_*` |
| ۱۱ | `backend/docs/backend-architecture/11-business-execution-flows.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ افزودن جریان هدف انتخاب/`failover` در کنار جریان فعلی `JaaS` |
| ۱۲ | `backend/docs/backend-architecture/12-module-dependencies.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصریح وابستگی مستقیم `appointment` به `video` (`JaaS`) |
| ۱۳ | `backend/docs/backend-architecture/13-error-handling-and-validation.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصریح کدهای `422 BIZ-010`، `503 SRV-002` و `401 AUTH-013` |
| ۱۴ | `backend/docs/backend-architecture/14-testing-architecture.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات؛ تصحیح ادعای «بدون `Testcontainers`» و افزودن ۱۵ فایل تست `video` |
| ۱۵ | `backend/docs/backend-architecture/15-architectural-evaluation.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات |
| ۱۶ | `backend/docs/backend-architecture/16-developer-learning-roadmap.md` | افزودن راهنما، وضعیت فعلی/هدف/شکاف و تغییرات |
| ۱۷ | `backend/docs/backend-architecture/17-video-provider-architecture.md` | **سند جدید:** طراحی کامل هدف چندارائه‌دهنده، جدول `failover`، فیلدهای `VirtualSession`، امنیت، مشاهده‌پذیری، قرارداد `API` و شکاف‌ها |
| — | `Architecture.md` (ریشه) | **سند جدید:** نمای کلی فعلی و هدف معماری ویدیو با نمودار `Mermaid` |
| — | `Progress.md` (ریشه) | **سند جدید:** همین سند؛ وضعیت فازها و مستندات تکمیل‌شده |
| — | `Testing-Strategy.md` (ریشه) | **سند جدید:** سطوح تست، ۱۷ سناریوی PRD، رگرسیون و معیارهای پذیرش |

**تغییرات کد در مرحلهٔ مستندسازی اولیه:** در آن مرحله هیچ فایل جاوا یا مهاجرت یا پیکربندی اجرایی تغییر نکرد. تغییرات کد Phase 1 (Stages 1–7A) در درخت کاری جاری اعمال شده و در بخش ۱.۱ گزارش شده است.

---

## ۴. شکاف‌های معماری خارج از محدودهٔ Phase 1 و وضعیت فازهای بعدی

- **Phase 1:** مراحل پیاده‌سازی کامل شده‌اند و محدودیت‌های تأیید در بخش ۱.۱ مستند شده‌اند.
- **Phase 2 — لینک جایگزین مشترک (`Shared Fallback Link`):** بسته‌شدهٔ رسمی با وضعیت `VERIFIED_WITH_LIMITATIONS` (تأیید مالک پس از `Stage 2.5.4`)؛ محدودیت‌های غیرمسدودکننده جداگانه ثبت شده‌اند و Phase 2 را باز نمی‌کنند (بخش ۲.۲).
- **Phase 3 — `Self-hosted Jitsi`:** شروع نشده است.
- **Phase 4 — انتخاب متمرکز ارائه‌دهنده و `failover` خودکار:** شروع نشده است.

شکاف‌های معماری باقی‌مانده (لایهٔ انتزاع ارائه‌دهنده، انتخاب ارائه‌دهنده، پایش سلامت، `failover`/`reconnect`، اتصال `Self-hosted Jitsi`، فیلدهای فرادادهٔ ارائه‌دهنده روی `VirtualSession` و رویدادهای مشاهده‌پذیری) هدف فازهای بعدی هستند و شرط تکمیل Phase 1 نیستند. لینک جایگزین مشترک Phase 2 دیگر در فهرست شکاف‌های پیاده‌سازی‌نشده نیست. در این به‌روزرسانی، پیشنهاد جدیدی برای جزئیات پیاده‌سازی فازهای بعدی ارائه نشد.

---

## تغییرات نسبت به نسخه قبلی

- **نسخه اولیه:** این سند جدید است و پیش‌تر در ریشهٔ پروژه وجود نداشت.
- وضعیت چهار فاز `PRD` بر پایهٔ بازبینی کد و زیرساخت ثبت شد.
- فهرست ۱۸ فایل مستندات به‌روزرسانی‌شده/جدید (شامل `README.md`، `01` تا `17`) با نوع تغییر آمده است.
- شمارش‌های تأییدشده (۲۸ کنترلر، ۴۴ موجودیت، ۴۳ مهاجرت ردیابی‌شده در `main`، ۱۳۴ فایل تست، ۱۵ تست `video`، ۳۵ فایل جاوا در ماژول `video`) ثبت شد.
- شکاف‌های معماری خارج از محدودهٔ Phase 1 و وضعیت فازهای بعدی ثبت شد.
- وجود فایل `PRD` در `backend/docs/PRD.md` (اکنون در Git ردیابی می‌شود) و تفاوت شماره‌گذاری فاز در `infra/jitsi/README.md` صریحاً ذکر شد.
- تصریح شد که تست‌ها در مرحلهٔ مستندسازی اولیه اجرا نشدند و تغییر کدی در آن مرحله انجام نشد.

### به‌روزرسانی Phase 1 — Final Verification

- وضعیت نهایی Phase 1 به `VERIFIED_WITH_LIMITATIONS` ثبت شد و تکمیل `Stages 1–7A` و `Phase 1 Final Verification` مستند شد.
- قرارداد فعلی `GET /appointments/{id}/session` و `PUT /appointments/{id}/session/link` برای `JaaS` فعال و غیرفعال، فیلد `API` برابر `meeting.room` و `JaasMeeting.roomName` به‌عنوان جزئیات داخلی فرانت‌اند اصلاح شد.
- رفتار فرانت‌اند و پوشش تست‌های محافظتی ثبت شد؛ تأکید شد که تماس مرورگر واقعی تست نشده است.
- شواهد تست (۳۹۱ تست بک‌اند، ۰ خرابی، ۰ خطا، ۴۰ ردشده به دلیل نبود `HAMYAR_PG_TEST_URL`؛ فرانت‌اند ۳۹ فایل/۳۰۲ تست و قبولی `type-check`) و محدودیت‌ها ثبت شد.
- `V43__jaas_doctor_call_start.sql` خارج از محدودهٔ Phase 1 اعلام شد؛ اجرا یا تغییر داده نشد و خط پایهٔ مهاجرت `main` باقی ماند.
- ادعاهای کهنه دربارهٔ ناتمام بودن Phase 1، رفتار همیشگی `422` در `PUT`، جلوگیری `JaaS` غیرفعال از بازیابی جلسه، وجود `meeting.roomName` در `API` و الزام Phase 1 به انتخاب ارائه‌دهنده/`failover`/`reconnect` اصلاح شدند.
- وضعیت فازهای ۲، ۳ و ۴ به‌عنوان شروع‌نشده ثبت شد.

### به‌روزرسانی Phase 2 — Shared Fallback Link

- وضعیت Phase 2 به «پیاده‌سازی‌شده و تأییدشده با محدودیت‌ها؛ بستن رسمی در انتظار Stage 2.5.4» به‌روزرسانی شد؛ وضعیت `VERIFIED_WITH_LIMITATIONS` Phase 1 و محدودیت‌های آن بدون تغییر باقی ماند.
- ادعاهای کهنه دربارهٔ «شروع‌نشده بودن Phase 2» و «نبود لینک جایگزین مشترک» در خلاصه، جدول فازها، بخش ۲.۲، بخش ۲.۴ و بخش ۴ اصلاح شدند.
- جزئیات واقعی Phase 2 ثبت شد: جریان دستی Google Meet توسط پزشک، مسیرهای `GET`/`PUT /appointments/{id}/session/fallback-link`، کنترل مجوز و مالکیت، قواعد ثبت/جایگزینی و انقضا با پیش‌فرض ۱۰ دقیقه، هم‌زمانی با قفل ردیف‌ها، `@DynamicUpdate`، و مهاجرت `V45` با ستون‌ها و محدودیت‌هایش.
- تصریح شد که `V45` فقط مهاجرت لینک جایگزین است، در شاخهٔ `feature/multi-provider-phase-1-2` دقیقاً یک‌بار commit شده، در `main` ادغام نشده و در پایگاه‌دادهٔ عملیاتی/تولید اعمال‌نشده است؛ اجرای آن در محیط‌های جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1` و `Stage 2.8.4` شواهد تاریخی است. همچنین Phase 2 نه انتخاب خودکار ارائه‌دهنده است و نه `failover`؛ Phase 3 و Phase 4 همچنان شروع‌نشده‌اند.
- شواهد تأیید فرانت‌اند (`Stage 2.3.5`) و بک‌اند (`Stage 2.2.1`) به‌عنوان شواهد تاریخی ثبت شدند؛ اجرای مجدد بک‌اند در مراحل بعدی ادعا نشد و محدودیت‌های تأیید حفظ شدند.
- شمارش‌های خط پایهٔ `main` از شمارش‌های شاخهٔ `feature/multi-provider-phase-1-2` تفکیک شدند؛ فایل‌های Phase 2 در این شاخه commit شده‌اند و `V43` تنها فایل مهاجرت ردیابی‌نشده است.
- **به‌روزرسانی Stage 2.8.6:** وضعیت commit‌شدن Phase 2 و `V45` در شاخهٔ feature اصلاح شد و شواهد تاریخی `Stage 2.8.4` ثبت شد.
- **به‌روزرسانی Stage 2.8.11:** ادعاهای جاری «ادغام‌نشده در `main`» در خلاصه، جدول فازها، بخش ۲.۲ و بخش `V45` اصلاح شدند: فایل‌های Phase 2 و `V45` اکنون در `main` محلی هستند و `main` و `feature/multi-provider-phase-1-2` هر دو روی `f94ff07` قرار دارند. ثبت شد که ادغام `Stage 2.8.10` فقط محلی و با `fast-forward` بود، merge commit ساخته نشد و هیچ push یا fetch انجام نشد؛ ادغام با remote در انتظار مجوز جداگانه است. ورودی‌های تاریخی `Stage 2.8.6` بدون تغییر باقی ماندند.

### به‌روزرسانی Stage 2.6.2 — هم‌راستاسازی وضعیت بسته‌شدن Phase 2

- وضعیت Phase 2 از «بستن رسمی در انتظار `Stage 2.5.4`» به «بسته‌شدهٔ رسمی با `VERIFIED_WITH_LIMITATIONS`» اصلاح شد؛ `Stage 2.5.4` بازبینی فقط‌خواندنی بستن بود و تأیید مالک پس از آن بستن رسمی را نهایی کرد. محدودیت‌های غیرمسدودکننده و کارهای بعدی جداگانه باقی می‌مانند و Phase 2 را باز نمی‌کنند.

### به‌روزرسانی Stage 2.8.2-A — هم‌راستایی مستندات پوشش مسیر

- ادعاهای کهنه دربارهٔ نبود پوشش `FallbackLinkController` و دو مسیر `GET`/`PUT /appointments/{id}/session/fallback-link` در `EndpointRouteCoverageTest` اصلاح شد؛ این پوشش در `Stage 2.7.1` اضافه شد و نتایج اجرای واقعی آن مرحله ثبت شد.
