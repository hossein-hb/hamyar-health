# ۱۴. معماری تست

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام کلاس‌های تست، بسته‌ها و ابزارها داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند.

## الف) وضعیت فعلی (As-Is)

- شمارش‌های قدیمی این فصل (۳۳ کلاس، ۲۱۷ تست، بدون `Testcontainers`) با مخزن فعلی نمی‌خوانند: اکنون در `main` و `feature/multi-provider-phase-1-2` (هر دو روی `f94ff07`) **۱۴۱ فایل `*Test*.java`** وجود دارد (۱۳۴ فایل در خط پایهٔ پیش از Phase 2 (`c1d9ad6`) و ۷ فایل تست Phase 2 افزوده شده‌اند) و `pom.xml` وابستگی‌های `Testcontainers` (`postgresql`، `testcontainers`، `junit-jupiter` نسخهٔ 1.21.4) را دارد. تست‌های یکپارچه‌سازی PostgreSQL هم واقعاً وجود دارند، مثل `AttendanceReportPostgresIntegrationTest`، `JaasWebhookPostgresTransactionTest`، `AuthLifecycleIntegrationTest` و چند تست مالی/نوبت.
- **۱۷ فایل تست در `backend/src/test/java/ir/ArkByte/hamyar/video/`** وجود دارد (در `main` و `feature/multi-provider-phase-1-2`؛ ۱۵ فایل در خط پایهٔ پیش از Phase 2 و دو فایل Phase 2 یعنی `video/config/FallbackLinkPropertiesTest` و `video/service/GoogleMeetUrlValidatorTest` افزوده شده‌اند و در فهرست تست‌های لینک جایگزین زیر آمده‌اند): `JaasTokenIssuerTest`، `JaasSignatureVerifierTest`، `JaasRoomServiceTest`، `JaasWebhookIntakeServiceTest`، `JaasWebhookProcessingTest`، `JaasWebhookProcessingSchedulerTest`، `JaasWebhookProcessingStateServiceTest`، `JaasWebhookPostgresTransactionTest`، `JaasRoomBindingHandlerTest`، `JaasParticipantConnectionTest`، `JaasParticipantIdentityTest`، `JaasAttendanceServiceTest`، `JaasConnectionDurationServiceTest`، `JaasAttendanceEndToEndAcceptanceTest` و `AttendanceReportPostgresIntegrationTest`.
- تست‌های کنترلر ویدیو: `SessionControllerTest`، `JaasWebhookControllerTest`، `AttendanceReportControllerTest`؛ تست‌های وب‌هوک/پردازش و حضور در بستهٔ `video` و `service` وجود دارند.
- **تست‌های لینک جایگزین مشترک Phase 2:** ۷ فایل و ۸۲ متد `@Test` در شاخهٔ `feature/multi-provider-phase-1-2` وجود دارد (فایل‌ها در این شاخه commit شده‌اند و در `Stage 2.8.10` با `fast-forward` در `main` محلی ادغام شدند): ۷۶ تست غیر PostgreSQL و ۶ تست PostgreSQL-gated. فایل‌ها: `VirtualSessionFallbackLinkTest` (۴)، `FallbackLinkControllerTest` (۱۲)، `VirtualSessionFallbackLinkPersistenceTest` (۷)، `FallbackLinkServiceTest` (۳۸)، `VirtualSessionFallbackLinkPostgresIntegrationTest` (۶)، `FallbackLinkPropertiesTest` (۵) و `GoogleMeetUrlValidatorTest` (۱۰). تست PostgreSQL با شرط `@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")` فقط روی پایگاه‌دادهٔ موقت PostgreSQL اجرا می‌شود و بدون این متغیر رد می‌شود.
- **شواهد اجرای تاریخی (نه اجرای مجدد در این مرحله):** تست‌های بک‌اند `Stage 2.2` و تأیید یکپارچه‌سازی PostgreSQL در `Stage 2.2.1` قبلاً اجرا شدند؛ شش تست PostgreSQL در آن مرحله روی یک پایگاه‌دادهٔ موقت و جداگانهٔ PostgreSQL 16 قبول شد و مهاجرت `V45` در همان محیط و بدون `V43` اجرا شد. فرانت‌اند در `Stage 2.3.5` ۴۰ فایل تست با ۴۰۶ تست قبول شد و بررسی `TypeScript` و ساخت تولید (`npm run build`) نیز قبول شدند. این نتیجه‌ها شواهد تاریخی‌اند و در این مرحلهٔ مستندسازی اجرا نشده‌اند.
- **شواهد تاریخی `Stage 2.8.4` (نه اجرای مجدد در این مرحله):** یک کانتینر دورریختنی PostgreSQL 16.16 فقط روی `127.0.0.1` استفاده شد. مهاجرت‌های `V1` تا `V42`، `V44` و `V45` اعمال شدند و `V43` عمداً حذف شد؛ `V45` بدون `V43` اعمال شد. اعتبارسنجی Hibernate با `ddl-auto=validate` و بازبینی مستقل طرح، `fallback_link_url VARCHAR(500) NULL`، `fallback_link_expires_at TIMESTAMPTZ NULL` و محدودیت‌های `ck_vsessions_fallback_link_pair` و `ck_vsessions_fallback_link_url` را تأیید کردند. `VirtualSessionFallbackLinkPostgresIntegrationTest` ۶ تست را با ۰ شکست، ۰ خطا و ۰ ردشده قبول کرد. کانتینر و حجم ناشناس آن حذف شدند و هیچ کد، تست، مهاجرت یا وضعیت Git تغییر نکرد. این پایگاه‌داده در حال اجرا نیست.
- **در کد فعلی وجود ندارد:** آزمونی برای پورت/انتخاب ارائه‌دهنده، جدول `failover`، `Jitsi` سلف‌هاست یا آداپتور آیندهٔ `FALLBACK_LINK`. تماس مرورگری واقعی دوکاربره (E2E) و تأیید زندهٔ Google Meet نیز انجام نشده‌اند.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- آزمون‌های لازم پس از پیاده‌سازی:
  - `ProviderSelectionService`: ترتیب دقیق `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK`، idempotency درخواست‌های تکراری، هم‌زمانی‌امن با قفل ردیف، و عدم جابه‌جایی خودکار جلسهٔ فعال پس از بازیابی ارائه‌دهندهٔ بالاتر.
  - `VideoProvider`: قرارداد `createRoom`/`join`/`getStatus`/`healthCheck` برای هر سه آداپتور؛ عدم ارسال راز/کلید در پاسخ.
  - `healthCheck`: چهار سرویس `Jitsi` (`web`، `prosody`، `jicofo`، `jvb`) و سلامت `JaaS` (اتصال، احراز، ساخت اتاق) و نگاشت به `ProviderStatus`.
  - آداپتور آیندهٔ `FallbackLinkProvider` و اتصال آن به `ProviderSelectionService`: تصمیم انتخاب خودکار و حفظ قرارداد جریان دستی فعلی؛ تست‌های جریان دستی Phase 2 (لینک مشترک، انقضا، مالکیت، `409` و هم‌زمانی) از قبل وجود دارند و در بالا فهرست شده‌اند.
  - وب‌هوک: امضای نامعتبر `401`، تکرار رویداد (`idempotency_key`)، رویدادهای خارج از ترتیب، و پذیرش/رد امضا برای هر ارائه‌دهنده.
