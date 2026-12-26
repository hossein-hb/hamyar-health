# ۱۶. نقشهٔ راه یادگیری توسعه‌دهندهٔ بک‌اند

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام فایل‌ها، کلاس‌ها، متدها و مسیر `endpoint`ها داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند.

## الف) وضعیت فعلی (As-Is)

- مسیر ده‌مرحله‌ای موجود عمدتاً بر ماژول‌های قدیمی متمرکز است و ماژول `video` (`JaaS` و جریان دستی لینک جایگزین)، تست‌های `video/` و لینک جایگزین، ماژول‌های `payment`/`wallet`/`ticket`/`assistant` و مهاجرت‌های `V14`…`V42` و `V44` (به‌علاوهٔ فایل‌های ردیابی‌نشدهٔ `V43` و `V45`) را کامل پوشش نمی‌دهد.
- شمارش‌های بخش ۲ قدیمی است: خط پایهٔ `main` ۴۴ موجودیت، ۴۳ مهاجرت ردیابی‌شده (`V1`–`V42` و `V44`)، ۲۸ کنترلر و ۱۳۴ فایل تست دارد؛ درخت کاری ۴۵ فایل مهاجرت (به‌دلیل `V43` و `V45` ردیابی‌نشده)، ۲۹ کنترلر، ۱۴۱ فایل تست، ۱۷ فایل تست ماژول `video` و ۷ فایل تست Phase 2 برای لینک جایگزین دارد. `V45` فقط مهاجرت لینک جایگزین مشترک است، commit نشده و روی پایگاه‌دادهٔ عملیاتی/تولید اعمال نشده؛ اجرای آن در محیط جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1` شواهد تاریخی است.
- **در کد فعلی وجود ندارد:** پورت `VideoProvider`، `ProviderSelectionService`، `ProviderStatus`/`failover`، آداپتور `Jitsi` سلف‌هاست و آداپتور آیندهٔ `FALLBACK_LINK` تا در مسیر یادگیری تمرین شوند. جریان دستی لینک جایگزین مشترک Phase 2 پیاده‌سازی شده است اما آداپتور ارائه‌دهنده یا انتخاب خودکار نیست.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- **مرحلهٔ ۱۱ پیشنهادی — معماری ویدیوی چند‌ارائه‌دهنده:**
  - بخوانید: [17-video-provider-architecture.md](17-video-provider-architecture.md)، `appointment/service/SessionService.java`، `video/service/JaasTokenIssuer.java`، `video/service/JaasRoomService.java`، `video/service/JaasSignatureVerifier.java`، `video/api/JaasWebhookController.java`، `appointment/api/FallbackLinkController.java`، `video/service/FallbackLinkService.java`، `video/service/GoogleMeetUrlValidator.java`، `video/config/FallbackLinkProperties.java`، `infra/jitsi/docker-compose.yaml` و `infra/jitsi/README.md`.
  - یاد بگیرید: تفاوت `RS256` (JaaS) با `HS256` (Jitsi سلف‌هاست)؛ جریان دستی لینک جایگزین مشترک Google Meet در Phase 2 (ثبت توسط پزشک، قفل نوبت سپس نشست، first-write-wins، انقضا و کنترل مجوز) که آداپتور/انتخاب خودکار نیست؛ ترتیب آیندهٔ `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK`؛ هم‌زمانی‌امن/idempotent بودن انتخاب؛ این‌که `failover` جریان رسانهٔ زنده را جابه‌جا نمی‌کند و بازیابی ارائه‌دهندهٔ بالاتر جلسهٔ فعال را خودکار تغییر نمی‌دهد.
  - تمرین (کار انجام‌شدهٔ Phase 2): تست‌های `FallbackLinkServiceTest`، `FallbackLinkControllerTest`، `VirtualSessionFallbackLinkPersistenceTest` و `VirtualSessionFallbackLinkPostgresIntegrationTest` را بخوانید. تمرین آینده (Phase 3/4): یک تست واحد برای `ProviderSelectionService` بنویسید که هر سطر جدول `failover` سند ۱۷ را پوشش دهد و تضمین کند فرانت‌اند هیچ نقشی در انتخاب ندارد.
- مسیر مطالعهٔ پیشنهادی: مراحل ۱ تا ۱۰ همین سند، سپس سند ۱۷ و کد `video/`.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| مسیر یادگیری فاقد ویدیو/ماژول‌های جدید است | افزودن مرحلهٔ ۱۱ و ارجاع به سند ۱۷ |
| شمارش‌ها و مهاجرت‌های قدیمی | به‌روزرسانی مرحله ۲ با ۴۳ مهاجرت ردیابی‌شدهٔ `V1`–`V42` و `V44` (و ملاحظهٔ `V43` ردیابی‌نشده) و ماژول‌های فعلی |
| نبود تمرین برای قابلیت‌های هدف آینده | افزودن تمرین‌های انتخاب/سلامت/آداپتور آینده در Phase 3/4؛ تمرین‌های جریان دستی لینک جایگزین Phase 2 در مرحلهٔ ۱۱ آمده است |

---

مسیری ده‌مرحله‌ای در **همین** کدبیس. هر مرحله می‌گوید چه چیزی را بخوانید، از چه چیزی تبعیت کنید، چه
بیاموزید و یک تمرین مشخص انجام دهید. به ترتیب پیش بروید؛ هر مرحله با چیزی تمام می‌شود که در یک برنامهٔ
در حال اجرا قابل مشاهده است، نه فقط خواندنی.

برآورد تلاش برای توسعه‌دهنده‌ای که Spring Boot را می‌شناسد: ۱ تا ۲ شب برای هر مرحله و در مجموع ۲ تا ۳ هفته.

---

## مرحلهٔ ۱ — پیدا کردن جای خود در کد

**فایل‌ها**

- `pom.xml` (وابستگی‌ها، Java 25، Boot 4.1.2، Spring Framework 7)
- `src/main/java/ir/ArkByte/hamyar/HamyarApplication.java`
- `src/main/resources/application.properties`
- [02-overall-architecture.md](02-overall-architecture.md) و [03-modules-and-packages.md](03-modules-and-packages.md)

**کلاس‌هایی که باید بفهمید:** `HamyarApplication` (dotenv → system propertyها → `SpringApplication.run`).

**متدی که باید دنبال کنید:** `HamyarApplication.main`.

**یاد بگیرید:** پکیج‌های هم‌سطح فعلی — ماژول‌های کسب‌وکار قدیمی (`auth`، `user`، `doctor`، `appointment`،
`reminder`، `notification`، `assessment`، `admin`، `location`، `audit`) به‌همراه ماژول‌های افزوده‌شدهٔ `video`، `assistant`، `payment`، `wallet` و `ticket` و ماژول مشترک `common` —،
چیدمان `api` (کنترلر + `api/dto`)، `domain`، `repository`، `service` و `mapper` درون هر یک، و این واقعیت
که درخت پکیج **همان** مرز ماژول است.

**تمرین:** برنامه را روی PostgreSQL و Redis بالا بیاورید، `http://localhost:8080/v3/api-docs` را باز
کنید و برای ده تگ، فایل کنترلری که مالک آن‌هاست را پیدا کنید. ماژول هر یک را یادداشت کنید؛ این نقشه را
در ادامهٔ مسیر به کار می‌برید.

