# راهبرد تست سامانهٔ ویدیویی چندارائه‌دهنده‌ای (Testing Strategy)

> **راهنمای جهت‌دهی:** همهٔ توضیحات این سند فارسی و راست‌به‌چپ است و نام کلاس‌های تست، بسته‌ها، ابزارها، `endpoint`ها و مقادیر فنی داخل بک‌تیک قرار گرفته‌اند. جدول‌ها با سرستون فارسی نوشته شده‌اند و مقادیر فنی در ستون‌ها داخل بک‌تیک‌اند. هر ادعای مربوط به «تست موجود» از بازبینی مستقیم فایل‌های `backend/src/test/java` گرفته شده است.

> **وضعیت اجرا:** در بازبینی اولیه فقط مستندات نوشته شده بود و تست‌ها **اجرا نشده بودند**. عبارت «موجود» در این سند یعنی فایل تست و متدهای آن در مخزن وجود دارند. نتایج اجرای تأییدشدهٔ Phase 1 (Stages 1–7A) و Phase 1 Final Verification در بخش ۸.۱ و شواهد تاریخی Phase 2 در بخش ۹ آمده است.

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
| شمارش کل تست‌ها | **۱۴۱ فایل `*Test*.java`** در `main` و `feature/multi-provider-phase-1-2` (هر دو روی `f94ff07`)؛ ۱۳۴ فایل در خط پایهٔ پیش از Phase 2 (`c1d9ad6`) و ۷ فایل تست Phase 2 افزوده شده‌اند | `git ls-files '*Test*.java'` |
| تست‌های ماژول `video` | **۱۷ فایل** در `main` و `feature/multi-provider-phase-1-2` (شامل `GoogleMeetUrlValidatorTest` و `FallbackLinkPropertiesTest` از Phase 2)؛ ۱۵ فایل در خط پایهٔ پیش از Phase 2 | بخش ۱.۱ و ۹ |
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

تست‌های Phase 2 لینک جایگزین مشترک (بک‌اند و فرانت‌اند) در بخش ۹ آمده‌اند.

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
| ۴ | هر دو ارائه‌دهندهٔ اصلی در دسترس نیستند | واحد + سرتاسری | **جزئی** | لینک جایگزین مشترک Phase 2 به‌صورت دستی توسط پزشک ثبت می‌شود و هر دو طرف تا انقضا آن را دریافت می‌کنند؛ تست‌های آن در بخش ۹ فهرست شده‌اند. انتخاب خودکار `FALLBACK_LINK`، `fallback_reason` و انتقال خودکار در Phase 4 هنوز وجود ندارد و تست آن باید نوشته شود. |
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
| ۱۵ | لینک جایگزین منقضی‌شده | واحد + سرتاسری | **جزئی** | انقضای لینک جایگزین دستی Phase 2 و رد آن پس از انقضا در `FallbackLinkServiceTest` و تایمر انقضای `FallbackLinkSection` تست شده است؛ تست مستقیم فرانت‌اند برای پاسخ منقضی‌شدهٔ `GET` بک‌اند وجود ندارد. انقضای لینک در انتخاب خودکار ارائه‌دهنده و `failover` هنوز پیاده و تست نشده است. |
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
| ویدیوی فعلی | همهٔ تست‌های `video` (۱۷ فایل فعلی؛ ۱۵ فایل در خط پایهٔ پیش از Phase 2)، `SessionControllerTest`، `JaasWebhookControllerTest`، `AttendanceReportControllerTest`، `SessionServiceTest`، `AttendanceReportServiceTest` | قرارداد فعلی `JaaS`: توکن، امضای وب‌هوک، اتاق، گزارش حضور و کدهای خطا |
| لینک جایگزین مشترک Phase 2 | `FallbackLinkServiceTest`، `FallbackLinkControllerTest`، `GoogleMeetUrlValidatorTest`، `FallbackLinkPropertiesTest`، `VirtualSessionFallbackLink*Test`، `FallbackLinkSection.test.tsx` و تست‌های fallback در `AppointmentDetailPage.test.tsx` و `appointmentService.test.ts` | قرارداد `GET`/`PUT` لینک جایگزین، اعتبارسنجی، انقضا، قفل، `idempotent` بودن و استقلال از `JaaS` (بخش ۹) |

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
| **فاز ۲ — لینک جایگزین مشترک** | ۱) پزشک همان نوبت لینک Google Meet را دستی و با قالب HTTPS معتبر و حداکثر ۵۰۰ کاراکتر ثبت کند. ۲) پزشک و بیمار همان نوبت دقیقاً همان `URL` و انقضای ذخیره‌شده را تا پیش از انقضا دریافت کنند؛ پس از پایان نوبت تا انقضا هم مجاز است و پس از انقضا برگردانده نشود. ۳) فقط دو طرف نوبت به لینک دسترسی داشته باشند؛ `PUT` فقط پزشک باشد، نشست مجازی جاافتاده خودکار ساخته نشود و غریبه `404 RES-001` بگیرد. ۴) ثبت و جایگزینی فقط پیش از `appointment.endAt` مجاز باشد؛ `URL` یکسان `idempotent`، `URL` متفاوت معتبر `409 BIZ-004`، و لینک منقضی تا پیش از پایان قابل جایگزینی باشد. ۵) جریان مستقل از `JaaS` کار کند و رفتار موجود `JaaS` و `PUT /appointments/{id}/session/link` و تست‌های رگرسیون حفظ شود. |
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
| مهاجرت‌های `Flyway` به‌صورت پیش‌فرض در تست خاموش‌اند (`src/test/resources/application.properties`) | خطای SQL مهاجرت `V45` در تست‌های `H2` دیده نمی‌شود؛ تست گیت‌شدهٔ `VirtualSessionFallbackLinkPostgresIntegrationTest` وجود دارد و `V45` در `Stage 2.2.1` تاریخی روی PostgreSQL 16 اجرا شد | در `CI` و پیش از پذیرش فازها `HAMYAR_PG_TEST_URL` فراهم شود و برای مهاجرت‌های بعدی هم تست مهاجرت روی `PostgreSQL` با `spring.flyway.enabled=true` و `ddl-auto=validate` وجود داشته باشد |
| `EntityModelTest` دقیقاً ۴۴ کلاس `@Entity` را تأیید می‌کند | افزودن موجودیت جدید تست را می‌شکند | اگر فیلدهای جدید روی `VirtualSession` اضافه شوند و موجودیتی اضافه نشود، تست به‌روزرسانی لازم ندارد؛ در غیر این صورت عدد تست و سند باید هم‌زمان اصلاح شوند |
| `EndpointRouteCoverageTest` مسیرهای مستندشده را مقایسه می‌کند | افزودن `endpoint`های جدید نیاز به به‌روزرسانی فهرست `CONTROLLERS` و سند مسیرها دارد؛ `FallbackLinkController` و دو مسیر `GET`/`PUT /appointments/{id}/session/fallback-link` در `Stage 2.7.1` به این تست اضافه شدند | هر `endpoint` جدید در همان تغییر در سند مسیرهای `API` و تست پوشش مسیر ثبت شود؛ شکاف پوشش مسیرهای لینک جایگزین در `Stage 2.7.1` بسته شد |
| فایل `PRD` در `backend/docs/PRD.md` اکنون در Git ردیابی می‌شود | مبنای الزامات در clone تازه در دسترس است | ارجاع‌ها به `PRD` ردیابی‌شده به‌روزرسانی شدند |
| هیچ تستی برای انتخاب ارائه‌دهنده، `failover` یا `reconnect` وجود ندارد | پوشش فعلی برای لینک جایگزین دستی Phase 2 در بخش ۹ آمده است؛ انتخاب خودکار و `failover` هنوز تست ندارند | نوشتن تست‌های جدول بخش ۳ همراه با هر فاز و افزودن آن‌ها به رگرسیون |