- آزمون‌های منفی اختیاری: تأیید عدم وجود `JWT`/راز در بدنهٔ پاسخ جلسه و لاگ‌ها.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| مستندات تست قدیمی | به‌روزرسانی جداول شمارش و افزودن بستهٔ `video` و تست‌های PostgreSQL |
| نبود تست برای قابلیت‌های هدف آینده | افزودن تست‌های انتخاب، `failover`، سلامت و آداپتور آیندهٔ `FALLBACK_LINK` پس از پیاده‌سازی؛ تست‌های جریان دستی Phase 2 موجودند |
| شکاف‌های باقی‌ماندهٔ تأیید Phase 2 | نبود تست اختصاصی فرانت‌اند برای پاسخ منقضی `GET` بک‌اند، نبود تست نقش `ELDERLY`، عدم اجرای E2E مرورگر واقعی و تأیید زندهٔ Google Meet؛ تست‌ها و نتایج تاریخی در این مرحله اجرا نشدند |
| تست `SessionService` در نسخهٔ قدیمی «غایب» بود | اکنون `SessionServiceTest` و `SessionControllerTest` وجود دارند؛ ادعای قدیمی در بخش ۱۴.۴ اصلاح شد |

---

## ۱۴.۱ چیدمان و اندازه

> **یادداشت تاریخی:** ارقام این بخش (۳۳ کلاس، ۲۱۷ متد `@Test` و ۳۵ فایل) عکس‌برداری قدیمی از نسخهٔ اولیهٔ این فصل در commit `3969297` هستند و وضعیت فعلی مخزن را نشان نمی‌دهند. شمارش فعلی در بخش «الف» آمده است: ۱۴۱ فایل `*Test*.java` در `main` و `feature/multi-provider-phase-1-2` (هر دو روی `f94ff07`). ارقام قدیمی و جدول زیر حفظ شده‌اند.

