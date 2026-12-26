# ۱. نمای کلی بک‌اند

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و اصطلاحات فنی، نام کلاس‌ها، مسیر `endpoint`ها، نام فیلدها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند. نمودارهای `Mermaid` و `ASCII` ذاتاً چپ‌به‌راست‌اند.

## الف) وضعیت فعلی (As-Is)

- بک‌اند یک اپلیکیشن `Spring Boot 4.1.2` روی `Java 25` با پکیج‌های هم‌سطح فعلی شامل `auth`، `user`، `doctor`، `appointment`، `reminder`، `notification`، `assessment`، `admin`، `location`، `audit`، `common` و ماژول‌های افزوده‌شدهٔ `video`، `assistant`، `payment`، `wallet` و `ticket` است (بر پایهٔ `find src/main/java/ir/ArkByte/hamyar -maxdepth 1 -type d`).
- یکپارچه‌سازی اصلی ویدیو `JaaS` است: `SessionService` (`backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java`) پنجرهٔ ۱۵ دقیقه‌ای را بررسی می‌کند، `JaasRoomService.roomFor` اتاق را روی `availability_slots.meeting_url` تضمین می‌کند و `JaasTokenIssuer.issue` توکن `RS256` یک‌بارمصرف برای همان اتاق و همان کاربر می‌سازد. وب‌هوک‌ها در `POST /webhooks/jaas` (`JaasWebhookController`) با امضای `HMAC-SHA256` ذخیره و پردازش می‌شوند.
- Phase 2 یک جریان دستی و جداگانه برای **لینک جایگزین مشترک Google Meet** اضافه کرده است: `FallbackLinkController` و `FallbackLinkService`/`GoogleMeetUrlValidator`/`FallbackLinkConfig`/`FallbackLinkProperties` با مسیرهای `GET`/`PUT /appointments/{id}/session/fallback-link`. پزشک همان نوبت نشانی Google Meet را دستی ثبت می‌کند؛ بک‌اند آن را اعتبارسنجی، ذخیره و با کنترل مالکیت و انقضا برای پزشک و بیمار برمی‌گرداند. هیچ اتصال Google Calendar یا Google Meet API وجود ندارد و این جریان از `JaaS` مستقل است؛ آداپتور ارائه‌دهنده، انتخاب خودکار ارائه‌دهنده یا `failover` نیست و رفتار `JaaS` را تغییر نمی‌دهد.
- جدول‌های ویدیویی موجود: `virtual_sessions` (با `started_at`/`ended_at` و در درخت کاری دو ستون nullable لینک جایگزین `fallback_link_url`/`fallback_link_expires_at`)، `jaas_webhook_events` و `jaas_participant_connections`. فایل `V43__jaas_doctor_call_start.sql` خارج از محدودهٔ Phase 1 و بخشی از خط پایهٔ `main` نیست. شمارش خط پایهٔ `main`: **۲۸ کنترلر**، **۴۴ موجودیت**، **۴۳ مهاجرت ردیابی‌شده** (`V1`–`V42` و `V44`). درخت کاری **۴۵ فایل مهاجرت** دارد که `V43__jaas_doctor_call_start.sql` و `V45__virtual_session_fallback_link.sql` ردیابی‌نشده‌اند. `V45` فقط مهاجرت لینک جایگزین مشترک است، commit نشده و روی پایگاه‌دادهٔ عملیاتی/تولید اعمال نشده؛ اجرای آن در محیط جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1` شواهد تاریخی است.
- **در کد فعلی وجود ندارد:** لایهٔ انتزاع ارائه‌دهنده، انتخاب ارائه‌دهنده، `Provider`/`ProviderStatus`، `fallback_reason`، `failover_count`، پایش سلامت، `failover`، اتصال بک‌اند به `Jitsi` سلف‌هاست (`infra/jitsi` فقط زیرساخت آماده است) و مسیرهای `reconnect`/`provider status`/`end session`. لینک جایگزین مشترک به‌صورت جریان دستی جداگانه وجود دارد، اما آداپتور ارائه‌دهنده یا بخشی از انتخاب خودکار ارائه‌دهنده نیست.
- اصلاح نسبت به متن قدیمی همین فصل: در `pom.xml` کتابخانهٔ `jjwt` 0.13.0 و `Testcontainers` 1.21.4 اکنون وجود دارند؛ جملهٔ «کتابخانهٔ JWT وجود ندارد» و «بدون Testcontainers» در بخش‌های قدیمی با کد فعلی نمی‌خواند.
- اصلاح جدول یکپارچه‌سازی: `MeetingUrlGenerator` اکنون آدرس مدیریت‌شدهٔ `JaaS` (`https://<domain>/<appId>/hamyar-<32 hex>`) می‌سازد، نه `meet.jit.si`؛ و `SessionService.session` توکن امضاشده برمی‌گرداند.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- ارائه‌دهنده‌ها پشت یک پورت مشترک با متدهای `createRoom`، `join`، `getStatus` و `healthCheck` قرار می‌گیرند و `ProviderSelectionService` در بک‌اند با اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` انتخاب می‌کند.
- انتخاب فقط در بک‌اند انجام می‌شود و هم‌زمانی‌امن و در حد امکان idempotent است؛ فرانت‌اند هرگز ارائه‌دهنده انتخاب یا `fallback` نمی‌کند.
- `VirtualSession` به فیلدهای `provider`، `room_name`، `meeting_url`، `provider_status`، `fallback_reason` و `failover_count` مجهز می‌شود؛ `enum`های `Provider` (`SELF_HOSTED_JITSI`، `JAAS`، `FALLBACK_LINK`) و `ProviderStatus` (`AVAILABLE`، `DEGRADED`، `UNAVAILABLE`، `UNKNOWN`) اضافه می‌شوند.
- پشتهٔ `Jitsi` سلف‌هاست (چهار کانتینر، فقط `jvb` با `UDP 10000` عمومی، `JWT` auth و `health check`) به بک‌اند وصل می‌شود؛ لینک جایگزین مشترک برای هر دو طرف با انقضا و کنترل مجوز پیاده می‌شود.
- `failover` فقط با ترک و ورود مجدد هر دو طرف انجام می‌شود؛ انتقال شفاف رسانهٔ زنده پشتیبانی نمی‌شود و بازیابی ارائه‌دهندهٔ بالاتر جلسهٔ فعال را خودکار جابه‌جا نمی‌کند. جزئیات کامل در [17-video-provider-architecture.md](17-video-provider-architecture.md).

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود پورت و انتخاب متمرکز ارائه‌دهنده | ساخت `VideoProvider`، سه آداپتور و `ProviderSelectionService` با قفل/ثبت تصمیم |
| نبود فیلدهای دادهٔ هدف (فرادادهٔ ارائه‌دهنده) | مهاجرت پیشنهادی آیندهٔ `V46__multi_provider_video.sql` (ساخته‌نشده) و `enum`های `Provider`/`ProviderStatus`؛ `V45` فقط لینک جایگزین مشترک است |
| نبود اتصال به `Jitsi` سلف‌هاست | پیکربندی `HAMYAR_JITSI_*`، توکن `HS256` و `healthCheck` چهار سرویس |
| نبود آداپتور ارائه‌دهندهٔ `FALLBACK_LINK` و انتخاب خودکار ارائه‌دهنده (جریان دستی لینک جایگزین مشترک Google Meet در Phase 2 پیاده‌سازی شده است)، به‌همراه مسیرهای `reconnect`/`status` | افزودن آداپتور آیندهٔ `FALLBACK_LINK` و اتصال آن به `ProviderSelectionService` و پیاده‌سازی `reconnect`/`status` به‌صورت افزایشی و بدون شکستن قراردادهای فعلی و بدون تغییر جریان دستی Phase 2 |