---

## ۸. اجرای تست‌ها (دستورهای موجود)

دستورهای زیر بر اساس ساختار `Maven` مخزن است. آن‌ها در بازبینی اولیه اجرا نشدند؛ نتایج اجرای Phase 1 (Stages 1–7A) و Phase 1 Final Verification در بخش ۸.۱ و شواهد تاریخی Phase 2 در بخش ۹ آمده است:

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

## ۹. پوشش تست Phase 2 — لینک جایگزین مشترک

این بخش فقط Phase 2 (لینک جایگزین مشترک Google Meet با ثبت دستی پزشک) را مستند می‌کند. Phase 3 (`Self-hosted Jitsi`) و Phase 4 (انتخاب ارائه‌دهنده و `failover`) در این بخش ادعا نمی‌شوند.

### ۹.۱. گروه‌های تست و آنچه تأیید می‌کنند

| گروه | فایل | تعداد | چه چیزی را تأیید می‌کند |
|---|---|---|---|
| اعتبارسنجی URL | `video/service/GoogleMeetUrlValidatorTest` | ۱۰ `@Test` | پذیرش `https://meet.google.com/abc-defg-hij` و مقایسهٔ نام میزبان بدون حساسیت به بزرگی و کوچکی حروف؛ رد طرح غیر `https`، میزبان اشتباه یا زیردامنه یا پسوند فریبنده یا نقطهٔ پایانی، `user-info`، پورت، `query`، `fragment`، مسیر اضافه یا کدگذاری‌شده یا بدشکل، ورودی تهی یا دارای فاصله یا کاراکتر کنترلی یا غیر `ASCII`، و URL بلندتر از ۵۰۰ کاراکتر؛ خطا `422 VAL-010` روی فیلد `url` است و URL ورودی را بازتاب نمی‌دهد |
| منطق سرویس | `service/FallbackLinkServiceTest` | ۳۸ `@Test` | یکسان بودن لینک و انقضا برای پزشک و بیمار؛ رد غریبه و نوبت ناشناس با `404`؛ رد نوبت حضوری با `422 BIZ-010`؛ رد وضعیت‌های لغوشده، در انتظار پرداخت و منقضی؛ بازیابی مجاز در وضعیت `COMPLETED` و پس از `endAt` تا پیش از انقضا؛ مرز انقضا؛ محاسبهٔ انقضا با حاشیهٔ پیش‌فرض ۱۰ دقیقه و حاشیهٔ سفارشی؛ پذیرش `PENDING`/`CONFIRMED`؛ ثبت فقط پیش از `endAt` و رد در و پس از آن؛ `idempotent` بودن URL یکسان؛ `409 BIZ-004` برای URL متفاوت معتبر؛ جایگزینی لینک منقضی تا پیش از `endAt`؛ رد URL نامعتبر بدون بازتاب آن؛ خطای ایمن جفت ناسازگار؛ و نبود وابستگی به `JaaS` |
| قرارداد HTTP | `controller/FallbackLinkControllerTest` | ۱۲ `@Test` | قرارداد `GET` و `PUT` با `MockMvc` و زنجیرهٔ امنیتی واقعی و سرویس mock؛ دریافت پزشک و بیمار؛ `401 AUTH-002` بدون ورود؛ `403 AUTH-011` برای `PUT` بیمار؛ `404 RES-001` برای غریبه یا نشست جاافتاده؛ `409 BIZ-004` برای تعارض؛ `422 VAL-010` برای URL نامعتبر یا بدنهٔ بدون URL؛ `422 BIZ-010` برای نوبت حضوری یا لینک منقضی؛ و سربرگ‌های `Cache-Control: no-store` و `Pragma: no-cache` روی پاسخ‌های `200` (این تست سربرگ پاسخ‌های خطا را بررسی نمی‌کند) |
| پایداری H2 | `repository/VirtualSessionFallbackLinkPersistenceTest` | ۷ `@Test` | ذخیره و بازخوانی هر دو فیلد روی `H2`؛ حفظ `null` برای نشست بدون لینک؛ ذخیرهٔ URL ۵۰۰ کاراکتری بدون برش؛ `@DynamicUpdate`؛ به‌روزرسانی قدیمی چرخهٔ عمر فیلدهای fallback را پاک نمی‌کند و به‌روزرسانی fallback ستون‌های چرخهٔ عمر را پاک نمی‌کند؛ حفظ فیلدهای موجود نشست. محدودیت‌های `CHECK` مهاجرت `V45` روی `H2` مدل نشده‌اند |
| یکپارچه‌سازی PostgreSQL | `service/VirtualSessionFallbackLinkPostgresIntegrationTest` | ۶ `@Test` (گیت‌شده با `HAMYAR_PG_TEST_URL`) | ساخت پوشهٔ موقت مهاجرت بدون `V43`، اجرای `V1` تا `V44` و سپس `V45` و اعتبارسنجی طرح با `ddl-auto=validate`؛ حفظ ردیف قدیمی و نوع ستون‌های `fallback_link_url` و `fallback_link_expires_at`؛ وجود و اجرای محدودیت‌های `CHECK` جفت‌بودن و شکل URL؛ ذخیره و بازخوانی JPA؛ ارسال هم‌زمان دو URL متفاوت با یک برنده و یک `409 BIZ-004`؛ ارسال هم‌زمان URL یکسان به‌صورت `idempotent`. بدون این متغیر محیطی کلاس skip می‌شود |
| قرارداد موجودیت | `appointment/domain/VirtualSessionFallbackLinkTest` | ۴ `@Test` | `null` بودن اولیهٔ فیلدها؛ نگاشت فیلدها به ستون‌های `fallback_link_url` با طول ۵۰۰ و `fallback_link_expires_at` از نوع `Instant`؛ ذخیرهٔ مقدار با setter |
| پیکربندی | `video/config/FallbackLinkPropertiesTest` | ۵ `@Test` | حاشیهٔ پیش‌فرض ۱۰ دقیقه؛ بازنویسی با مقدار صریح؛ قالب‌های مثبت؛ رد صفر و منفی هم در setter و هم در binding؛ ثبت bean توسط `FallbackLinkConfig` و شکست راه‌اندازی با مقدار منفی |
| سرویس فرانت‌اند | `frontend/src/services/appointmentService.test.ts` | تاریخاً ۱۱ تست در کل فایل؛ ۵ مورد مربوط به fallback | `GET /appointments/{id}/session/fallback-link` با شناسهٔ آرگومان؛ `PUT` با متد و بدنهٔ دقیق `{ url }`؛ حذف کلیدهای اضافی بدنه؛ انتشار بدون تغییر خطای سرویس در هر دو مسیر |
| کامپوننت فرانت‌اند | `frontend/src/features/appointments/FallbackLinkSection.test.tsx` | تاریخاً ۶۷ تست | بارگذاری و نمایش نتیجهٔ `GET`؛ تشخیص `404` بدون لینک از `404` دیگر؛ خطای شبکه و تلاش مجدد؛ فرم و ثبت پزشک؛ اعتبارسنجی سمت کلاینت برای مقدار تهی، غیر `https` و دامنهٔ غیر Google Meet؛ نبود فرم جایگزینی تا وقتی لینک معتبر است؛ فقط‌خواندنی بودن نوبت `COMPLETED`؛ کنترل مهلت `endAt` (پنهان شدن فرم در مرز، پاسخ دیرهنگام تایمر، `endAt` نامعتبر، تایمر طولانی)؛ جلوگیری از ثبت تکراری؛ فقط‌خواندنی بودن بیمار و پیام نبود لینک بدون فرم؛ تایمر انقضا و مرز دقیق، غیرفعال شدن کپی و باز کردن و عدم تمدید؛ مدیریت `409` و بارگذاری مجدد پس از تعارض و شکست آن؛ نمایش `422 VAL-010` و `422 BIZ-010`؛ نادیده گرفتن پاسخ‌های قدیمی و جداسازی وضعیت نوبت‌ها؛ کپی و باز کردن ایمن لینک خارجی؛ حساسیت نام میزبان؛ غیرفعال بودن لینک منقضی؛ پاک‌سازی تایمرها |
| یکپارچه‌سازی صفحه | `frontend/src/features/appointments/AppointmentDetailPage.test.tsx` | تاریخاً ۷۲ تست در کل فایل | یکپارچه‌سازی لینک جایگزین برای پزشک و بیمار: عدم نمایش بخش برای نوبت حضوری یا کاربر `ADMIN` یا بیمار در نوبت حضوری؛ نمایش، کپی و باز کردن لینک برای بیمار بدون فرم؛ پیام نبود لینک بدون فرم و بدون درخواست `PUT`؛ خواندن لینک ذخیره‌شده در `COMPLETED`؛ ثبت لینک توسط پزشک؛ نمایش لینک ذخیره‌شده در `COMPLETED`؛ نمایش هم‌زمان لینک جایگزین و نشست معتبر `JaaS`؛ سالم ماندن `JaaS` هنگام نبود لینک جایگزین یا خطای آن؛ نمایش بخش لینک جایگزین هنگام خطای نشست `JaaS`؛ حفظ وضعیت نوبت هنگام خطای لینک جایگزین یا خطای ثبت |
| رگرسیون `JaaS` موجود | `ir.ArkByte.hamyar.video.Jaas*Test`، `JaasWebhookControllerTest`، `SessionServiceTest`، `SessionControllerTest` | ۲۱۷ تست اجراشده در Stage 2.2.1 (۲۰ تست PostgreSQL-gated ردشده) | کدهای موجود `JaaS` (توکن، امضای وب‌هوک، اتاق، گزارش حضور، قرارداد `SessionService`/`SessionController` شامل `GET /session` و `PUT /session/link`) دست‌نخورده می‌مانند؛ در `Stage 2.2.1` این اجرا ۰ شکست و ۰ خطا داشت، `SessionServiceTest` با ۲۳ تست و `SessionControllerTest` با ۱۳ تست قبول شدند. `FallbackLinkServiceTest#noJaasDependency` نبود وابستگی `JaaS` در سرویس لینک جایگزین را بررسی می‌کند |