---

## مرحلهٔ ۲ — مدل دامنه

**فایل‌ها**

- `src/main/resources/db/migration/` (۴۳ مهاجرت ردیابی‌شده: `V1__baseline_schema.sql` تا `V42` و `V44`؛ `V43` و `V45` ردیابی‌نشده؛ `V45` فقط لینک جایگزین مشترک است)
- `*/domain/*.java` (۴۴ کلاس `@Entity`)، `*/domain/*Status.java`، `RoleName`، `SessionTypeCode`،
  `NotificationType`
- `src/test/java/ir/ArkByte/hamyar/EntityModelTest.java`
- [07-database-architecture.md](07-database-architecture.md)

**کلاس‌ها:** `User`، `Doctor`، `AvailabilitySlot`، `Appointment`، `VirtualSession`، `Reminder`،
`Notification`، `AiAssessment`، `BookingProposal`، `DoctorReview`، `Prescription`،
`MedicalDocument`.

**متدهایی که باید دنبال کنید:** متدهای دامنه‌ایِ **واقعاً موجود** در موجودیت‌ها —
`Reminder.markNotificationSent` / `clearNotificationSent`، `Address.keyOf` / `normalize` /
`toSingleLine`، و ثابت‌های `UserPreference` (`DEFAULT_`/`MIN_`/`MAX_REMINDER_LEAD_TIME_MINUTES`).
توجه کنید که **هیچ hook ای از نوع `@PrePersist`/`@PreUpdate` در موجودیت‌ها وجود ندارد**؛ نرمال‌سازی‌ها
(ایمیل، ارقام) در سرویس‌ها انجام می‌شوند (`AuthService.normalizeEmail`/`normalizeDigits`) و مهرهای
زمانی از `Clock` تزریق‌شده می‌آیند.

