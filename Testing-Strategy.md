# راهبرد تست سامانهٔ ویدیویی چندارائه‌دهنده‌ای (Testing Strategy)

> **راهنمای جهت‌دهی:** همهٔ توضیحات این سند فارسی و راست‌به‌چپ است و نام کلاس‌های تست، بسته‌ها، ابزارها، `endpoint`ها و مقادیر فنی داخل بک‌تیک قرار گرفته‌اند. جدول‌ها با سرستون فارسی نوشته شده‌اند و مقادیر فنی در ستون‌ها داخل بک‌تیک‌اند. هر ادعای مربوط به «تست موجود» از بازبینی مستقیم فایل‌های `backend/src/test/java` گرفته شده است.

> **وضعیت اجرا:** در بازبینی اولیه فقط مستندات نوشته شده بود و تست‌ها **اجرا نشده بودند**. عبارت «موجود» در این سند یعنی فایل تست و متدهای آن در مخزن وجود دارند. نتایج اجرای تأییدشدهٔ Phase 1 (Stages 1–7A) و Phase 1 Final Verification در بخش ۸.۱ آمده است.

> **منبع سناریوها:** فایل `backend/docs/PRD.md` در مخزن موجود است. ۱۷ سناریوی بخش ۳ و معیارهای پذیرش بخش ۵ بر پایهٔ الزامات `PRD` و با [`backend/docs/backend-architecture/17-video-provider-architecture.md`](backend/docs/backend-architecture/17-video-provider-architecture.md) هم‌راستاست.

---

## ۱. زیرساخت تست موجود (تأییدشده از کد)

| مورد | وضعیت تأییدشده | مسیر / نام |
|---|---|---|
| فریم‌ورک تست | `JUnit 5` از طریق استارترهای تست `Spring Boot` 4.1.2 روی `Java` 25 | `backend/pom.xml` |
| استارترهای تست | `spring-boot-starter-webmvc-test`، `spring-boot-starter-data-jpa-test`، `spring-boot-starter-security-test` | `backend/pom.xml` |
| کتابخانهٔ mock | `Mockito` با `@MockitoBean` و `MockitoExtension` | کلاس‌های تست |
| `Testcontainers` | نسخهٔ `1.21.4` با وابستگی‌های `postgresql`، `testcontainers` و `junit-jupiter` | `backend/pom.xml` |
| نمونهٔ `Testcontainers` | `AuthLifecycleIntegrationTest` با `@Testcontainers(disabledWithoutDocker = true)` و کانتینرهای `PostgreSQLContainer` (`postgres:16-alpine`) و `GenericContainer` (`redis:7-alpine`) | `backend/src/test/java/ir/ArkByte/hamyar/auth/AuthLifecycleIntegrationTest.java` |
| تست‌های یکپارچه‌سازی PostgreSQL وابسته به محیط | با `@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", matches = "jdbc:postgresql:.*")` فعال می‌شوند و بدون این متغیر **رد می‌شوند (skip)** | نمونه‌ها: `JaasAttendanceEndToEndAcceptanceTest`، `AttendanceReportPostgresIntegrationTest`، `JaasWebhookPostgresTransactionTest`، `FinancialPostgresConcurrencyIntegrationTest` |
| برش کنترلر | `@WebMvcTest` با پایهٔ `WebMvcTestSupport`، زنجیرهٔ امنیتی واقعی و `MockMvc` | `backend/src/test/java/ir/ArkByte/hamyar/controller/` |
| تست کامل زمینه | `@SpringBootTest` + `@AutoConfigureMockMvc` در `JaasAttendanceEndToEndAcceptanceTest` | `backend/src/test/java/ir/ArkByte/hamyar/video/` |
| پیکربندی پیش‌فرض تست | `H2` درون‌حافظه با `ddl-auto=create-drop` و `spring.flyway.enabled=false`؛ مهاجرت‌ها فقط در تست‌های PostgreSQL اجرا می‌شوند | `backend/src/test/resources/application.properties` |
| کلید تست `JaaS` | تولید جفت‌کلید `RSA` موقت در حافظه با `TestJaasKeys`؛ هیچ راز واقعی در مخزن نیست | `backend/src/test/java/ir/ArkByte/hamyar/support/TestJaasKeys.java` |
| شمارش کل تست‌ها | **۱۳۴ فایل `*Test*.java`** در `backend/src/test/java` | بازبینی `glob` |
| تست‌های ماژول `video` | **۱۵ فایل** در `backend/src/test/java/ir/ArkByte/hamyar/video/` | بخش ۱.۱ |
| ابزار شبیه‌ساز `HTTP` | هیچ وابستگی `WireMock` یا `MockWebServer` در `backend/pom.xml` وجود ندارد | `backend/pom.xml` |
| افزونهٔ جدا برای تست یکپارچه | `maven-failsafe-plugin` و `@Tag("integration")` وجود ندارند؛ همهٔ تست‌ها با `./mvnw test` اجرا می‌شوند | `backend/pom.xml` |

### ۱.۱. فهرست تست‌های ویدیویی موجود