یادداشت شمارش بک‌اند: بازبینی مستقیم فایل‌های فعلی ۷ فایل با ۸۲ متد `@Test` می‌دهد: ۷۶ تست غیر PostgreSQL و ۶ تست PostgreSQL-gated. این شمارش با اجرای تاریخی گزارش `Stage 2.2.1` (۷۶ تست H2 و ۶ تست PostgreSQL) هم‌خوان است. عدد «۸۴ متد `@Test` و ۸ تست PostgreSQL» که در برخی مستندات پیشین آمده با فایل‌های فعلی و گزارش اجرا هم‌خوان نیست.

### ۹.۲. ماتریس سناریوهای رفتاری Phase 2

راهنمای وضعیت:

- **پیاده‌سازی‌شده و تست‌شده:** سناریو در کد پیاده شده و تست موجودی آن را مستقیماً بررسی می‌کند. نتیجهٔ سبز این تست‌ها فقط از شواهد تاریخی بخش ۹.۳ می‌آید.
- **پیاده‌سازی‌شده، بدون تست مستقیم اختصاصی:** کد رفتار را دارد، اما تست مستقیمی برای آن بخش وجود ندارد.
- **تأیید نشده:** پیاده‌سازی یا تأیید زمان اجرای آن در شواهد Phase 2 وجود ندارد.