همهٔ تست‌ها در `src/test/java` هستند و **یک** ریشهٔ سورس تست وجود دارد (بدون فاز integration-test و بدون
پیکربندی Failsafe). **۳۳ کلاس** حامل **۲۱۷ متد `@Test`** هستند (با `grep -c '@Test'` شمرده شده؛ در کنار
آن‌ها دو فایل پشتیبان `WebMvcTestSupport` و `TestFixtures` بدون `@Test` قرار دارند، پس الگوی
`*Test*.java` در کل ۳۵ فایل پیدا می‌کند و ۳۵ فایل کل ماژول تست است).

| حوزه | پکیج | کلاس‌ها | متدهای `@Test` |
|---|---|---|---|
| برش کنترلر | `ir.ArkByte.hamyar.controller` | ۹ (`AuthControllerTest` ۱۵، `AvailabilitySlotControllerTest` ۷، `AppointmentControllerTest` ۶، `DoctorControllerTest` ۶، `UserControllerTest` ۶، `AdminControllerTest` ۵، `AssessmentControllerTest` ۵، `NotificationControllerTest` ۵، `EndpointRouteCoverageTest` ۱؛ به‌همراه `WebMvcTestSupport` به‌عنوان پایه، بدون تست) | ۵۶ |
| سرویس‌ها | `ir.ArkByte.hamyar.service` | ۶ (`AppointmentServiceTest` ۱۲، `ReminderServiceTest` ۱۲، `AuthServiceTest` ۹، `AdminServiceTest` ۵، `ReviewServiceTest` ۴، `AvailabilitySlotServiceTest` ۳) | ۴۵ |
| Mapperها | `ir.ArkByte.hamyar.mapper` | ۹ (`AppointmentMapperTest` ۱۹، `DoctorMapperTest` ۱۱، `ReminderMapperTest` ۱۰، `UserMapperTest` ۸، `AssessmentMapperTest` ۶، `AdminMapperTest` ۵، `AuthMapperTest` ۴، `NotificationMapperTest` ۲، `PageMapperTest` ۱) | ۶۶ |
| قرارداد DTO | `ir.ArkByte.hamyar.dto` | ۳ (`DtoValidationTest` ۱۷، `DtoJsonTest` ۶، `DtoRulesTest` ۵) | ۲۸ |
| درونیات احراز هویت | `ir.ArkByte.hamyar.auth` | ۲ (`JwtAccessTokenIssuerTest` ۹، `OtpServiceTest` ۲) | ۱۱ |
| اعلان | `ir.ArkByte.hamyar.notification` | ۱ (`NotificationServiceTest`) | ۶ |
| زمان‌بند | `ir.ArkByte.hamyar.reminder.service` | ۱ (`ReminderDispatchSchedulerTest`) | ۳ |
| مدل / context | ریشه + `ir.ArkByte.hamyar` | ۲ (`EntityModelTest` ۱، `HamyarApplicationTests` ۱) | ۲ |

اجرا با `./mvnw test`. هیچ `maven-failsafe-plugin`، هیچ `@Tag("integration")` و هیچ
`src/test/resources/application-test.properties` وجود ندارد؛ تنها
`src/test/resources/application.properties` برای **همهٔ** تست‌ها اعمال می‌شود.

## ۱۴.۲ چهار سبک تستی که واقعاً استفاده می‌شود

### ۱. برش کنترلر (`@WebMvcTest`)