| فایل تست | حوزه |
|---|---|
| `JaasTokenIssuerTest` | ساختار و امضای توکن `RS256`، claimها، سقف عمر، `moderator`، خطاهای پیکربندی |
| `JaasSignatureVerifierTest` | امضای `HMAC-SHA256`، تلورانس زمان، طرح `v1`، مقایسهٔ زمان‌ثابت، نبود راز |
| `JaasRoomServiceTest` | قالب `URL` اتاق، چرخش لینک قدیمی یا دستی، پایداری اتاق |
| `JaasWebhookIntakeServiceTest` | ذخیرهٔ `PENDING`، تکراری، هم‌زمانی دو تحویل یکسان |
| `JaasWebhookProcessingTest` | پردازش یک‌باره، رقابت دو کارگر، تلاش مجدد، `FAILED` نهایی، بازیابی claim رهاشده، ترتیب زمانی رویداد |
| `JaasWebhookProcessingSchedulerTest` | پردازش دستهٔ رویدادهای سررسید، رد شدن رویداد متعلق به کارگر دیگر، ادامهٔ دسته پس از خطا |
| `JaasWebhookProcessingStateServiceTest` | شمارش وضعیت‌های صف و انتساب رویداد به جلسه |
| `JaasWebhookPostgresTransactionTest` | اتمی بودن تراکنش `JOIN` و وضعیت `PROCESSED` روی PostgreSQL |
| `JaasRoomBindingHandlerTest` | اتصال رویداد به جلسه، رد `App ID` دیگر یا اتاق ناشناس، اتاق چرخیده، هم‌زمانی، اتاق مبهم |
| `JaasParticipantConnectionTest` | ساخت و بستن اتصال، تکراری `JOIN`/`LEAVE`، `LEAVE` پیش از `JOIN`، اتصال مجدد، هم‌زمانی |
| `JaasParticipantIdentityTest` | هویت تأییدشدهٔ شرکت‌کننده و عدم حدس زدن کاربر ناشناس |
| `JaasAttendanceServiceTest` | محاسبهٔ مدت و درصد حضور، هم‌پوشانی، اتصال باز، ردیف نامعتبر، نقش متناقض |
| `JaasConnectionDurationServiceTest` | مدت هر اتصال، اتصال صفرثانیه، باز، نامعتبر، جمع و اجتماع بازه‌ها |
| `JaasAttendanceEndToEndAcceptanceTest` | جریان کامل `JaaS` از صدور توکن تا وب‌هوک امضاشده و گزارش حضور روی PostgreSQL |
| `AttendanceReportPostgresIntegrationTest` | گزارش حضور روی PostgreSQL با مهاجرت‌ها |

تست‌های مرتبط بیرون از پوشهٔ `video`:

| فایل تست | حوزه |
|---|---|
| `controller/SessionControllerTest` | قرارداد `GET /appointments/{id}/session`، `PUT /appointments/{id}/session/link`، پاسخ `200` با `JaaS` غیرفعال، خطاهای `401`/`403`/`404`/`409`/`422` |
| `controller/JaasWebhookControllerTest` | قرارداد `POST /webhooks/jaas`، امضای نامعتبر، `400`/`413`/`415`/`503`، معافیت از `CSRF` |
| `controller/AttendanceReportControllerTest` | قرارداد `GET /appointments/{id}/attendance-report` و مجوز دسترسی |
| `service/SessionServiceTest` | پزشک به‌عنوان `moderator`، بیمار بدون `moderator`، غریبه، نوبت لغوشده، پنجرهٔ زمانی، `JaaS` غیرفعال (دادهٔ ذخیره‌شده و `joinUrl`/`meeting` تهی)، ذخیرهٔ لینک با `JaaS` غیرفعال، رد `422` با `JaaS` فعال، ارتقای وضعیت جلسه |
| `service/AttendanceReportServiceTest` | منطق گزارش حضور در لایهٔ سرویس |
| `controller/WebMvcTestSupport` | پایهٔ برش وب با زنجیرهٔ امنیتی واقعی |

---

## ۲. سطوح تست

| سطح | هدف | ابزار و الگوی موجود در پروژه | نمونهٔ مناسب برای قابلیت‌های هدف |
|---|---|---|---|
| **واحد (Unit)** | منطق انتخاب، قواعد `failover`، ساخت توکن، محاسبهٔ سلامت و نگاشت وضعیت بدون `Spring` یا شبکه | `JUnit 5` + `MockitoExtension` + `Clock` ثابت؛ همان سبک `SessionServiceTest` و `JaasTokenIssuerTest` | `ProviderSelectionServiceTest`، `SelfHostedJitsiProviderTest`، `FallbackLinkProviderTest` |
| **یکپارچه‌سازی (Integration)** | تعامل با پایگاه‌داده، قفل ردیف، مهاجرت `V45`، تراکنش وب‌هوک، هم‌زمانی واقعی و اتصال `MockMvc` به سرویس‌های واقعی | `@SpringBootTest` با `MockMvc` و `PostgreSQL` (الگوی `HAMYAR_PG_TEST_URL`) یا `Testcontainers`؛ `@DynamicPropertySource`؛ الگوی `JaasAttendanceEndToEndAcceptanceTest` و `JaasWebhookPostgresTransactionTest` | تست هم‌زمانی انتخاب ارائه‌دهنده، تست مهاجرت `V45` روی پایگاه‌دادهٔ دارای داده، تست اتمی `failover` |
| **سرتاسری (End-to-End)** | سفر کامل پزشک و بیمار: دریافت دادهٔ ورود، ورود به اتاق، وب‌هوک، گزارش حضور، `failover` و `reconnect` از طریق `HTTP` واقعی | `@SpringBootTest` + `@AutoConfigureMockMvc` روی `PostgreSQL`؛ جایگزینی فقط سرویس‌های بیرونی (ساعت، `Redis`، `SMTP`)؛ الگوی `JaasAttendanceEndToEndAcceptanceTest` | سناریوهای ۱ تا ۷، ۱۱ تا ۱۵ در جدول بخش ۳ |

---

## ۳. ماتریس ۱۷ سناریوی PRD

راهنمای ستون «وضعیت تست فعلی»:

- **موجود:** تست متناظر در مخزن هست و رفتار فعلی را پوشش می‌دهد.
- **جزئی:** بخشی از رفتار فعلی تست دارد، اما سناریوی هدف یا بخش تازه باید تست شود.
- **باید نوشته شود:** هیچ تست متناظری وجود ندارد؛ چون قابلیت هنوز در کد نیست.

| # | سناریو | سطح پیشنهادی | وضعیت تست فعلی | شرح تست موجود یا اقدام لازم |
|---|---|---|---|---|
| ۱ | همهٔ ارائه‌دهنده‌ها در دسترس‌اند | واحد + یکپارچه | **جزئی** | مسیر فعلی `JaaS` در `SessionServiceTest#doctorGetsAModeratorToken` و `SessionControllerTest#doctorReceivesTheMeetingBlock` تست شده است. انتخاب `SELF_HOSTED_JITSI` به‌عنوان اولویت اول و ثبت `provider` روی `VirtualSession` باید در `ProviderSelectionServiceTest` و تست یکپارچهٔ جدید نوشته شود. |
| ۲ | `Self-hosted Jitsi` در دسترس نیست | واحد + یکپارچه | **باید نوشته شود** | ارائه‌دهندهٔ `SELF_HOSTED_JITSI` هنوز وجود ندارد. تست واحد با آداپتور جعلی که `UNAVAILABLE` یا `DEGRADED` برمی‌گرداند و انتظار انتخاب `JAAS` با `fallback_reason=SELF_HOSTED_UNHEALTHY`؛ تست یکپارچه با `HealthCheck` کنترل‌شده. |
| ۳ | `JaaS` در دسترس نیست | واحد + یکپارچه | **جزئی** | `JaaS` غیرفعال در `SessionServiceTest#disabledJaasReturnsPersistedSessionWithoutMeeting`، `SessionServiceTest#disabledJaasDoctorReceivesPersistedSessionWithoutMeeting`، `SessionControllerTest#disabledJaasReturnsPersistedSession` و `SessionControllerTest#disabledJaasReturnsPersistedSessionToDoctor` پوشش دارد (پاسخ `200` با دادهٔ ذخیره‌شده و `joinUrl`/`meeting` تهی). رفتار `failover` به لینک جایگزین یا `Self-hosted Jitsi` در حالت `UNAVAILABLE` باید نوشته شود. |
| ۴ | هر دو ارائه‌دهندهٔ اصلی در دسترس نیستند | واحد + سرتاسری | **باید نوشته شود** | هیچ منطق یا تستی برای `FALLBACK_LINK` وجود ندارد. تست باید انتخاب `FALLBACK_LINK`، `fallback_reason` مناسب و یکسان بودن لینک برای پزشک و بیمار را تأیید کند. |
| ۵ | خطای ساخت اتاق | واحد + یکپارچه | **جزئی** | خلق اتاق فعلی `JaaS` به `JaasRoomService`/`MeetingUrlGenerator` محدود است و `JaasRoomServiceTest` (پایداری، چرخش، اتاق یکتا) و `SessionServiceTest#bookingSettlesTheRoom` وجود دارند. اما بک‌اند تماس شبکه‌ای برای ساخت اتاق نمی‌زند و تست خطای ساخت اتاق برای `createRoom` هدف (هر دو ارائه‌دهندهٔ `Jitsi` و `JaaS`) و انتقال به ارائه‌دهندهٔ بعدی باید نوشته شود. |
| ۶ | `JWT` نامعتبر | واحد + سرتاسری | **جزئی** | ساخت و امضای توکن `JaaS` در `JaasTokenIssuerTest` تست شده و رد توکن دسترسی نامعتبر در `JwtAuthenticationFilterTest` و تست‌های امنیتی وجود دارد. برای `Self-hosted Jitsi`، تست صدور `HS256` با `iss`/`aud`/`sub` مطابق `infra/jitsi/.env.example` و تست رد توکن دست‌کاری‌شده یا منقضی باید نوشته شود؛ اعتبارسنجی سمت `Jitsi` بیرون از بک‌اند است و در تست یکپارچه با پشتهٔ واقعی (اختیاری) بررسی می‌شود. |
| ۷ | شرکت‌کنندهٔ غیرمجاز | واحد + سرطاسری | **موجود (برای `JaaS` فعلی)** | `SessionServiceTest#strangerGetsNoMeeting`، `SessionControllerTest#anonymousIsUnauthorized`، `JaasWebhookControllerTest#missingSignatureIsUnauthorized` و `JaasAttendanceEndToEndAcceptanceTest#attendanceReportAuthorization` وجود دارند. برای دادهٔ ورود ارائه‌دهنده‌های جدید و `endpoint`های `reconnect` باید همان سناریو تکرار شود. |
| ۸ | پزشک پیش از بیمار وارد می‌شود | یکپارچه + سرتاسری | **جزئی** | در `JaasAttendanceEndToEndAcceptanceTest#fullJourneyFromSignedWebhookToCompleteReport` پزشک اول رویداد `PARTICIPANT_JOINED` دارد و در `SessionServiceTest` توکن پزشک و بیمار جداگانه بررسی می‌شود. تست صریح «پزشک اول وارد شده، بیمار هنوز وارد نشده» برای انتخاب/ورود ارائه‌دهندهٔ هدف باید نوشته شود. |
| ۹ | بیمار پیش از پزشک وارد می‌شود | یکپارچه + سرتاسری | **جزئی** | رفتار اتصال‌ها در `JaasParticipantConnectionTest` (ترکیب‌های `JOIN`/`LEAVE`) پوشش دارد، اما سناریوی سرتاسری «بیمار اول» با انتخاب ارائه‌دهنده باید نوشته شود. |
| ۱۰ | درخواست‌های هم‌زمان ورود | یکپارچه (PostgreSQL) | **جزئی** | هم‌زمانی در لایه‌های فعلی پوشش دارد: `JaasWebhookIntakeServiceTest#concurrentDuplicatesCreateOneRow`، `JaasWebhookProcessingTest#concurrentClaimsTakeOneRow`، `JaasRoomBindingHandlerTest#concurrentEventsOfOneRoomBindTheSameSession` و `JaasParticipantConnectionTest`. اما هم‌زمانی دو درخواست ورود روی `SessionService` و انتخاب/چرخش اتاق تست مستقیم ندارد؛ تست هم‌زمانی `ProviderSelectionService` با قفل ردیف و `idempotent` بودن نتیجه باید نوشته شود. |
| ۱۱ | خرابی ارائه‌دهنده پیش از شروع جلسه | واحد + سرتاسری | **باید نوشته شود** | `failover` پیش از شروع وجود ندارد. تست واحد باید سناریوی `healthCheck` ناموفق را پیش از `join` بررسی کند و تست سرتاسری انتخاب ارائه‌دهندهٔ جایگزین و صدور دادهٔ ورود جدید را تأیید کند. |
| ۱۲ | خرابی ارائه‌دهنده در میانهٔ جلسهٔ فعال | واحد + سرتاسری | **باید نوشته شود** | هیچ پایش زمان اجرا یا رویداد `failover` در جلسهٔ فعال وجود ندارد. تست باید نشان دهد جلسه بدون انتقال شفاف رسانه، نیاز به خروج و ورود مجدد هر دو طرف دارد و `failover_count` افزایش می‌یابد. |
| ۱۳ | بازیابی ارائه‌دهنده | واحد + یکپارچه | **باید نوشته شود** | پایش سلامت و بازیابی وجود ندارد. تست باید تأیید کند بازیابی `SELF_HOSTED_JITSI` **جلسهٔ فعال را به‌صورت خودکار جابه‌جا نمی‌کند** و فقط جلسهٔ بعدی یا `reconnect` صریح از آن استفاده می‌کند. |
| ۱۴ | اتصال مجدد پس از `failover` | واحد + سرتاسری | **باید نوشته شود** | `endpoint` و منطق `reconnect` وجود ندارند. اتصال مجدد در سطح حضور فعلی تست دارد (`JaasParticipantConnectionTest#reconnectKeepsSeparateConnections`، `JaasConnectionDurationServiceTest#reconnectRowsStaySeparateConnections`، `JaasAttendanceServiceTest#reconnectInANewMeetingSessionIsGrouped`)، اما `reconnect` پس از `failover` باید تست شود. |
| ۱۵ | لینک جایگزین منقضی‌شده | واحد + سرتاسری | **باید نوشته شود** | `FALLBACK_LINK` وجود ندارد. پنجرهٔ زمانی جلسه در `SessionServiceTest#tooEarlyIsRefused` و `#tooLateIsRefused` پوشش دارد، اما انقضای لینک مشترک و رد برگرداندن آن پس از انقضا باید تست شود. |
| ۱۶ | رویدادهای وب‌هوک تکراری | واحد + یکپارچه | **موجود (برای `JaaS` فعلی)** | `JaasWebhookControllerTest#duplicateDeliveryIsOk`، `JaasWebhookIntakeServiceTest#repeatedDeliveryIsReportedAsDuplicateAndNoRow` و `#concurrentDuplicatesCreateOneRow`، `JaasParticipantConnectionTest#duplicateJoinKeepsOneRow` و `#duplicateLeaveKeepsOneRow` و بخش تکراری در `JaasAttendanceEndToEndAcceptanceTest#fullJourneyFromSignedWebhookToCompleteReport`. اگر ارائه‌دهندهٔ جدید وب‌هوک بفرستد، همان تست‌ها باید گسترش یابند. |
| ۱۷ | رویدادهای وب‌هوک خارج از ترتیب | واحد + یکپارچه | **موجود (برای `JaaS` فعلی)** | `JaasRoomBindingHandlerTest#roomDestroyedBeforeRoomCreatedBinds`، `#participantEventBeforeRoomCreatedBinds` و `#outOfOrderTimestampsDoNotChangeTheBinding`؛ `JaasParticipantConnectionTest#leaveBeforeJoinKeepsNoJoinTime`، `#earlierJoinReconcilesTheLeaveOnlyRow` و `#joinAfterTheRecordedLeaveIsIgnored`؛ `JaasWebhookProcessingTest#dueEventsFollowTheEventTimestamp`؛ `JaasAttendanceEndToEndAcceptanceTest#deliveryOrderDoesNotChangeTheConnection`. |