**یاد بگیرید:** چرا اسکیما مشخصات واقعی است (FKهای ترکیبی، محدودیت‌های `EXCLUDE`، تریگرها)، چرا هیچ
مجموعهٔ `@OneToMany` وجود ندارد، `@Version` کجاست و چرا فقط روی سه موجودیت، و V7/V8/V9/V12 چه چیزی را
حذف کردند تا قابلیت حذف‌شده را «دوباره اضافه نکنید».

**تمرین:** روی یک دیتابیس تمیز Flyway را اجرا کنید، سپس `\d+ appointments` و `\d+ availability_slots`.
هر `CHECK` و `EXCLUDE` را با یک جمله توضیح دهید و سه محدودیتی را پیدا کنید که در Hibernate قابل بیان
نیستند.

---

## مرحلهٔ ۳ — ریپازیتوری‌ها و سرویس‌ها

**فایل‌ها**

- `appointment/repository/AppointmentRepository.java`، `doctor/repository/AvailabilitySlotRepository.java`،
  `reminder/repository/ReminderRepository.java`، `user/repository/UserRepository.java`
- `appointment/service/AppointmentService.java`، `doctor/service/AvailabilitySlotService.java`،
  `reminder/service/ReminderService.java`
- `src/test/java/ir/ArkByte/hamyar/service/AppointmentServiceTest.java`

**کلاس‌ها:** `AppointmentService`، `AvailabilitySlotService`، `ReminderService`، `SessionService`.

**متدهایی که به این ترتیب دنبال کنید:**
`AvailabilitySlotService.create` → `bulkCreate` → `AppointmentService.book` → `reschedule` → `cancel` →
`complete` → `ReminderService.syncAppointmentReminder`.

**یاد بگیرید:** مرز تراکنش همان متد سرویس است؛ ردیف اسلات با `findByIdForUpdate` قفل می‌شود؛ مالکیت در
کوئری حل می‌شود (`findByIdForParty`)؛ زمان از `Clock` تزریق‌شده و روزهای تقویمی از `ZoneId`
تزریق‌شده می‌آیند؛ و استثناها `status + code` را حمل می‌کنند، نه رشته‌ای که بعداً تطبیق داده شود.

**تمرین:** با یک دیباگر روی `AppointmentService.book` نقطهٔ توقف بگذارید و همان اسلات را از دو مرورگر
هم‌زمان رزرو کنید (یا دو فراخوانی `curl` موازی). یک نخ را درست پس از `findByIdForUpdate` متوقف کنید و
بگذارید دیگری تمام شود. ثبت کنید درخواست دوم چه می‌گیرد و کدام لایه آن را تولید کرد (بررسی سرویس، قفل
ردیف، یا محدودیت دیتابیس).