---

## ۱.۱ این بک‌اند چیست

همراه‌یار یک محصول دستیار سلامت است. بک‌اند آن یک اپلیکیشن واحد Spring Boot است که یک REST API
(JSON، به‌همراه دو گونهٔ صوتی `multipart/form-data` در سه endpoint) را به یک فرانت‌اند جدا و به یک صفحهٔ
ابزاری کوچکِ درون‌بسته سرو می‌کند.

دامنهٔ اعلام‌شدهٔ محصول در `pom.xml` دیده می‌شود:

> "Hamyar backend: reminders, doctor discovery and appointments for patients and elderly users"

عبارت «کاربران سالمند» تاریخی است: نقش `ELDERLY` حذف شده است
(`db/migration/V7__remove_elderly_role.sql`، `user/domain/RoleName.java`)، پس بک‌اند امروز به
**بیماران، پزشکان و مدیران** سرویس می‌دهد و گزینه‌های دسترس‌پذیری (اندازهٔ قلم، حالت ساده، خروجی صوتی،
کنتراست بالا) به‌صورت *تنظیمات کاربر* بیان می‌شوند، نه به‌صورت نقش.

## ۱.۲ مسئولیت‌های اصلی

| مسئولیت | محل استقرار |
|---|---|
| چرخهٔ عمر حساب: ثبت‌نام سه‌مرحله‌ای، ثبت‌نام پزشک، ورود/قفل حساب، توکن دسترسی JWT، چرخش توکن تمدید، خروج، بازیابی رمز، حذف حساب | `auth/`، `user/` |
| یادآوری‌ها: خودکار از نوبت (زمان اختصاصی هر یادآور)، نمای امروز، نمای برنامهٔ روز، تکمیل/رد، ارسال یادآوری‌های سررسید | `reminder/` |
| کشف پزشک: جست‌وجو، نزدیک‌ترین (haversine)، پروفایل عمومی، امتیاز | `doctor/` |
| دسترس‌پذیری نوبت: اسلات تک، تولید انبوه هفتگی، فهرست عمومی اسلات‌ها، نزدیک‌ترین نوبت آزاد | `doctor/` |
| نوبت‌ها: پیش‌نمایش، رزرو، فهرست، جزئیات، جابه‌جایی، لغو، تکمیل، اشتراک‌گذاری ارزیابی | `appointment/` |
| ویزیت مجازی: ردیف جلسه، پنجرهٔ لینک ورود `JaaS`، ثبت دستی لینک جایگزین مشترک Google Meet توسط پزشک و بازیابی آن برای هر دو طرف | `appointment/`، `video/` |
| دستیار رزرو با صدا/متن (پیشنهادها) | `appointment/service/BookingProposalService.java` |
| نظرات همراه با بازبینی مدیر | `appointment/service/ReviewService.java`، `admin/` |
| فید اعلان درون‌برنامه‌ای + ایمیل خروجی (OTP، نوبت، یادآوری) | `notification/` |
| ارزیابی آموزشی علائم و ارجاع به تخصص (قاعده‌محور) | `assessment/` |
| کنسول مدیر: تأیید پزشک، وضعیت کاربر، داده‌های مرجع تخصص، بازبینی نظرات، سناریوهای KPI ایستا | `admin/` |
| دادهٔ مرجع جغرافیایی (استان، شهر، منطقه) و آدرس ساخت‌یافتهٔ پزشک | `location/` |
| انتشار شناسهٔ عامل (actor) به تریگرهای دیتابیس | `audit/` |
| دغدغه‌های عرضی: امنیت، خطاها، صفحه‌بندی، مرتب‌سازی، زمان، OpenAPI | `common/` |