---

## ۴. الزامات رگرسیون

تغییرات ویدیویی نباید رفتار موجود نوبت، پرداخت، احراز هویت و اعلان را بشکنند. این تست‌های موجود باید همچنان سبز بمانند (در بازبینی اولیه اجرا نشدند؛ نتایج اجرای Phase 1 در بخش ۸.۱ است):

| حوزه | تست‌های موجود که باید پایدار بمانند | چه چیزی را محافظت می‌کنند |
|---|---|---|
| نوبت و رزرو | `AppointmentServiceTest`، `AppointmentControllerTest`، `BookingProposalServiceTest`، `AppointmentExpiryPostgresIntegrationTest`، `AppointmentDetailPostgresIntegrationTest` | قفل اسلات، وضعیت نوبت، لغو، جابه‌جایی، انقضا |
| پرداخت و کیف پول | `PaymentServiceTest`، `WalletServiceTest`، `WalletPaymentSecurityTest`، `FinancialPostgresConcurrencyIntegrationTest`، `RefundClaimServiceTest`، `AppointmentPendingPaymentPostgresIntegrationTest` | مبلغ، وضعیت پرداخت، بازپرداخت، دسترسی کیف پول |
| احراز هویت و مجوزدهی | `AuthServiceTest`، `AuthControllerTest`، `AuthLifecycleIntegrationTest`، `JwtAccessTokenIssuerTest`، `JwtRefreshTokenIssuerTest`، `JwtAuthenticationFilterTest`، `CsrfProtectionTest`، `SecurityCorsTest` | ورود، توکن دسترسی، کوکی، `CSRF`، نقش‌ها |
| اعلان و یادآوری | `NotificationServiceTest`، `NotificationControllerTest`، `ReminderServiceTest`، `ReminderDispatchSchedulerTest` | ساخت و خواندن اعلان، زمان‌بندی یادآوری |
| قرارداد عمومی | `EndpointRouteCoverageTest`، `DtoRulesTest`، `DtoValidationTest`، `DtoJsonTest`، `EntityModelTest`، `HamyarApplicationTests` | وجود همهٔ `endpoint`های مستند، قواعد `DTO`، شمارش دقیق ۴۴ کلاس `@Entity` و بالا آمدن زمینه |
| ویدیوی فعلی | همهٔ ۱۵ تست `video`، `SessionControllerTest`، `JaasWebhookControllerTest`، `AttendanceReportControllerTest`، `SessionServiceTest`، `AttendanceReportServiceTest` | قرارداد فعلی `JaaS`: توکن، امضای وب‌هوک، اتاق، گزارش حضور و کدهای خطا |