`controller/WebMvcTestSupport` پایهٔ مشترک است. یک برش `@WebMvcTest` بالا می‌آورد که `SecurityConfig` واقعی
را import می‌کند، `JwtAuthenticationFilter` واقعی را ثبت می‌کند و بخش‌هایی که Redis یا ساعت لازم دارند را
با mock جایگزین می‌کند (`JwtAccessTokenIssuer`، `AccessTokenStore`، `ActiveUserDirectory`، `Clock`)،
به‌همراه `@MockitoBean` برای همکاران سرویس در هر کلاس تست.

چه چیزی به دست می‌آید: قواعد URL، `@PreAuthorize`، پوشش JSON، کدهای وضعیت، هدر `Location` و رفتار
`Set-Cookie` endpointهای احراز هویت، همه با زنجیرهٔ امنیتی **واقعی** آزموده می‌شوند — یک اشتباه تایپی در
`@PreAuthorize` یا یک پیشوند عمومی/محافظت‌شدهٔ نادرست این تست‌ها را می‌شکند.

چه چیزی به دست نمی‌آید: بدون دیتابیس، بدون Flyway، بدون Redis. `AuthControllerTest` (۱۵ مورد) گسترده‌ترین
است و ثبت‌نام سه‌مرحله‌ای، شکست‌های OTP، ورود، تمدید، خروج (از جمله ارسال کوکی‌های پاک‌سازی در پاسخ ۴۰۱)
و حفظ سیاست کوکی را پوشش می‌دهد.

`EndpointRouteCoverageTest` یک نردهٔ محافظ مستنداتی است: مجموعهٔ `method + path` مورد انتظار از ۸۰ مسیری
که `docs/api/Hamyar_API_Endpoints_by_Sprint.md` وعده می‌دهد را نگه می‌دارد و با مسیرهای اعلام‌شده توسط
کنترلرها مقایسه می‌کند، پس حذف یا تغییر نام تصادفی یک هندلر گرفته می‌شود.

### ۲. تست واحد سرویس (Mockito)

`@ExtendWith(MockitoExtension.class)`، ریپازیتوری‌های تزریق‌شدهٔ `@Mock`، `Clock` ثابت، و assert روی
**هم** DTO برگشتی و **هم** استثناها. نمونه‌هایی از آنچه تثبیت شده:

- `AppointmentServiceTest`: قفل اسلات، ناسازگاری پزشک، الزام انتخاب در `BOTH`، هم‌پوشانی بیمار، کدهای
  `BIZ-002`/`BIZ-003`، ساخت یادآوری، ساخت جلسهٔ مجازی.
- `AuthServiceTest`: قفل ورود پس از ۵ شکست، پزشک غیرفعال، پزشک تأییدنشده، چرخش تمدید، بررسی مالکیت خروج.
- `ReminderServiceTest`: پنجره‌های برنامه در `Asia/Tehran`، محدودیت‌های تعویق، علامت‌گذاری انجام‌شده،
  بازتنظیم.
- `AvailabilitySlotServiceTest`: اعتبارسنجی نوع/جزئیات، هم‌پوشانی `409 BIZ-003`، حذف مسدودشده توسط نوبت.
- `ReviewServiceTest`: فقط-تکمیل‌شده، یک نظر برای هر نوبت، بازبینی.
- `AdminServiceTest`: انتقال تأیید/رد، نگهبان تغییر وضعیت خود.

### ۳. تست Mapper (JUnit ساده)

نُه تست mapper موجودیت‌ها را دستی می‌سازند و فیلد به فیلد روی DTO assert می‌کنند. `AppointmentMapperTest`
بزرگ‌ترین است (۱۹) چون `AppointmentMapper` رزرو، لغو، جابه‌جایی، نمای پزشک و بیمار را پوشش می‌دهد. این
تست‌ها مشخصات شکل پاسخ‌ها هستند و چون `open-in-view` خاموش است، اثبات می‌کنند mapperها به associationهای
تنبلِ مقدارنگرفته دست نمی‌زنند.

### ۴. تست قرارداد و مدل (reflection، بدون context)