| سناریو | وضعیت | تست یا توضیح |
|---|---|---|
| فقط URL `HTTPS` با نام میزبان دقیق `meet.google.com` پذیرفته شود | **پیاده‌سازی‌شده و تست‌شده** | `GoogleMeetUrlValidatorTest`؛ `FallbackLinkServiceTest#submittedUrlStoredUnchanged`؛ اعتبارسنجی سمت کلاینت در `FallbackLinkSection.test.tsx` |
| قالب‌های نامعتبر URL رد شوند | **پیاده‌سازی‌شده و تست‌شده** | `GoogleMeetUrlValidatorTest`؛ `FallbackLinkServiceTest#invalidUrlRejectedWithoutEcho`؛ `FallbackLinkControllerTest#putWithInvalidUrl`؛ تست‌های ورودی نامعتبر در `FallbackLinkSection.test.tsx` |
| محدودیت طول URL اعمال شود | **پیاده‌سازی‌شده و تست‌شده** | `GoogleMeetUrlValidatorTest#tooLongRejected`؛ `VirtualSessionFallbackLinkPersistenceTest#maximumLengthUrlIsStored`؛ `@Size(max = 500)` روی DTO؛ تأیید `VARCHAR(500)` در PostgreSQL و رد URL ۵۰۱ کاراکتری در شواهد SQL تاریخی `Stage 2.2.1` |
| ثبت فقط توسط پزشک | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkControllerTest#putWithDoctorToken`، `#putWithPatientToken` و `#putWithoutAuthentication`؛ `@PreAuthorize("hasRole('DOCTOR')")` |
| کنترل مالکیت نوبت | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#foreignAppointmentSubmissionIsNotFound` و `#unrelatedUserAndUnknownAppointmentAreNotFound`؛ نگاشت `404 RES-001` در `FallbackLinkControllerTest` |
| محدودیت دسترسی پزشک و بیمار | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#doctorAndPatientReceiveTheSameLink` و `#unrelatedUserAndUnknownAppointmentAreNotFound`؛ `FallbackLinkControllerTest` برای `GET` پزشک و بیمار؛ تست‌های نقش در `AppointmentDetailPage.test.tsx` |
| رفتار نبود نشست مجازی | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#missingSessionIsNotFound` و `#missingSessionSubmissionRejectedWithoutCreation` (ساخت خودکار نشست بررسی می‌شود که رخ نمی‌دهد)؛ `FallbackLinkControllerTest#putMissingSession` |
| رفتار نبود لینک جایگزین | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#missingFallbackFieldsAreNotFound`؛ `FallbackLinkControllerTest#getWithUnrelatedUser`؛ `FallbackLinkSection.test.tsx` برای پیام نبود لینک و تفکیک `404`؛ `AppointmentDetailPage.test.tsx` برای بیمار بدون فرم و بدون `PUT` |
| محدودیت‌های چرخهٔ عمر نوبت | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest` برای رد لغوشده، در انتظار پرداخت، منقضی، `COMPLETED` و حضوری؛ `#pendingAndConfirmedSubmissionsAllowed`؛ `#completedAppointmentSubmissionRejected` و `#cancelledAppointmentSubmissionRejected` |
| بازیابی نوبت `COMPLETED` تا وقتی لینک معتبر است | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#completedAppointmentRetrievalAllowedBeforeExpiry`؛ `FallbackLinkSection.test.tsx` و `AppointmentDetailPage.test.tsx` برای حالت فقط‌خواندنی `COMPLETED` |
| بازیابی پس از پایان نوبت تا پیش از انقضا | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#retrievalAfterEndAtAllowedBeforeExpiry`؛ در فرانت‌اند تایمر انقضا و مهلت پایان در `FallbackLinkSection.test.tsx` |
| رد پس از انقضا | **پیاده‌سازی‌شده و تست‌شده در بک‌اند؛ بخش فرانت‌اند بدون تست مستقیم اختصاصی** | بک‌اند: `FallbackLinkServiceTest#expiryBoundary` و `#retrievalAfterEndAtAtOrAfterExpiryRejected`؛ فرانت‌اند: تایمر انقضا در `FallbackLinkSection.test.tsx` تست شده، اما پاسخ منقضی‌شدهٔ `GET` از بک‌اند تست مستقیم اختصاصی ندارد |
| ثبت و جایگزینی فقط پیش از `appointment.endAt` | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#initialSubmissionJustBeforeEndAtAccepted`، `#initialSubmissionAtEndAtRejected`، `#initialSubmissionAfterEndAtRejected`، `#expiredLinkReplacementJustBeforeEndAtAllowed`، `#expiredLinkReplacementAtEndAtRejected`، `#expiredLinkReplacementAfterEndAtRejected`؛ تست‌های مهلت `endAt` در `FallbackLinkSection.test.tsx` |
| ثبت دوبارهٔ URL یکسان `idempotent` باشد | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#sameUrlResubmissionIsIdempotent` و `#sameUrlResubmissionJustBeforeDeadlineIdempotent`؛ `VirtualSessionFallbackLinkPostgresIntegrationTest#concurrentIdenticalSubmissionsAreIdempotent` |
| URL معتبر متفاوت نتواند لینک معتبر موجود را جایگزین کند | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#differentUnexpiredUrlRejected` و `#differentUnexpiredUrlJustBeforeDeadlineRejected`؛ `FallbackLinkControllerTest#putConflict`؛ `VirtualSessionFallbackLinkPostgresIntegrationTest#concurrentDifferentSubmissionsFirstWriteWins`؛ مدیریت `409` و بارگذاری مجدد در `FallbackLinkSection.test.tsx` |
| جایگزینی لینک منقضی پیش از پایان نوبت | **پیاده‌سازی‌شده و تست‌شده** | `FallbackLinkServiceTest#expiredUrlCanBeReplacedWithRecalculatedExpiry`، `#expiredAtBoundaryCanBeReplaced` و `#expiredLinkReplacementJustBeforeEndAtAllowed`؛ تست «lets the doctor submit again only after an expired link, before the end time» در `FallbackLinkSection.test.tsx` |
| ثبت و پایداری هم‌زمان و قفل ردیف | **پیاده‌سازی‌شده و تست‌شده در تست گیت‌شدهٔ PostgreSQL** | `VirtualSessionFallbackLinkPostgresIntegrationTest` دو تست هم‌زمانی دارد؛ در `Stage 2.2.1` تاریخی روی PostgreSQL 16 قبول شد و ترتیب قفل نوبت سپس نشست و رفتار `FOR NO KEY UPDATE` در گزارش ثبت شد. تست‌های H2 پایداری `@DynamicUpdate` را می‌سنجند. بدون `HAMYAR_PG_TEST_URL` این کلاس skip می‌شود و در `Stage 2.5.3` اجرا نشد |
| رفتار نشست `JaaS` بدون تغییر بماند | **پیاده‌سازی‌شده و تست‌شده در شواهد تاریخی `Stage 2.2.1` و `Stage 2.3.5`** | اجرای رگرسیون `JaaS` در `Stage 2.2.1`: ۲۱۷ تست اجرا، ۰ شکست/خطا، ۲۰ تست PostgreSQL-gated ردشده؛ `SessionServiceTest` ۲۳ و `SessionControllerTest` ۱۳ قبول؛ `FallbackLinkServiceTest#noJaasDependency`؛ تست‌های صفحه برای هم‌زیستی `JaaS` و لینک جایگزین در `Stage 2.3.5`. در `Stage 2.5.3` اجرا مجدد نشد |