قواعد رگرسیون برای فازهای بعدی:

- **قرارداد `API` بدون تغییر شکستنی:** مسیرها، متدهای `HTTP`، نام فیلدهای پاسخ فعلی و کدهای خطای `AUTH-011`، `AUTH-012`، `AUTH-013`، `RES-001`، `BIZ-010`، `SRV-002`، `VAL-001`، `VAL-002` و `VAL-003` باید حفظ شوند. فیلد جدید مثل `provider` و `providerStatus` فقط افزایشی باشد. وجود `SRV-002` در این فهرست به معنی `503` برای `GET /session` با `JaaS` غیرفعال نیست؛ آن مسیر `200` با دادهٔ ذخیره‌شده و `joinUrl`/`meeting` تهی می‌دهد و `SRV-002` برای وب‌هوک بدون راز و سرویس‌های پیکربندی‌نشده باقی می‌ماند.
- **مهاجرت `V45`:** باید هم روی پایگاه‌دادهٔ خالی و هم روی پایگاه‌دادهٔ دارای ردیف‌های قدیمی `virtual_sessions` (با الگوی تست‌های `*MigrationUpgradePostgresIntegrationTest`) اجرا شود.
- **شمارش موجودیت‌ها:** `EntityModelTest` دقیقاً ۴۴ کلاس `@Entity` را تأیید می‌کند؛ اگر موجودیت جدیدی اضافه شود، این تست باید به‌روزرسانی شود و اگر موجودیتی اضافه نمی‌شود، باید بدون تغییر سبز بماند.
- **پوشش مسیرها:** افزودن `endpoint`های جدید ممکن است به `EndpointRouteCoverageTest` و به‌روزرسانی سند مسیرهای `API` نیاز داشته باشد.
- **`CSRF` و امنیت:** مسیر وب‌هوک جدید (در صورت وجود) باید مانند `POST /webhooks/jaas` از `CSRF` معاف باشد و سایر مسیرهای `POST` همچنان `CSRF` را اعمال کنند (تست‌های `JaasWebhookControllerTest#otherPostRoutesStillNeedCsrf` و `#otherRoutesStillNeedAuthentication`).
- **عدم افشای داده:** هیچ پاسخ یا لاگی نباید `JWT` کامل، راز وب‌هوک، `private key`، `rawBody` یا شناسه‌های داخلی شرکت‌کننده را افشا کند.

---

## ۵. معیارهای پذیرش هر فاز

معیارهای زیر بر پایهٔ الزامات `backend/docs/PRD.md`، قرارداد تأییدشدهٔ Phase 1 و [`17-video-provider-architecture.md`](backend/docs/backend-architecture/17-video-provider-architecture.md) است.