## ۱.۳ پشتهٔ فناوری

| موضوع | فناوری | نسخه / جزئیات | شاهد |
|---|---|---|---|
| زبان | Java | ۲۵ (`<java.version>25</java.version>`) | `pom.xml` |
| ابزار ساخت | Maven + Maven Wrapper | اسکریپت‌های wrapper در مخزن | `mvnw`، `mvnw.cmd`، `.mvn/` |
| فریم‌ورک | Spring Boot | ۴.۱.۲ | parent در `pom.xml` |
| وب | Spring MVC (`spring-boot-starter-webmvc`) | Servlet، مسدودکننده (blocking)، بدون‌حالت | `pom.xml` |
| امنیت | Spring Security (`spring-boot-starter-security`)، امنیت سطح متد | `@EnableMethodSecurity` | `common/security/SecurityConfig.java` |
| دسترسی به داده | Spring Data JPA + Hibernate (`spring-boot-starter-data-jpa`) | `ddl-auto` — نکتهٔ §۱.۶ | `pom.xml`، `application.properties` |
| دیتابیس | PostgreSQL 16 با `btree_gist` | محدودیت‌های exclusion، ایندکس‌های جزئی، تریگرهای plpgsql | `db/migration/V1__baseline_schema.sql` |
| درایور | `org.postgresql:postgresql` (runtime) | — | `pom.xml` |
| دیتابیس تست | H2 (scope runtime در POM، استفاده در تست‌ها) | `create-drop`، Flyway در تست‌ها خاموش | `src/test/resources/application.properties` |
| مهاجرت‌ها | Flyway (`spring-boot-starter-flyway`، `flyway-database-postgresql`) | ۴۳ مهاجرت ردیابی‌شده (`V1`–`V42` و `V44`)؛ `V43` ردیابی‌نشده | `src/main/resources/db/migration/` |
| کش / وضعیت موقت | Redis (`spring-boot-starter-data-redis`)، `StringRedisTemplate` | کدهای OTP، توکن‌ها، رجیستری توکن دسترسی | `auth/otp/OtpService.java`، `auth/service/AccessTokenStore.java` |
| ایمیل | Spring Mail (`spring-boot-starter-mail`)، `JavaMailSenderImpl` | SMTP، STARTTLS روی ۵۸۷، timeoutهای ۱۰ ثانیه | `notification/email/MailConfig.java` |
| JSON | Jackson 3 (`tools.jackson.databind.ObjectMapper`) | Jackson 3 پیش‌فرض Boot 4 است؛ annotationها هنوز از `com.fasterxml.jackson.annotation` می‌آیند | `common/security/SecurityConfig.java`، DTOها |
| اعتبارسنجی | Jakarta Bean Validation (`spring-boot-starter-validation`) | annotation روی DTO/موجودیت، `@Valid` در کنترلرها | `*/api/dto/*.java` |
| مستندات API | springdoc-openapi (`springdoc-openapi-starter-webmvc-ui`) | ۳.۲.۱ (خط ساخته‌شده برای Spring Boot 4) | `pom.xml`، `common/config/OpenApiConfig.java` |
| کاهش کد تکراری | Lombok | فقط موجودیت‌ها (`@Getter`/`@Setter`)؛ DTOها record هستند | `pom.xml`، `*/domain/*.java` |
| بارگذاری محیط | `io.github.cdimascio:dotenv-java` | ۳.۰.۰، در `main` خوانده و به system property منتقل می‌شود | `HamyarApplication.java` |
| تست | JUnit 5، برش‌های Spring Boot Test، Mockito، AssertJ (از طریق starterهای test) | starterهای `*-test` برای JPA، Security، WebMVC | `pom.xml`، `src/test/java/` |
| زمان‌بندی | Spring `@Scheduled` | فعال‌شده توسط `SchedulingConfig` | `common/config/SchedulingConfig.java` |