### ۹.۳. شواهد اجرای تاریخی Phase 2

**این نتایج تاریخی‌اند و در `Stage 2.5.3` هیچ تستی اجرا نشد.** فایل گزارش مستقل Phase 2 در مخزن وجود ندارد؛ شواهد از گزارش‌های پذیرفته‌شدهٔ گفتگو و ثبت `Progress.md` آمده است.

**نتایج اجرای واقعی `Stage 2.7.1` (نه تاریخی و نه اجرای مجدد در این مرحله):**

- تست متمرکز `./mvnw -Dtest=EndpointRouteCoverageTest test` قبول شد: ۱ تست، ۰ شکست، ۰ خطا، ۰ ردشده.
- مجموعهٔ کامل بک‌اند روی H2 با `./mvnw test` و `HAMYAR_PG_TEST_URL` تنظیم‌نشده: ۱۲۵۹ تست اجرا، ۰ شکست، ۰ خطا، ۱۳۶ تست ردشده.
- شش تست `VirtualSessionFallbackLinkPostgresIntegrationTest` در `Stage 2.7.1` اجرا نشدند، چون `HAMYAR_PG_TEST_URL` تنظیم نشده بود؛ این شش تست بخشی از ۱۳۶ تست ردشدهٔ PostgreSQL-gated هستند.