| فاز | معیارهای پذیرش |
|---|---|
| **فاز ۱ — تکمیل `JaaS`** | ۱) توکن `JaaS` با `RS256` و claimهای فعلی صادر شود و فقط پزشک `moderator="true"` بگیرد. ۲) `GET /appointments/{id}/session` فقط برای پزشک و بیمار همان نوبت و داخل پنجرهٔ زمانی مجاز باشد؛ با `JaaS` غیرفعال پاسخ `200` اطلاعات ذخیره‌شدهٔ جلسه را با `joinUrl=null` و `meeting=null` برگرداند و ارتقای `SCHEDULED` به `IN_PROGRESS` مستقل از `JaaS` انجام شود؛ با `JaaS` فعال پزشک و بیمار همان اتاق را با توکن و انقضای معتبر دریافت کنند و فیلد عمومی `meeting.room` حفظ شود. ۳) `PUT /appointments/{id}/session/link` مجوز، مالکیت، وضعیت نوبت و اعتبارسنجی نشانی را حفظ کند؛ با `JaaS` غیرفعال لینک را ذخیره و پاسخ را با `joinUrl=null` و `meeting=null` برگرداند؛ با `JaaS` فعال `422 BIZ-010` برگردد و ذخیره‌سازی ناخواسته رخ ندهد. ۴) وب‌هوک با امضای نامعتبر یا بدون امضا با `401 AUTH-013` رد شود، تحویل تکراری تغییری ایجاد نکند و گزارش حضور از رویدادهای ذخیره‌شده فقط برای دو طرف نوبت درست باشد. ۵) فرانت‌اند اطلاعات جلسه را در بارگذاری صفحهٔ نوبت برای وضعیت‌های پشتیبانی‌شده بازیابی کند، ورود را فقط با پیکربندی معتبر نمایش دهد و هنگام Join اطلاعات، توکن و اتاق تازه بگیرد؛ انقضا، کلیک تکراری، پاسخ کهنه و پاک‌سازی نمونهٔ `Jitsi` پوشش داده شود. ۶) رگرسیون نوبت، پرداخت، احراز هویت و اعلان و تست‌های `JaaS` قبول شوند. |
| **فاز ۲ — لینک جایگزین مشترک** | ۱) پزشک و بیمار همان نوبت دقیقاً یک `URL` مشترک دریافت کنند. ۲) لینک تاریخ انقضا داشته باشد و پس از انقضا برگردانده نشود. ۳) فقط دو طرف نوبت و فقط داخل پنجرهٔ مجاز به لینک دسترسی داشته باشند (غریبه `404`/`403` مطابق قرارداد فعلی). ۴) جریان لینک جایگزین مستقل از `JaaS` کار کند و رفتار موجود `JaaS` و تست‌های رگرسیون حفظ شود. ۵) `PUT /appointments/{id}/session/link` همچنان بدون شکستن قرارداد فعلی رفتار مستند داشته باشد. |
| **فاز ۳ — `Self-hosted Jitsi`** | ۱) پشتهٔ چهارکانتینری `web`، `prosody`، `jicofo` و `jvb` از `compose.yaml` ریشه جدا و فقط با `UDP 10000` عمومی بالا بیاید. ۲) احراز هویت `JWT` با `ENABLE_AUTH=1`، `AUTH_TYPE=jwt` و `JWT_ALLOW_EMPTY=0` فعال باشد و ورود بدون توکن رد شود. ۳) بک‌اند آداپتور `SELF_HOSTED_JITSI` را با توکن `HS256` و پیکربندی فقط از محیط پیاده کند. ۴) `healthCheck` هر چهار سرویس را بسنجد. ۵) راز مشترک فقط سمت سرور بماند و در پاسخ یا لاگ نیاید. |
| **فاز ۴ — انتخاب خودکار و `failover`** | ۱) اولویت دقیق `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` رعایت شود. ۲) انتخاب فقط در بک‌اند انجام شود. ۳) انتخاب هم‌زمانی‌امن و `idempotent` باشد و نتیجه روی `VirtualSession` ذخیره شود. ۴) در خرابی ارائه‌دهنده، `failover` با `reconnect` کنترل‌شده انجام شود و انتقال شفاف رسانهٔ زنده ادعا یا پیاده نشود. ۵) بازیابی ارائه‌دهندهٔ بالاتر جلسهٔ فعال را خودکار جابه‌جا نکند. ۶) رویدادهای لاگ انتخاب، `failover` و `reconnect` بدون `JWT`/راز ثبت شوند. ۷) همهٔ ۱۷ سناریوی بخش ۳ تست داشته باشند. |

---

## ۶. شبیه‌سازی خرابی ارائه‌دهنده در تست‌ها

روش‌های پیشنهادی برای تزریق کنترل‌شدهٔ خرابی، متناسب با زیرساخت موجود پروژه:

| نیاز تست | روش پیشنهادی | توضیح |
|---|---|---|
| وضعیت سلامت ارائه‌دهنده | تعریف `HealthCheck` به‌صورت اینترفیس و تزریق نمونهٔ جعلی با `@MockitoBean` یا `@TestConfiguration` (الگوی `JaasWebhookProcessingTest.TestConfig`) | تست‌های واحد و برش وب بدون شبکه و قطعی اجرا می‌شوند؛ می‌توان توالی `AVAILABLE` سپس `UNAVAILABLE` سپس `AVAILABLE` را برای تست بازیابی تنظیم کرد |
| پاسخ `HTTP` سرویس‌های `Jitsi` (`web`، `prosody`، `jicofo`، `jvb`) و `JaaS` | جایگزینی کلاینت سلامت با mock در `ProviderSelectionServiceTest` / `SelfHostedJitsiProviderTest`؛ برای تست سطح `HTTP` می‌توان از `com.sun.net.httpserver.HttpServer` کتابخانهٔ `JDK` روی `127.0.0.1` استفاده کرد | `WireMock` و `MockWebServer` در `pom.xml` نیستند؛ استفاده از `HttpServer` نیازی به وابستگی جدید ندارد و اگر بعداً کلاینت واقعی اضافه شود، تست `HTTP` کامل می‌شود |
| خطای `createRoom` یا `join` | آداپتور جعلی که استثنا پرتاب می‌کند یا مقدار خطا برمی‌گرداند؛ با `Mockito.doThrow(...)` | تست انتقال به ارائه‌دهندهٔ بعدی و شمارش `failover_count` بدون تماس با سرویس بیرونی |
| عبور زمان و انقضا | `Clock` تزریقی و قابل تغییر، مانند `@MockitoBean private Clock clock` در `JaasAttendanceEndToEndAcceptanceTest` | تست انقضای لینک جایگزین، تلورانس امضا، `TTL` کش سلامت و پنجرهٔ زمانی جلسه به‌صورت قطعی |
| `JWT` نامعتبر | ساخت توکن با کلید یا راز اشتباه، تغییر یک بایت از بدنه یا امضا، یا زمان منقضی؛ الگوی `JaasTokenIssuerTest` و `TestJaasKeys` | بدون استفاده از توکن واقعی یا راز واقعی |
| وب‌هوک نامعتبر | ارسال بدنه بدون امضا، امضای غلط، `timestamp` قدیمی یا `JSON` خراب؛ الگوی `JaasWebhookControllerTest` | تأیید `401`/`400`/`413`/`415`/`503` و عدم ذخیره |
| هم‌زمانی | دو یا چند نخ با `ExecutorService` و `CountDownLatch` روی `MockMvc` یا سرویس واقعی با `PostgreSQL`؛ الگوی `JaasWebhookIntakeServiceTest#concurrentDuplicatesCreateOneRow` و `JaasWebhookProcessingTest#concurrentClaimsTakeOneRow` | اثبات قفل ردیف، یکتایی اتاق و برگشت نتیجهٔ `idempotent` |
| وابستگی به محیط | `@EnabledIfEnvironmentVariable(named = "HAMYAR_PG_TEST_URL", ...)` برای تست‌های `PostgreSQL` و `@Testcontainers(disabledWithoutDocker = true)` برای تست‌های کانتینری | تست‌های `PostgreSQL`/`Testcontainers` بدون محیط مناسب skip می‌شوند؛ تست‌های واحد همیشه اجرا می‌شوند |
| تنظیمات فازها | `@DynamicPropertySource` یا propertyهای `@SpringBootTest` مانند `hamyar.jaas.enabled=false` یا `HAMYAR_JITSI_ENABLED=false` و TTLهای کوتاه | فعال/غیرفعال کردن ارائه‌دهنده‌ها و کش سلامت بدون تغییر فایل `application.properties` |