| تست | چه چیزی را قفل می‌کند |
|---|---|
| `dto/DtoRulesTest` | هر DTO یک record با نام `*Request`/`*Response`/`*Params` است؛ پاسخ‌ها هرگز `passwordHash`، `tokenHash`، `nationalId`، `storageKey`، `oldData`، `newData` و … را افشا نمی‌کنند؛ `meetingUrl`/`joinUrl`/`licenseNumber`/`symptomText` فقط در نمای خودشان؛ درخواست‌ها هرگز `id`، `userId`، `patientId`، `status`، `isActive` و … را نمی‌پذیرند (با استثنای مستند `AdminUpdateUserStatusRequest.isActive`)؛ اجزا از نوع `Object`/`Double`/موجودیت نیستند و مجموعه‌ها پارامتری‌اند |
| `dto/DtoValidationTest` | ۱۷ مورد که payload نامعتبر را به اعتبارسنج‌های واقعی می‌دهند (شکل ایمیل، ارقام کد ملی، سیاست رمز، زمان‌های اسلات، مختصات) |
| `dto/DtoJsonTest` | سریال/دی‌سریال، از جمله اینکه اجزای record با متدهای کمکی `@JsonIgnore` (`isAddressPresent`، `isShareSummaryConsistent`) افشا نمی‌شوند |
| `EntityModelTest` | دقیقاً ۴۴ کلاس `@Entity` روی دقیقاً همان ۴۴ جدول مورد انتظار |
| `HamyarApplicationTests` | `@SpringBootTest` + `contextLoads()` — کل گراف bean باید قابل ساخت باشد (با datasource تست H2 و `ddl-auto=create-drop`) |

`OtpServiceTest` شایستهٔ یک توضیح است: `StringRedisTemplate` و اشیای `RedisScript` کامپایل‌شده را mock می‌کند و
assert می‌کند که کد به `NotificationService.sendOtp` می‌رسد و شکست تحویل، `redis.delete(...)` را برای آزاد
کردن cooldown صدا می‌زند. این تست اسکریپت‌های Lua را **اجرا نمی‌کند**.

## ۱۴.۳ پیکربندی تست

`src/test/resources/application.properties`:

| property | مقدار | دلیل |
|---|---|---|
| `spring.jpa.hibernate.ddl-auto` | `create-drop` | اسکیما از موجودیت‌ها، چون Flyway خاموش است |
| `spring.flyway.enabled` | `false` | مهاجرت‌ها مخصوص PostgreSQL هستند (JSONB، `btree_gist`، plpgsql) |
| `spring.jpa.open-in-view` | `false` | همان مقدار برنامه |
| `spring.data.web.pageable.max-page-size` / `default-page-size` | `100` / `20` | همان مقادیر برنامه |
| `spring.servlet.multipart.max-file-size` / `max-request-size` | `10MB` / `12MB` | همان مقادیر برنامه |
| `hamyar.auth.jwt-secret` | یک مقدار تست ۳۲+ کاراکتری | توکن‌های قطعی |
| `hamyar.cors.allowed-origin` | `http://localhost:5173` | `SecurityConfig` به آن نیاز دارد |
| `hamyar.cors.allow-credentials` | `true` | همان مقدار برنامه |
| `hamyar.time-zone` | `Asia/Tehran` | همان مقدار برنامه |

نکته: این فایل **هیچ** `spring.datasource.url`، هیچ property مربوط به Redis و هیچ property مربوط به ایمیل
تعریف نمی‌کند. دیتابیس تست، datasource درون‌حافظهٔ H2 است که Spring Boot به‌صورت خودکار می‌سازد؛ و چون هیچ
bean در زمان راه‌اندازی به Redis یا SMTP وصل نمی‌شود (اتصال‌ها در زمان درخواست/ارسال انجام می‌شوند و
mock شده‌اند)، نبودن آن propertyها مشکلی ایجاد نمی‌کند.

پیامدهایی که هنگام خواندن نتایج تست باید بپذیرید:

- **تریگرها، محدودیت‌های exclusion، ایندکس‌های یکتای جزئی و FKهای ترکیبی هرگز در تست‌ها اجرا نمی‌شوند.**
  قاعده‌ای که فقط در SQL وجود دارد («نظر به نوبت تکمیل‌شده نیاز دارد»، «بدون هم‌پوشانی پزشک») در بهترین
  حالت با تست سرویس پوشش دارد و در بدترین حالت هیچ.