---

## مرحلهٔ ۴ — کنترلرها، DTOها و mapperها

**فایل‌ها**

- `appointment/api/AppointmentController.java`، `doctor/api/DoctorController.java`،
  `user/api/UserController.java`
- `appointment/api/dto/*.java` (درخواست‌ها و پاسخ‌ها)
- `appointment/mapper/AppointmentMapper.java`، `doctor/mapper/DoctorMapper.java`،
  `user/mapper/UserMapper.java`
- `src/test/java/ir/ArkByte/hamyar/mapper/AppointmentMapperTest.java`،
  `src/test/java/ir/ArkByte/hamyar/dto/DtoRulesTest.java`

**کلاس‌ها:** ۱۷ کنترلر، `PageResponse`، `PageMapper`، `SortWhitelistArgumentResolver`.

**متدهایی که باید دنبال کنید:** `AppointmentController.book` → `AppointmentService.book` →
`AppointmentMapper.toPatientView` (نمای بیمار) در برابر `toDoctorView` (نمای پزشک)، سپس
`DoctorController.nearby` به‌عنوان نمونهٔ endpoint با شیء کوئری.

**یاد بگیرید:** کنترلرها فقط چهار کار می‌کنند — bind/اعتبارسنجی، گرفتن شناسهٔ فراخوان، فراخوانی یک متد
سرویس، افزودن `Location`/وضعیت؛ DTOها recordهایی با نام `*Request`/`*Response`/`*Params` هستند؛ پاسخ‌ها
هرگز موجودیت یا راز را افشا نمی‌کنند (که `DtoRulesTest` آن را اجرا می‌کند)؛ و یک موجودیت **شکل‌های پاسخ
متفاوت** بر اساس مخاطب دارد و تصمیم دربارهٔ آن در mapper گرفته می‌شود.

**تمرین:** Swagger را باز کنید، `GET /appointments/{id}` را یک‌بار به‌عنوان بیمار و یک‌بار به‌عنوان پزشک
صدا بزنید، بدنهٔ JSON دو پاسخ را مقایسه کنید و سپس متد mapper و خطوطی را که هر تفاوت را تولید می‌کنند
پیدا کنید.

---

## مرحلهٔ ۵ — احراز هویت و مجوز دسترسی

**فایل‌ها**

- `auth/api/AuthController.java`، `auth/service/AuthService.java`،
  `auth/service/JwtAccessTokenIssuer.java`، `auth/service/AccessTokenStore.java`،
  `auth/service/AuthCookieService.java`
- `common/security/SecurityConfig.java`، `common/security/JwtAuthenticationFilter.java`،
  `common/security/ActiveUserDirectory.java`، `common/security/JwtSecretGuard.java`،
  `common/web/HamyarPrincipal.java`
- `src/test/java/ir/ArkByte/hamyar/controller/AuthControllerTest.java`،
  `src/test/java/ir/ArkByte/hamyar/controller/WebMvcTestSupport.java`
- [06-authentication-and-authorization.md](06-authentication-and-authorization.md)

**متدهایی که باید دنبال کنید:** `AuthController.login` → `AuthService.login` → `issueTokens` →
`JwtAccessTokenIssuer.issue` → `AccessTokenStore.store` → `AuthCookieService.issue`؛ سپس
`JwtAuthenticationFilter.doFilterInternal` → `verify` → `isActive` (Redis) →
`ActiveUserDirectory.isActive` (دیتابیس، کش ۳۰ ثانیه‌ای).

**یاد بگیرید:** توکن بدون‌حالت است اما ابطال آن بدون‌حالت نیست؛ کوکی `HttpOnly` + `SameSite=Lax` است؛
`/doctors/me/**` باید پیش از قاعده‌های عمومی `/doctors/*` بماند؛ فیلتر هرگز درخواست را قطع نمی‌کند و همین
است که endpointهای عمومی را با یک کوکی کهنه قابل استفاده نگه می‌دارد؛ و بیشتر منابع با مالکیت محافظت
می‌شوند، نه با نقش. (توجه: تنها `ArgumentResolver` موجود `SortWhitelistArgumentResolver` است؛
principal از طریق `@AuthenticationPrincipal` تزریق می‌شود.)