اصول کلی شبیه‌سازی:

- هرگز در تست‌ها به پشتهٔ واقعی `Jitsi`، سرویس واقعی `JaaS` یا اینترنت متصل نشویم؛ همهٔ تست‌ها باید آفلاین و تکرارپذیر باشند.
- هرگز راز، کلید خصوصی، `JWT` واقعی یا `webhook secret` واقعی در مخزن تست قرار نگیرد؛ الگوی `TestJaasKeys` و مقدارهای `test-only` حفظ شود.
- تست‌های سلامت باید هم حالت موفق و هم حالت خطا و هم حالت `DEGRADED` را پوشش دهند و نتیجهٔ کش را با تغییر `Clock` بررسی کنند.
- برای اطمینان از «عدم جابه‌جایی خودکار جلسهٔ فعال»، تست باید پس از بازیابی ارائه‌دهندهٔ بالاتر، هنوز همان `provider` قبلی را روی `VirtualSession` ببیند.

---

## ۷. شکاف‌های کد که بر تست اثر می‌گذارند

| شکاف کد | اثر بر تست | راه‌حل پیشنهادی |
|---|---|---|
| هیچ پورت `VideoProvider`، `ProviderSelectionService` یا `HealthCheck` وجود ندارد | تست‌های سناریوهای ۱ تا ۵ و ۱۱ تا ۱۵ قابل نوشتن نیستند | ابتدا اینترفیس‌ها و آداپتورها اضافه شوند؛ تست‌های واحد همراه با پیاده‌سازی نوشته شوند |
| `SessionService` مستقیماً به کلاس‌های `JaaS` وابسته است | جایگزینی ارائه‌دهنده در تست بدون تغییر وابستگی‌ها ممکن نیست | وابسته کردن `SessionService` فقط به پورت و `ProviderSelectionService` پیش از نوشتن تست‌های چندارائه‌دهنده |
| هیچ پیاده‌سازی سلامت با کلاینت `HTTP` وجود ندارد | شبیه‌سازی خطای واقعی شبکه در سطح `HTTP` فعلاً بی‌معناست | پس از افزودن کلاینت سلامت، تست با `HttpServer` محلی یا mock نوشته شود |
| هیچ وابستگی `WireMock`/`MockWebServer` در `pom.xml` نیست | تست `HTTP` کامل نیاز به ابزار جدید دارد | در صورت نیاز در فاز ۳/۴ یک وابستگی تست اضافه شود یا از `HttpServer` `JDK` استفاده شود |
| تست‌های `PostgreSQL` به `HAMYAR_PG_TEST_URL` نیاز دارند و تست `Testcontainers` به `Docker` | در محیط بدون `PostgreSQL`/`Docker` بخشی از تست‌های هم‌زمانی و مهاجرت اجرا نمی‌شود | در `CI` و پیش از پذیرش فازها، `HAMYAR_PG_TEST_URL` یا `Docker` فراهم شود و خروجی skip بررسی شود |
| مهاجرت‌های `Flyway` به‌صورت پیش‌فرض در تست خاموش‌اند (`src/test/resources/application.properties`) | خطای SQL مهاجرت `V45` در تست‌های `H2` دیده نمی‌شود | افزودن تست مهاجرت روی `PostgreSQL` با `spring.flyway.enabled=true` و `ddl-auto=validate` (الگوی `JaasAttendanceEndToEndAcceptanceTest`) |
| `EntityModelTest` دقیقاً ۴۴ کلاس `@Entity` را تأیید می‌کند | افزودن موجودیت جدید تست را می‌شکند | اگر فیلدهای جدید روی `VirtualSession` اضافه شوند و موجودیتی اضافه نشود، تست به‌روزرسانی لازم ندارد؛ در غیر این صورت عدد تست و سند باید هم‌زمان اصلاح شوند |
| `EndpointRouteCoverageTest` مسیرهای مستندشده را مقایسه می‌کند | افزودن `endpoint`های جدید ممکن است به‌روزرسانی سند مسیرها و تست نیاز داشته باشد | هر `endpoint` جدید در همان تغییر در سند مسیرهای `API` و تست پوشش مسیر ثبت شود |
| فایل `PRD` در `backend/docs/PRD.md` اکنون در Git ردیابی می‌شود | مبنای الزامات در clone تازه در دسترس است | ارجاع‌ها به `PRD` ردیابی‌شده به‌روزرسانی شدند |
| هیچ تستی برای انتخاب ارائه‌دهنده، `failover`، `reconnect` یا لینک جایگزین وجود ندارد | پوشش فعلی فقط رفتار `JaaS` را تضمین می‌کند | نوشتن تست‌های جدول بخش ۳ همراه با هر فاز و افزودن آن‌ها به رگرسیون |