- H2 در حالت PostgreSQL هم در معناشناسی `TIMESTAMPTZ`، JSONB و `EXCLUDE` تفاوت دارد؛ سبز بودن مجموعه
  اثبات کارکرد اسکیمای PostgreSQL نیست.
- چون propertyهای تست جای فایل اصلی را می‌گیرند، کلیدهای تکراری `ddl-auto`/CORS در
  `application.properties` برای تست‌ها نامرئی‌اند — دقیقاً همین دلیل بقای آن‌ها است.

## ۱۴.۴ شکاف‌های پوشش (قابل تأیید از فهرست فایل‌ها)

**سرویس‌های بدون هیچ تست واحدی:**

| سرویس | ریسک در صورت شکست بی‌صدا |
|---|---|
| `user/service/UserService` | پروفایل، تنظیمات، خروجی داده، تغییر رمز، حذف حساب (گسترده‌ترین سرویس برنامه) |
| `doctor/service/DoctorService` | جست‌وجوی عمومی، نزدیک‌ترین، پروفایل خود، نزدیک‌ترین نوبت، خلاصهٔ بیمار |
| `doctor/service/SpecialtyService` | فهرست تخصص |
| `appointment/service/BookingProposalService` | چرخهٔ عمر پیش‌نویس و تأیید |
| `appointment/service/SharedSummaryService` | دروازهٔ رضایت برای اشتراک خلاصه با پزشک |
| `assessment/service/AssessmentService` | رد اضطراری، مالکیت، رزرو از ارزیابی |
| `location/service/LocationService`، `AddressService` | فیلتر فاصله، فهرست مناطق، upsert آدرس |
| `audit/service/AuditService` | تشخیص dialect و انتساب عامل |

هیچ تستی برای `UserService`، `DoctorService`، `BookingProposalService`،
`SharedSummaryService`، `AssessmentService`، `LocationService`، `AddressService` یا `AuditService` وجود
ندارد.

برای `SessionService`، فایل تست ردیابی‌شدهٔ `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java` وجود دارد (۲۳ متد `@Test`). این تست‌ها رفتار فعلی سرویس را پوشش می‌دهند: نقش پزشک به‌عنوان `moderator` و بیمار بدون آن، رد غریبه/نوبت لغوشده/نوبت حضوری/خارج از پنجرهٔ زمانی، بازیابی نشست ذخیره‌شده با `JaaS` غیرفعال، صدور توکن و ارتقای نشست با `JaaS` فعال، ذخیره یا رد لینک در `updateLink`، و چرخهٔ عمر نشست (شروع، لغو و تکمیل). این پوشش جامع نیست؛ تأیید زندهٔ `JaaS` و رفتار `Flyway`/پایگاه‌داده همچنان در محدودیت‌های تأیید Phase 1 باقی مانده‌اند.

**برش‌های غایب دیگر:**

- **هیچ `@DataJpaTest` / تست ریپازیتوری** وجود ندارد؛ هیچ تستی assert نمی‌کند نام یک derived query حل
  می‌شود، یک `@Query` معتبر است یا `@EntityGraph` کار می‌کند (همهٔ این‌ها فقط وقتی `contextLoads`
  ریپازیتوری‌ها را می‌سازد بررسی می‌شوند — که خطاهای parse کوئری را می‌گیرد، اما نه بیشتر).
- **تست‌های یکپارچه‌سازی PostgreSQL** وجود دارند (از جمله تست لینک جایگزین Phase 2 و تست‌های `JaaS`/حضور/احراز هویت) و `Testcontainers` نیز در `pom.xml` هست؛ اما این تست‌ها به `HAMYAR_PG_TEST_URL` نیاز دارند و در نبود آن اجرا نمی‌شوند. پوشش سرتاسری مهاجرت‌ها و رفتار هم‌زمانی همهٔ محدودیت‌های exclusion هنوز کامل نیست.
- **تست مهاجرت جامع برای کل مجموعهٔ Flyway** وجود ندارد؛ تست PostgreSQL لینک جایگزین در صورت تنظیم `HAMYAR_PG_TEST_URL` مسیر مهاجرت از `V1` تا `V44` (بدون `V43`) و سپس `V45` را روی یک پایگاه‌دادهٔ موقت PostgreSQL 16 می‌سنجد.
- **هیچ ماتریس منفی امنیتی** روی همهٔ ۸۸ مسیر وجود ندارد: تست‌های برشی کنترلرهای خودشان را پوشش می‌دهند و
  `EndpointRouteCoverageTest` وجود مسیرها را بررسی می‌کند، نه اینکه هر مسیر نقش نادرست را رد کند.