**تمرین:** وارد شوید، توکن دسترسی را بردارید، سه بخش آن را دستی decode کنید، سپس
`redis-cli DEL hamyar:auth:access:<token>` را اجرا کنید و یک endpoint محافظت‌شده را صدا بزنید — باید
`401 AUTH-002` بگیرید حتی با اینکه امضای JWT هنوز معتبر است. سپس فقط کوکی را حذف کنید و تفاوت را
ببینید.

---

## مرحلهٔ ۶ — Redis، OTP و قفل حساب

**فایل‌ها**

- `auth/otp/OtpService.java`، `auth/otp/OtpScope.java`
- `auth/service/AccessTokenStore.java`
- `src/test/java/ir/ArkByte/hamyar/auth/OtpServiceTest.java`
- [08-redis-and-caching.md](08-redis-and-caching.md)

**کلاس‌ها/متدها:** `OtpService.sendCode`، `verifyCode`، `issueToken`، `requireToken`، `consumeToken`،
`incrementAttempts`؛ و سه ثابت `RedisScript` (`OTP_SAVER`، `OTP_CONSUMER`، `TOKEN_CONSUMER`).

**یاد بگیرید:** طرح نام‌گذاری کلیدها و پنج TTL (۱۲۰ ثانیه برای کد/cooldown، ۳۰۰ ثانیه برای شمارندهٔ تلاش،
۶۰۰ ثانیه برای توکن، ۹۰۰ ثانیه برای بلاک)؛ چرا مقدار کلید قفل ارسال هم‌زمان نقش request token را دارد؛
چرا `OTP_CONSUMER` باید مقایسه-و-حذف باشد؛ و چرا شکست ایمیل هر دو کلید را حذف می‌کند.

**تمرین:** در یک ترمینال `redis-cli MONITOR` اجرا کنید و در ترمینال دیگر سه گام ثبت‌نام را در Swagger
اجرا کنید. هر دستور را با گامی که به آن تعلق دارد حاشیه‌نویسی کنید، سپس ۲ دقیقه صبر کنید و تأیید کنید
کلیدهای کد و قفل ناپدید می‌شوند در حالی که توکن ثبت‌نام تا ۱۰ دقیقه زنده می‌ماند.

---

## مرحلهٔ ۷ — ایمیل و اعلان‌ها

**فایل‌ها**

- `notification/service/NotificationService.java`
- `notification/email/EmailNotificationSender.java`، `SmtpEmailNotificationSender.java`،
  `LoggingEmailNotificationSender.java`، `MailConfig.java`، `EmailTemplates.java`، `EmailSendResult.java`
- `notification/domain/Notification.java`، `NotificationType.java`
- `notification/api/NotificationController.java`
- [09-email-and-notifications.md](09-email-and-notifications.md)

**متدهایی که باید دنبال کنید:** `NotificationService.notify` → `notifyAppointment` → `notifyReminder` →
`sendOtp`؛ سپس در آداپتورها: `SmtpEmailNotificationSender.send` و `LoggingEmailNotificationSender.send`.

**یاد بگیرید:** دو سطح (ردیف پایدار درون‌برنامه‌ای، ایمیل best-effort)؛ چرا آداپتور هرگز پرتاب نمی‌کند؛
چرا فقط مسیر OTP شکست را کشنده می‌داند؛ و چگونه `@Profile("!prod")` + `@Primary` + `@ConditionalOnProperty`
تعیین می‌کنند کدام فرستنده وجود داشته باشد.