**شواهد تاریخی `Stage 2.8.4` (نه اجرای مجدد در این مرحله):**

- یک کانتینر دورریختنی و جداگانهٔ PostgreSQL `16.16` فقط روی `127.0.0.1` ایجاد شد و `HAMYAR_PG_TEST_URL` به همان پایگاه‌داده اشاره کرد.
- مهاجرت‌های `V1` تا `V42`، `V44` و `V45` اعمال شدند؛ `V43` عمداً حذف شد و `V45` بدون `V43` با موفقیت اعمال شد.
- اعتبارسنجی طرح Hibernate با `ddl-auto=validate` قبول شد. بازبینی مستقل طرح، `fallback_link_url VARCHAR(500) NULL`، `fallback_link_expires_at TIMESTAMPTZ NULL`، محدودیت جفت‌بودن `ck_vsessions_fallback_link_pair` و محدودیت شکل نشانی `ck_vsessions_fallback_link_url` را تأیید کرد.
- `VirtualSessionFallbackLinkPostgresIntegrationTest`: ۶ تست، ۰ شکست، ۰ خطا، ۰ ردشده.
- کانتینر و حجم ناشناس آن پس از تأیید حذف شدند؛ هیچ کد، تست، مهاجرت یا وضعیت Git در `Stage 2.8.4` تغییر نکرد. این نتایج شواهد تاریخی‌اند و پایگاه‌داده در حال اجرا نیست.

**بک‌اند (گزارش تاریخی `Stage 2.2.1`):**

- محیط PostgreSQL: کانتینر موقت و دورریختنی `postgres:16-alpine` با نام `hamyar-stage221-pg` فقط روی `127.0.0.1:55432` و پایگاه‌دادهٔ `hamyar_stage221_test`؛ پایگاه‌داده پیش از اجرا خالی بود و پس از پایان مرحله کانتینر و حجم حذف شدند. پایگاه‌دادهٔ برنامه و `.env` استفاده نشدند.
- مهاجرت `V45`: پوشهٔ موقت مهاجرت بدون `V43` ساخته شد؛ همهٔ ۴۴ فایل `V1` تا `V42` و سپس `V44` و `V45` با موفقیت اعمال شدند و `V43` اعمال نشد. ستون‌های `fallback_link_url` (`VARCHAR(500)`) و `fallback_link_expires_at` (`TIMESTAMPTZ`) و محدودیت‌های `ck_vsessions_fallback_link_pair` و `ck_vsessions_fallback_link_url` با SQL واقعی تأیید شدند؛ جفت `NULL` مجاز، جفت ناقص و URL غیر `https` یا دارای فاصله یا خالی یا ۵۰۱ کاراکتری رد شد و جفت معتبر ۵۰۰ کاراکتری ذخیره شد.
- تست‌های PostgreSQL: `VirtualSessionFallbackLinkPostgresIntegrationTest` با `HAMYAR_PG_TEST_URL` اجرا شد: ۶ تست، ۰ شکست، ۰ خطا، ۰ ردشده؛ شامل اعمال `V45` بدون `V43` و `ddl-auto=validate`، ستون‌ها و محدودیت‌ها، پایداری JPA و دو تست هم‌زمانی. لاگ Hibernate چهار عبارت قفل روی جدول نوبت و چهار عبارت روی جدول نشست مجازی داشت (`... for no key update of ...`) که ترتیب قفل نوبت سپس نشست را نشان می‌دهد.
- تست‌های H2 متمرکز Phase 2: ۷۶ تست، ۰ شکست، ۰ ردشده در شش کلاس: `VirtualSessionFallbackLinkTest` (۴)، `FallbackLinkControllerTest` (۱۲)، `VirtualSessionFallbackLinkPersistenceTest` (۷)، `FallbackLinkServiceTest` (۳۸)، `FallbackLinkPropertiesTest` (۵) و `GoogleMeetUrlValidatorTest` (۱۰).
- رگرسیون `JaaS` و جلسه در `Stage 2.2.1`: `ir.ArkByte.hamyar.video.Jaas*Test`، `JaasWebhookControllerTest`، `SessionServiceTest` و `SessionControllerTest`: ۲۱۷ تست اجرا، ۰ شکست، ۰ خطا، ۲۰ تست ردشده (۱۳ تست `JaasAttendanceEndToEndAcceptanceTest` و ۷ تست `JaasWebhookPostgresTransactionTest`، هر دو گیت‌شده با `HAMYAR_PG_TEST_URL`). `SessionServiceTest` ۲۳ تست و `SessionControllerTest` ۱۳ تست همه قبول شدند.
- مجموعهٔ کامل بک‌اند روی H2 در `Stage 2.2.1`: ۱۲۵۹ تست اجرا، ۰ شکست، ۰ خطا و ۱۳۶ تست ردشده از ۱۸ کلاس گیت‌شده با `HAMYAR_PG_TEST_URL`؛ از جمله ۶ تست ردشدهٔ `VirtualSessionFallbackLinkPostgresIntegrationTest`. تنها کلاس PostgreSQL اجراشده در آن مرحله `VirtualSessionFallbackLinkPostgresIntegrationTest` بود؛ ۱۷ کلاس PostgreSQL-gated دیگر skip شدند.
- این ۶ تست هم‌زمانی فقط دو نخ در یک JVM روی یک پایگاه‌داده هستند و تست بار چندگرهی نیستند.