- **هیچ تستی برای شاخه‌های سطح کانتینر `GlobalExceptionHandler`** (`MaxUploadSizeExceeded`،
  `HttpMediaTypeNotSupported`، `ObjectOptimisticLockingFailure`)، برای مسیر خرابی Redis یا برای رفتار
  ارسال تکراری زمان‌بند در دو نمونه وجود ندارد.
- **هیچ تستی برای کش `ActiveUserDirectory`** وجود ندارد (به‌ویژه ۳۰ ثانیه کهنگی پس از غیرفعال کردن حساب).
- `HamyarApplicationTests.contextLoads` context را بالا می‌آورد اما چیزی assert نمی‌کند؛ فقط خطاهای
  سیم‌کشی را می‌گیرد.

## ۱۴.۵ چگونه با مجموعه تست دیباگ کنیم

1. `./mvnw test -Dtest=AppointmentServiceTest#<method>` — سریع‌ترین راه دیدن کد استثنای مورد انتظار برای
   یک قاعدهٔ کسب‌وکار.
2. `./mvnw test -Dtest=EndpointRouteCoverageTest` — پس از افزودن یا تغییر نام یک endpoint، پیام شکست
   مسیرهای گم‌شده/اضافه را فهرست می‌کند.
3. `./mvnw test -Dtest=DtoRulesTest` — پس از افزودن یک DTO، این تست پیش از بازبین به شما می‌گوید نام و
   اجزای آن قاعده‌های API را می‌شکند یا نه.
4. `./mvnw test -Dtest='*ControllerTest'` — کل برش وب (۵۶ مورد) را در چند ثانیه روی زنجیرهٔ امنیتی واقعی
   اجرا می‌کند.

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (شمارش فعلی فایل‌های تست، وجود `Testcontainers` و ۱۵ تست ماژول `video`)، ب (آزمون‌های هدف PRD) و ج (شکاف) اضافه شد.
- تصریح شد که `SessionServiceTest`، `SessionControllerTest`، `JaasWebhookControllerTest` و `AttendanceReportPostgresIntegrationTest` اکنون وجود دارند و ادعای «بدون Testcontainers/بدون تست `SessionService`» کهنه است.
- **به‌روزرسانی Phase 2:** ۷ فایل تست لینک جایگزین (۸۲ `@Test`: ۷۶ غیر PostgreSQL و ۶ PostgreSQL-gated)، شواهد تاریخی اجرای `Stage 2.2`/`Stage 2.2.1` روی PostgreSQL 16 موقت و فرانت‌اند `Stage 2.3.5` (۴۰ فایل، ۴۰۶ تست، `TypeScript` و ساخت قبول) ثبت شد؛ تصریح شد که این تست‌ها در این مرحله اجرا نشدند و E2E واقعی/تأیید زندهٔ Google Meet باقی است.
- **به‌روزرسانی Stage 2.8.6:** وضعیت فایل‌های تست Phase 2 از «ردیابی‌نشده» به «commit‌شده در شاخهٔ `feature/multi-provider-phase-1-2` و ادغام‌نشده در `main`» اصلاح شد و شواهد تاریخی `Stage 2.8.4` (PostgreSQL 16.16، شش تست قبول‌شده، `V45` بدون `V43`، تأیید طرح و حذف کانتینر) ثبت شد.
- **به‌روزرسانی Stage 2.8.11:** تصریح شد که فایل‌های تست Phase 2 اکنون در `main` محلی هستند؛ `main` و `feature/multi-provider-phase-1-2` هر دو روی `f94ff07` قرار دارند. ادغام `Stage 2.8.10` فقط محلی و با `fast-forward` بود، merge commit ساخته نشد و هیچ push یا fetch انجام نشد؛ ادغام با remote در انتظار مجوز جداگانه است.