### چیزهایی که عمداً وجود ندارند

با خواندن `pom.xml` و جست‌وجو در سورس تأیید شده است:

- **کتابخانهٔ JWT وجود ندارد** (نه `jjwt`، نه `nimbus-jose-jwt`): توکن HS256 به‌صورت دستی در
  `JwtAccessTokenIssuer` ساخته و اعتبارسنجی می‌شود.
- **کتابخانهٔ mapping وجود ندارد** (نه MapStruct، نه ModelMapper): هر mapper یک `@Component` دست‌نویس است
  (نگاه کنید به [04-architectural-layers.md](04-architectural-layers.md)).
- **کلاینت LLM / AI وجود ندارد** (نه Spring AI، نه SDK اوپن‌ای‌آی): موتور ارزیابی همان
  `RuleBasedSymptomAnalyzer` قطعی است؛ مقدار `AssessmentEngine.LLM` در enum هست اما هرگز نوشته نمی‌شود.
- **سرویس تبدیل گفتار به متن وجود ندارد**: `NotConfiguredSpeechToTextClient` برای هر درخواست صوتی
  `503 SRV-002` پرتاب می‌کند.
- **بدون broker، بدون WebSocket، بدون SSE**: اعلان‌ها ردیف‌های دیتابیس به‌همراه فراخوانی همگام SMTP هستند؛
  زمان‌بند یادآوری‌ها دیتابیس را poll می‌کند.
- **بدون Testcontainers / Postgres تعبیه‌شده** در مجموعهٔ تست، بنابراین مهاجرت‌ها و تریگرهای مخصوص
  PostgreSQL با `mvn test` اجرا نمی‌شوند.

## ۱.۴ وابستگی‌ها و یکپارچه‌سازی‌های بیرونی