**فرانت‌اند (گزارش تاریخی `Stage 2.3.5`):**

- تست‌های متمرکز: `appointmentService.test.ts` ۱۱ تست قبول؛ `FallbackLinkSection.test.tsx` ۶۷ تست قبول؛ `AppointmentDetailPage.test.tsx` ۷۲ تست قبول.
- مجموعهٔ کامل: ۴۰ فایل تست و ۴۰۶ تست قبول، ۰ شکست و ۰ ردشده.
- بررسی `TypeScript` (`npx tsc --noEmit`) بدون خطا و ساخت تولید (`npm run build`) قبول شد؛ تنها هشدار موجود اندازهٔ بستهٔ `index-DwbA-d2B.js` حدود ۸۳۵٫۳۴ kB بود.
- تست‌های رگرسیون اضافی برای شمارش معکوس پرداخت، نشست `JaaS` و مسیریابی برنامه در همان اجرا قبول شدند.
- در `Stage 2.3.5` هیچ تست بک‌اندی اجرا نشد. این تست‌ها در `Stage 2.4`، مراحل `Stage 2.5.x` پیشین و `Stage 2.5.3` نیز اجرا نشدند.

### ۹.۴. محدودیت‌های شناخته‌شدهٔ Phase 2

- تست سرتاسری مرورگری واقعی با دو کاربر انجام نشد.
- یکپارچه‌سازی زنده با Google Meet تأیید نشد؛ بک‌اند فقط URL را اعتبارسنجی و ذخیره می‌کند و تماسی با API گوگل ندارد.
- تأیید زندهٔ `JaaS` به‌عنوان بخشی از Phase 2 انجام نشد؛ رگرسیون `JaaS` در `Stage 2.2.1` روی H2 و با mock بود و کلاس‌های PostgreSQL-gated آن skip شدند.
- تست‌های بک‌اند در `Stage 2.3.5` و همچنین در `Stage 2.4`، `Stage 2.5.0`، `Stage 2.5.1`، `Stage 2.5.2`، `Stage 2.5.3` و `Stage 2.8.2-A` اجرا نشدند؛ نتایج بک‌اند تا `Stage 2.5.x` فقط شواهد تاریخی `Stage 2.2.1` هستند. در `Stage 2.7.1` بک‌اند دوباره اجرا شد: تست متمرکز route coverage و مجموعهٔ کامل H2 قبول شدند و ۱۳۶ تست PostgreSQL-gated از جمله شش تست لینک جایگزین skip شدند. در `Stage 2.8.4` شش تست PostgreSQL-gated لینک جایگزین روی یک کانتینر دورریختنی PostgreSQL 16.16 اجرا شدند و ۶ تست با ۰ شکست قبول شد.
- شکاف‌های باقی‌ماندهٔ Phase 1 جدا و بدون تغییر باقی می‌مانند (بخش ۸.۱): تأیید زندهٔ `JaaS`، تحویل واقعی وب‌هوک، تست مرورگری دو کاربره، اجرا نشدن تست‌های PostgreSQL-gated Phase 1 و در دسترس نبودن اعتبارسنج کامل `OpenAPI 3.1`؛ `V43` همچنان ردیابی‌نشده و اعمال‌نشده است.
- رفتار سربرگ‌های کش Spring Security در سند `OpenAPI` اصلاح‌شدهٔ `Stage 2.5.2` فقط شواهد تحلیل ایستا (کد کنترلر، `SecurityConfig` و رفتار پیش‌فرض Spring Security 7) دارد و تأیید زمان اجرا نشده است؛ تست‌های کنترلر سربرگ‌های `Cache-Control: no-store` و `Pragma: no-cache` را فقط روی پاسخ‌های `200` بررسی می‌کنند.
- تست مستقیم فرانت‌اند برای پاسخ منقضی‌شدهٔ `GET` بک‌اند وجود ندارد؛ مدیریت انقضا در فرانت‌اند بر تایمر `expiresAt` تکیه دارد.
- ادعای ترتیب DOM در سطح صفحه وجود ندارد و تست مسیر نقش `ELDERLY` وجود ندارد.
- محدودیت‌های `CHECK` مهاجرت `V45` فقط روی PostgreSQL اعمال می‌شوند و روی `H2` مدل نشده‌اند؛ تست PostgreSQL به `HAMYAR_PG_TEST_URL` و پایگاه‌دادهٔ موقت PostgreSQL 16 نیاز دارد و بدون آن skip می‌شود.
- `EndpointRouteCoverageTest` اکنون `FallbackLinkController` و دو مسیر `GET`/`PUT /appointments/{id}/session/fallback-link` را در `CONTROLLERS` و جدول مسیرهای مورد انتظار دارد؛ این پوشش در `Stage 2.7.1` اضافه شد و تست متمرکز و مجموعهٔ کامل H2 در همان مرحله قبول شدند (بخش ۹.۳).
- **جمع‌بندی وضعیت:** Phase 2 با وضعیت `VERIFIED_WITH_LIMITATIONS` به‌صورت رسمی بسته شد؛ `Stage 2.5.4` یک بازبینی فقط‌خواندنی بود که نتیجهٔ آن `VERIFIED_WITH_LIMITATIONS` گزارش شد و تأیید مالک پس از آن بستن رسمی را نهایی کرد. پوشش مسیرهای لینک جایگزین در `EndpointRouteCoverageTest` در `Stage 2.7.1` اضافه شد؛ محدودیت‌های غیرمسدودکننده و کارهای بعدی (مانند نبود تست مستقیم فرانت‌اند برای پاسخ منقضی `GET` بک‌اند) جداگانه پیگیری می‌شوند و Phase 2 را باز نمی‌کنند؛ `PRD` همچنان `Proposed` است و Phase 3 و Phase 4 شروع نشده‌اند.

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
- **به‌روزرسانی Phase 2:** بخش ۹ برای پوشش تست Phase 2 (هفت فایل بک‌اند با ۸۲ متد `@Test` شامل ۶ تست PostgreSQL-gated، و تست‌های سرویس، کامپوننت و صفحهٔ فرانت‌اند)، ماتریس سناریوهای رفتاری، شواهد تاریخی `Stage 2.2.1` و `Stage 2.3.5`، و محدودیت‌های شناخته‌شده اضافه شد. ادعاهای قدیمی مربوط به نبود لینک جایگزین در ردیف‌های ۴ و ۱۵ ماتریس PRD، معیار پذیرش Phase 2، ردیف‌های شکاف `V45`/`EndpointRouteCoverageTest`/لینک جایگزین و شمارش فایل‌های تست اصلاح شدند. تصریح شد که Phase 2 انتخاب خودکار یا `failover` نیست و وضعیت آن پس از `Stage 2.5.4` با تأیید مالک، رسماً `VERIFIED_WITH_LIMITATIONS` و بسته‌شده است.
- **به‌روزرسانی Stage 2.6.2:** جمع‌بندی وضعیت Phase 2 به بسته‌شدن رسمی با `VERIFIED_WITH_LIMITATIONS` پس از `Stage 2.5.4` و تأیید مالک اصلاح شد؛ محدودیت‌های غیرمسدودکننده به‌عنوان کارهای بعدی جداگانه حفظ شدند.
- **به‌روزرسانی Stage 2.8.2-A:** پوشش `FallbackLinkController` و دو مسیر `GET`/`PUT /appointments/{id}/session/fallback-link` در `EndpointRouteCoverageTest` و نتایج اجرای واقعی `Stage 2.7.1` (تست متمرکز قبول، مجموعهٔ کامل H2 با ۱۲۵۹ تست و ۱۳۶ skip، شش تست PostgreSQL-gated اجرا نشده) ثبت شد؛ ادعاهای کهنهٔ نبود پوشش مسیرهای لینک جایگزین اصلاح شدند.
- **به‌روزرسانی Stage 2.8.6:** وضعیت تست‌های Phase 2 از «ردیابی‌نشده» به «commit‌شده در شاخهٔ `feature/multi-provider-phase-1-2` و ادغام‌نشده در `main`» اصلاح شد و شواهد تاریخی `Stage 2.8.4` (PostgreSQL 16.16، شش تست قبول‌شده، `V45` بدون `V43`، تأیید طرح و حذف کانتینر) ثبت شد.
- **به‌روزرسانی Stage 2.8.11:** تصریح شد که فایل‌های تست Phase 2 پس از `Stage 2.8.10` در `main` محلی هستند. `main` و `feature/multi-provider-phase-1-2` هر دو روی `f94ff07` قرار دارند؛ ادغام فقط محلی و با `fast-forward` بود، merge commit ساخته نشد و هیچ push یا fetch انجام نشد. ادغام با remote در انتظار مجوز جداگانه است. تعدادها و وضعیت‌های Phase 1/2/3/4 و PRD تغییر نکردند.