**تمرین:** در پروفایل `dev` اجرا کنید و یک کاربر ثبت‌نام کنید؛ خط لاگ «email stub» و ردیف `notifications`
(اگر باشد) برای همان رویداد را پیدا کنید. سپس `spring.mail.password` را به یک مقدار نادرست تغییر دهید و
`/auth/register/send-code` را صدا بزنید: تأیید کنید پاسخ `503 SRV-003` است و هر دو کلید OTP حذف شده‌اند،
پس تلاش فوری مجاز است.

---

## مرحلهٔ ۸ — مهاجرت‌ها و تحول اسکیما

**فایل‌ها**

- همهٔ فایل‌های `src/main/resources/db/migration/`، به ترتیب
- `EntityModelTest`
- [07-database-architecture.md](07-database-architecture.md) §۷.۷ و
  [10-configuration-and-startup.md](10-configuration-and-startup.md) §۱۰.۶

**یاد بگیرید:** چگونه یک مهاجرت را بدون شکستن تاریخ `V1` اضافه کنید؛ چرا دادهٔ seed در `V4` با نام از
`RuleBasedSymptomAnalyzer`، `VoiceIntentParser` و `assessment-scenarios.json` ارجاع می‌شود؛ چرا تست‌ها
Flyway را اجرا نمی‌کنند؛ و وضعیت فعلی `ddl-auto=update` / `show-sql=true` را که هر زمان اسکیما با
مهاجرت‌ها متفاوت به نظر رسید باید در ذهن داشته باشید.

**تمرین:** یک دیتابیس موقت بسازید، مهاجرت‌های ردیابی‌شدهٔ `V1`–`V42` و `V44` را با Flyway اعمال کنید، سپس `information_schema.columns`
جدول `appointments` را با `Appointment.java` مقایسه کنید. هر ستونی که در یکی هست و در دیگری نیست را
فهرست کنید و تصمیم بگیرید کدام سمت مرجع است.

---

## مرحلهٔ ۹ — ارتباط بین‌ماژولی

**فایل‌ها**

- `user/service/UserService.java` (گسترده‌ترین مجموعهٔ وابستگی)
- `doctor/service/DoctorService.java`، `doctor/service/AvailabilitySlotService.java`
- `assessment/service/AssessmentService.java`، `appointment/service/BookingProposalService.java`
- `location/service/LocationService.java`، `audit/service/AuditService.java`
- [12-module-dependencies.md](12-module-dependencies.md)

**متدهایی که باید دنبال کنید:** `UserService.dataExport` و `UserService.deleteAccount` (به پنج ماژول
دیگر دست می‌زنند)، `AssessmentService.book` → `BookingProposalService.createFromAssessment` →
`AppointmentService.book`، و `SharedSummaryController.patientSummary` →
`SharedSummaryService.patientSummary`.

**یاد بگیرید:** کدام وابستگی‌ها فراخوانی مستقیم سرویس‌اند، کدام از طریق ریپازیتوری بیگانه می‌روند، و چرا
`ReminderService` به‌جای `AppointmentService` از `AppointmentRepository` استفاده می‌کند (همین چیزی است که
چرخهٔ bean را جلوگیری می‌کند)؛ و کجا یک قاعده دو بار پیاده شده است (`BookingProposalService` در برابر
`AppointmentService`).

**تمرین:** گراف فراخوانی متدهای عمومی `UserService` را رسم کنید و هر پکیج بیگانه‌ای را که لمس می‌کنند
علامت بزنید. سپس یک متد را انتخاب کنید و پاسخ دهید: اگر `appointment` به سرویس مستقل خودش استخراج شود،
دقیقاً چه چیزی باید تغییر کند؟

---

## مرحلهٔ ۱۰ — تست و دیباگ به سبک نویسندهٔ کد

**فایل‌ها**

- `src/test/resources/application.properties`
- `controller/WebMvcTestSupport.java`، `EndpointRouteCoverageTest.java`، `DtoRulesTest.java`
- `service/AppointmentServiceTest.java`، `auth/OtpServiceTest.java`
- [14-testing-architecture.md](14-testing-architecture.md)