| یکپارچه‌سازی | وضعیت در این کد | فایل |
|---|---|---|
| PostgreSQL | واقعی و الزامی (`DB_URL`، `DB_USERNAME`، `DB_PASSWORD` پیش‌فرض ندارند) | `application.properties` |
| Redis | واقعی و برای هر جریان احراز هویت و اعتبارسنجی توکن الزامی | `auth/otp/OtpService.java`، `auth/service/AccessTokenStore.java`، `common/security/JwtAuthenticationFilter.java` |
| SMTP (پیش‌فرض Gmail) | آداپتور واقعی و `@Primary` وقتی `spring.mail.host` تنظیم شده باشد؛ `MailConfig` پیش‌فرض `smtp.gmail.com:587` با STARTTLS | `notification/email/` |
| JaaS (Jitsi as a Service) | توکن `RS256` برای اتاق مدیریت‌شدهٔ `https://<domain>/<appId>/hamyar-<32 hex>` و وب‌هوک امضاشدهٔ `POST /webhooks/jaas` | `doctor/service/MeetingUrlGenerator.java`، `video/service/JaasTokenIssuer.java`، `video/api/JaasWebhookController.java` |
| Google Meet (لینک جایگزین مشترک) | **بدون اتصال API**: پزشک نشانی Google Meet را دستی ثبت می‌کند و بک‌اند آن را اعتبارسنجی و ذخیره می‌کند؛ هر دو طرف همان لینک را تا انقضا دریافت می‌کنند | `appointment/api/FallbackLinkController.java`، `video/service/FallbackLinkService.java`، `video/service/GoogleMeetUrlValidator.java` |
| Jitsi self-hosted (زیرساخت) | فقط پشتهٔ `infra/jitsi` آماده است؛ اتصال بک‌اند **پیاده‌سازی نشده** | `infra/jitsi/docker-compose.yaml`، `infra/jitsi/README.md` |
| تبدیل گفتار به متن | **یکپارچه نشده**؛ stub که `IntegrationUnavailableException` (`503 SRV-002`) پرتاب می‌کند | `common/integration/NotConfiguredSpeechToTextClient.java` |
| تحلیل علائم با LLM | **یکپارچه نشده**؛ فقط قاعده‌محور | `assessment/service/RuleBasedSymptomAnalyzer.java` |
| فرانت‌اند | اپلیکیشن جدا؛ CORS دقیقاً یک origin پیکربندی‌شده را می‌پذیرد | `common/security/SecurityConfig.java` |

## ۱.۵ قابلیت‌های پیاده‌شده در برابر قابلیت‌های مستندشده اما غایب

در کد چیزهایی هست که به‌صورت اسکیما/موجودیت وجود دارند اما API ندارند، و قابلیت‌هایی که API دارند اما
پیاده‌سازی‌شان stub است. هر دو هنگام نگهداری اهمیت دارند.

**پیاده‌شده به‌صورت سرتاسری**

- ثبت‌نام سه‌مرحله‌ای (بیمار و پزشک)، بازیابی رمز، ورود با قفل حساب، چرخش توکن تمدید، خروج،
  حذف/غیرفعال‌سازی حساب و خروجی داده.
- یادآوری‌های خودکار هر نوبت (با زمان اختصاصی اختیاری)، نمای امروز، برنامهٔ روز، ارسال توسط زمان‌بند و ایمیل.
- جست‌وجو/فیلتر/نزدیک‌ترین پزشک، پروفایل‌ها، دسترس‌پذیری تک و تکرارشونده، نزدیک‌ترین نوبت آزاد.
- پیش‌نمایش/رزرو/فهرست/جزئیات/جابه‌جایی/لغو/تکمیل نوبت، پنجرهٔ جلسهٔ مجازی، اشتراک‌گذاری ارزیابی،
  نظرات بازبینی‌شده.
- فید اعلان‌ها، تأیید و بازبینی مدیر، دادهٔ مرجع جغرافیایی، ارزیابی قاعده‌محور.
- لینک جایگزین مشترک Google Meet: ثبت دستی توسط پزشک، اعتبارسنجی نشانی، ذخیرهٔ ماندگار با انقضا، بازیابی مشترک برای پزشک و بیمار، و قواعد ثبت/جایگزینی (Phase 2).

