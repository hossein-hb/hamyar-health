# ۱. نمای کلی بک‌اند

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
| یادآوری‌ها: دستی، پیش‌نویس‌های تحلیل‌شده (متن/صدا)، نمای امروز، نمای برنامهٔ روز، تکمیل/تعویق/رد، ارسال یادآوری‌های سررسید | `reminder/` |
| کشف پزشک: جست‌وجو، نزدیک‌ترین (haversine)، پروفایل عمومی، امتیاز | `doctor/` |
| دسترس‌پذیری نوبت: اسلات تک، تولید انبوه هفتگی، فهرست عمومی اسلات‌ها، نزدیک‌ترین نوبت آزاد | `doctor/` |
| نوبت‌ها: پیش‌نمایش، رزرو، فهرست، جزئیات، جابه‌جایی، لغو، تکمیل، اشتراک‌گذاری ارزیابی | `appointment/` |
| ویزیت مجازی: ردیف جلسه، پنجرهٔ لینک ورود، لینک جایگزین‌شده توسط پزشک | `appointment/` |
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
| مهاجرت‌ها | Flyway (`spring-boot-starter-flyway`، `flyway-database-postgresql`) | `V1`…`V12` | `src/main/resources/db/migration/` |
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
| Jitsi Meet | فقط تولید URL: `https://meet.jit.si/hamyar-<16 hex chars>` | `doctor/service/MeetingUrlGenerator.java` |
| تبدیل گفتار به متن | **یکپارچه نشده**؛ stub که `IntegrationUnavailableException` (`503 SRV-002`) پرتاب می‌کند | `common/integration/NotConfiguredSpeechToTextClient.java` |
| تحلیل علائم با LLM | **یکپارچه نشده**؛ فقط قاعده‌محور | `assessment/service/RuleBasedSymptomAnalyzer.java` |
| فرانت‌اند | اپلیکیشن جدا؛ CORS دقیقاً یک origin پیکربندی‌شده را می‌پذیرد | `common/security/SecurityConfig.java` |

## ۱.۵ قابلیت‌های پیاده‌شده در برابر قابلیت‌های مستندشده اما غایب

در کد چیزهایی هست که به‌صورت اسکیما/موجودیت وجود دارند اما API ندارند، و قابلیت‌هایی که API دارند اما
پیاده‌سازی‌شان stub است. هر دو هنگام نگهداری اهمیت دارند.

**پیاده‌شده به‌صورت سرتاسری**

- ثبت‌نام سه‌مرحله‌ای (بیمار و پزشک)، بازیابی رمز، ورود با قفل حساب، چرخش توکن تمدید، خروج،
  حذف/غیرفعال‌سازی حساب و خروجی داده.
- یادآوری‌ها (دستی + پیش‌نویس تحلیل‌شده)، نمای امروز، برنامهٔ روز، ارسال توسط زمان‌بند و ایمیل.
- جست‌وجو/فیلتر/نزدیک‌ترین پزشک، پروفایل‌ها، دسترس‌پذیری تک و تکرارشونده، نزدیک‌ترین نوبت آزاد.
- پیش‌نمایش/رزرو/فهرست/جزئیات/جابه‌جایی/لغو/تکمیل نوبت، پنجرهٔ جلسهٔ مجازی، اشتراک‌گذاری ارزیابی،
  نظرات بازبینی‌شده.
- فید اعلان‌ها، تأیید و بازبینی مدیر، دادهٔ مرجع جغرافیایی، ارزیابی قاعده‌محور.

**موجود به‌صورت stub یا در دسترس نبودن**

| مورد | رفتار | فایل |
|---|---|---|
| `POST /requests/voice` | همیشه `503 SRV-002` | `ReminderDraftService.createFromAudio` → `NotConfiguredSpeechToTextClient` |
| `POST /assessments/voice` | همیشه `503 SRV-002` | `AssessmentService.createFromAudio` |
| `POST /voice-assistant/appointments` با `multipart/form-data` | همیشه `503 SRV-002` | `BookingProposalService.createFromAudio` |
| `AssessmentEngine.LLM` | فقط مقدار enum؛ هر ردیف `RULE_BASED` ذخیره می‌کند | `AssessmentService.analyze` |
| نسخه‌ها، اقلام نسخه، اسناد پزشکی، لاگ دسترسی به سند | فقط موجودیت + ریپازیتوری؛ **هیچ endpoint** از آن‌ها استفاده نمی‌کند | `appointment/repository/Prescription*`، `MedicalDocumentRepository`، `DocumentAccessLogRepository` |
| دسترسی خواندن `audit_logs` | endpoint ندارد؛ ردیف‌ها فقط توسط تریگرهای دیتابیس نوشته می‌شوند | `audit/`، `AuditLogRepository` |
| `virtual_sessions.recording_url` | ستون و فیلد موجودیت وجود دارد، همیشه `null` | `VirtualSession` |

## ۱.۶ دو واقعیت پیکربندی که پیش از ادامه باید بدانید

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