---

## ۸. اجرای تست‌ها (دستورهای موجود)

دستورهای زیر بر اساس ساختار `Maven` مخزن است. آن‌ها در بازبینی اولیه اجرا نشدند؛ نتایج اجرای Phase 1 (Stages 1–7A) و Phase 1 Final Verification در بخش ۸.۱ آمده است:

```bash
# همهٔ تست‌های واحد و برش وب (H2)
./mvnw test

# فقط تست‌های ویدیویی موجود
./mvnw test -Dtest='ir.ArkByte.hamyar.video.*Test'

# تست‌های کنترلر جلسه و وب‌هوک
./mvnw test -Dtest=SessionControllerTest,JaasWebhookControllerTest,AttendanceReportControllerTest

# تست سرتاسری قبولى روی PostgreSQL (نیازمند متغیر محیطی)
HAMYAR_PG_TEST_URL=jdbc:postgresql://127.0.0.1:5432/hamyar_test ./mvnw test -Dtest=JaasAttendanceEndToEndAcceptanceTest
```

نکته: در نبود `HAMYAR_PG_TEST_URL` تست‌های `PostgresIntegrationTest` و `JaasAttendanceEndToEndAcceptanceTest` اجرا نمی‌شوند (skip) و نباید سبز بودن آن‌ها را نتیجه گرفت.

### ۸.۱. نتایج اجرای Phase 1 (Stages 1–7A) و Phase 1 Final Verification

- بک‌اند: اجرای تازهٔ مجموعهٔ رگرسیون Phase 1 شامل `ir.ArkByte.hamyar.video.*Test`، `SessionServiceTest`، `SessionControllerTest`، `AttendanceReportControllerTest`، `AttendanceReportServiceTest`، `JaasWebhookControllerTest`، `AppointmentServiceTest`، `PaymentServiceTest`، `NotificationServiceTest` و `AuthServiceTest`: ۳۹۱ تست اجرا شد، ۰ خرابی، ۰ خطا و ۴۰ تست رد شد. تست‌های ردشده همگی PostgreSQL-gated بودند: ۲۰ تست `AttendanceReportPostgresIntegrationTest`، ۱۳ تست `JaasAttendanceEndToEndAcceptanceTest` و ۷ تست `JaasWebhookPostgresTransactionTest`. `SessionServiceTest.readingInsideTheWindowStartsTheSession` حفظ شد و قبول است.
- فرانت‌اند: `npm test` با ۳۹ فایل و ۳۰۲ تست قبول شد و `npm run type-check` بدون خطا بود. تست‌های هدفمند `AppointmentDetailPage.test.tsx` (۴۱ تست)، `JaasMeeting.test.tsx` (۴ تست) و `appointmentService.test.ts` (۵ تست) نیز ۳ فایل و ۵۰ تست قبول شدند.
- تست‌های وابسته به PostgreSQL بدون `HAMYAR_PG_TEST_URL` اجرا نشدند و قبول‌شده محسوب نمی‌شوند؛ رفتار `Flyway`/پایگاه‌داده نیز تأیید نشد.
- اتصال زنده به `JaaS`، تحویل واقعی وب‌هوک و تست مرورگر دو کاربره انجام نشد.
- اعتبارسنج کامل `OpenAPI 3.1` در دسترس نبود؛ تأیید OpenAPI با تجزیهٔ `YAML`، بررسی‌های هدفمند و بررسی ارجاع‌های داخلی انجام شد.
- مهاجرت `V43__jaas_doctor_call_start.sql` خارج از محدودهٔ Phase 1 است، ردیابی نمی‌شود و اعمال یا تغییر داده نشده است.

---

## تغییرات نسبت به نسخه قبلی

- **نسخه اولیه:** این سند جدید است و پیش‌تر در ریشهٔ پروژه وجود نداشت.
- زیرساخت تست موجود (۱۳۴ فایل تست، `Testcontainers` 1.21.4، تست‌های `PostgreSQL` وابسته به `HAMYAR_PG_TEST_URL`، برش `MockMvc`، `TestJaasKeys` و ۱۵ تست ماژول `video`) از روی کد تأیید و ثبت شد.
- سه سطح تست واحد، یکپارچه‌سازی و سرتاسری تعریف شد.
- هر ۱۷ سناریوی `PRD` با وضعیت تست فعلی (موجود، جزئی، باید نوشته شود) و نام تست‌های موجود/آینده فهرست شد.
- الزامات رگرسیون برای نوبت، پرداخت، احراز هویت، اعلان و قرارداد عمومی ثبت شد.
- معیارهای پذیرش چهار فاز بر پایهٔ الزامات `PRD` نوشته شد.
- روش‌های شبیه‌سازی خرابی و شکاف‌های کد اثرگذار بر تست فهرست شد.
- تصریح شد که تست‌ها در این مرحله اجرا نشدند و نتیجهٔ سبز بودن آن‌ها تأیید نشده است.