**موجود به‌صورت stub یا در دسترس نبودن**

| مورد | رفتار | فایل |
|---|---|---|
| `POST /assessments/voice` | همیشه `503 SRV-002` | `AssessmentService.createFromAudio` |
| `POST /voice-assistant/appointments` با `multipart/form-data` | همیشه `503 SRV-002` | `BookingProposalService.createFromAudio` |
| `AssessmentEngine.LLM` | فقط مقدار enum؛ هر ردیف `RULE_BASED` ذخیره می‌کند | `AssessmentService.analyze` |
| نسخه‌ها، اقلام نسخه، اسناد پزشکی، لاگ دسترسی به سند | فقط موجودیت + ریپازیتوری؛ **هیچ endpoint** از آن‌ها استفاده نمی‌کند | `appointment/repository/Prescription*`، `MedicalDocumentRepository`، `DocumentAccessLogRepository` |
| دسترسی خواندن `audit_logs` | endpoint ندارد؛ ردیف‌ها فقط توسط تریگرهای دیتابیس نوشته می‌شوند | `audit/`، `AuditLogRepository` |
| `virtual_sessions.recording_url` | ستون و فیلد موجودیت وجود دارد، همیشه `null` | `VirtualSession` |

## ۱.۶ دو واقعیت پیکربندی که پیش از ادامه باید بدانید

> **به‌روزرسانی بازبینی:** `application.properties` فعلی `spring.jpa.hibernate.ddl-auto=validate` را فقط یک بار دارد و `show-sql` در فایل اصلی نیست؛ پروفایل `prod` در `application-prod.properties` جداست. این بند بخش تاریخی نسخهٔ قبل را حفظ کرده است.

هر دو در `src/main/resources/application.properties` تأیید شده‌اند و هر دو رفتار را تغییر می‌دهند:

1. `spring.jpa.hibernate.ddl-auto` **دو بار** آمده است — ابتدا `validate` و بعداً `update`. Spring Boot
   فایل properties را در یک map بار می‌کند، پس **مقدار آخر برنده است**: مقدار مؤثر `update` است، نه
   `validate`، با اینکه کامنت فایل می‌گوید «Flyway مالک اسکیما است؛ Hibernate فقط آن را اعتبارسنجی می‌کند».
   `spring.jpa.show-sql` نیز در انتهای فایل روی `true` تنظیم شده است.
2. `hamyar.cors.allowed-origin` نیز دو بار آمده است؛ اعلان بعدی (`${HAMYAR_CORS_ALLOWED_ORIGIN}`، بدون
   مقدار پیش‌فرض) اعلان قبلی را که fallback آن `http://localhost:5173` بود از اعتبار می‌اندازد. نتیجه
   این است که برنامه در نبود این متغیر محیطی **بالا نمی‌آید** (`PlaceholderResolutionException`).

[10-configuration-and-startup.md](10-configuration-and-startup.md) ترتیب کامل حل مقادیر، باقی متغیرها و
وضعیت پروفایل‌ها را پوشش می‌دهد (فقط `application.properties` وجود دارد، در حالی که
`spring.profiles.default=dev` است و `JwtSecretGuard` با `@Profile("prod")` علامت خورده است).

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های «راهنمای جهت‌دهی»، الف (وضعیت فعلی)، ب (هدف) و ج (شکاف) اضافه شد.
- یکپارچه‌سازی ویدیو از «تولید URL سادهٔ `meet.jit.si`» به واقعیت کد فعلی (`JaaS` با توکن `RS256`، وب‌هوک امضاشده و جدول‌های ویدیویی) اصلاح شد و پشتهٔ `infra/jitsi` به‌عنوان «آماده اما وصل‌نشده» ثبت شد.
- شمارش‌های فعلی مخزن (۲۸ کنترلر، ۴۴ موجودیت، ۴۳ مهاجرت ردیابی‌شده در `main`؛ به‌همراه `V43` و `V45` ردیابی‌نشده در درخت کاری) و وجود `jjwt`/`Testcontainers` اصلاح شد.
- **به‌روزرسانی Phase 2:** جریان دستی لینک جایگزین مشترک Google Meet، کلاس‌ها و مسیرهای آن، نبود اتصال Google API و وضعیت دقیق `V45` افزوده شد؛ `V46` ساخته نشده است.