**یاد بگیرید:** چهار سبک تستی و اینکه هر کدام چه چیزی را می‌تواند و چه چیزی را نمی‌تواند اثبات کند؛
اینکه قواعد فقط-SQL پوشش داده نمی‌شوند؛ چگونه یک تست را تنها اجرا کنید؛ و چگونه نگهبان‌ها
(`EntityModelTest`، `EndpointRouteCoverageTest`، `DtoRulesTest`) اشتباهاتی را می‌گیرند که در این کدبیس
ساده‌ترین اشتباه‌ها هستند.

**تمرین:** `UserService` را انتخاب کنید (هیچ تست واحدی ندارد). سه تست با
`@ExtendWith(MockitoExtension.class)` برای `changePassword` بنویسید: رمز فعلی اشتباه → `401 AUTH-001`؛
موفقیت توکن‌های تمدید را ابطال می‌کند؛ و شکافی که در [15-architectural-evaluation.md](15-architectural-evaluation.md)
مستند شده (این متد `AccessTokenStore.revokeAllForUser` را صدا **نمی‌زند**). آن‌ها را اجرا کنید و تأیید
کنید تست سوم رفتار امروز را توصیف می‌کند — این‌گونه یاد می‌گیرید مرز میان «باگ» و «طراحی» در این پروژه
کجاست.

---

## مسیر پیشنهادی مطالعه (مرجع سریع)

| روز | بخوانید | سپس انجام دهید |
|---|---|---|
| ۱ | فصل‌های ۱ تا ۳ | Swagger را باز کنید و تگ‌ها را به ماژول‌ها نگاشت کنید |
| ۲ | فصل‌های ۴ و ۵ + `AppointmentController` | یک `GET` و یک `POST` را سرتاسری ردیابی کنید |
| ۳ | فصل ۶ + `AuthService` | ورود کنید، توکن را decode کنید، ورودی Redis را حذف کنید |
| ۴ | فصل‌های ۷ و ۸ | اسکیما را بررسی کنید، در زمان OTP Redis را تماشا کنید |
| ۵ | فصل‌های ۹ و ۱۰ | یک ایمیل واقعی بفرستید، لاگ راه‌اندازی را بخوانید |
| ۶ | فصل‌های ۱۱ و ۱۲ | مسابقهٔ رزرو را بازتولید کنید |
| ۷ | فصل‌های ۱۳ و ۱۴ | مجموعهٔ تست را اجرا کنید، `DtoRulesTest` را بخوانید |
| ۸ | فصل ۱۵ | تست‌های `UserService` از مرحلهٔ ۱۰ را بنویسید |

وقتی تمام کردید، سریع‌ترین راه سنجش درک شما این است که یک درخواست قابلیت بردارید («بگذارید پزشک یک وقفهٔ
ناهار مسدود کند»، «بگذارید بیمار ۶ ساعت جلوتر لغو کند») و همهٔ فایل‌هایی را که باید لمس کنید پیدا کنید:
موجودیت + مهاجرت → کوئری ریپازیتوری → قاعدهٔ سرویس → اعتبارسنجی DTO → نگاشت کنترلر → mapper → تست. اگر
بتوانید این فهرست را بدون جست‌وجو تولید کنید، این بک‌اند را می‌شناسید.

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (نبود پوشش ویدیو/ماژول‌های جدید در مسیر و شمارش‌های کهنه)، ب (مرحلهٔ ۱۱ پیشنهادی برای معماری چند‌ارائه‌دهنده) و ج (شکاف) اضافه شد.
- ارجاع به سند ۱۷ و کد `video/` به مسیر یادگیری افزوده شد.
- **به‌روزرسانی Phase 2:** کلاس‌ها و مسیرهای جریان دستی لینک جایگزین مشترک، وضعیت دقیق `V45` و فایل‌های تست آن به مرحلهٔ ۱۱ افزوده شد؛ کار انجام‌شدهٔ Phase 2 از تمرین‌های آیندهٔ Phase 3/4 تفکیک شد.
