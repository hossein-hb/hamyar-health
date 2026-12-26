# مستندات معماری بک‌اند همراه‌یار (Hamyar Health)

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و اصطلاحات فنی، نام کلاس‌ها، مسیر `endpoint`ها، نام فیلدها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند. نمودارهای `Mermaid` و `ASCII` ذاتاً چپ‌به‌راست‌اند و توضیح فارسی پیرامون آن‌ها آمده است.

## الف) وضعیت فعلی (As-Is)

- ساختار مستندات ۱۷ سند موضوعی دارد و در این نسخه سند [17-video-provider-architecture.md](17-video-provider-architecture.md) برای معماری چند‌ارائه‌دهندهٔ ویدیو اضافه شده است.
- بازبینی مستقیم مخزن نشان می‌دهد شمارش‌های بخش‌های تفصیلی قدیمی‌تر از کد فعلی‌اند: در `backend/src/main/java` خط پایهٔ `main` **۲۸ کنترلر** (`*Controller.java`) دارد و درخت کاری **۲۹ کنترلر** (شامل `FallbackLinkController` ردیابی‌نشده)، **۴۴ کلاس `@Entity`** و **۴۳ مهاجرت ردیابی‌شده در `main`** (`V1`–`V42` و `V44`؛ درخت کاری ۴۵ فایل دارد چون `V43` و `V45` ردیابی‌نشده‌اند) و پکیج‌های ماژول اضافه‌شدهٔ `assistant`، `payment`، `wallet`، `ticket` و `video` وجود دارند. در `pom.xml` کتابخانهٔ `jjwt` و وابستگی‌های `Testcontainers` نیز اضافه شده‌اند؛ بنابراین جمله‌های قدیمی «کتابخانهٔ JWT وجود ندارد» و «Testcontainers وجود ندارد» دیگر با کد نمی‌خوانند.
- وضعیت فعلی ویدیو: یکپارچه‌سازی اصلی `JaaS` است (`SessionService`، `JaasTokenIssuer`، `JaasRoomService`، `JaasWebhook*`، `JaasAttendanceService`). Phase 2 یک **جریان دستی جداگانهٔ لینک جایگزین مشترک Google Meet** اضافه کرده است (`FallbackLinkController`، `FallbackLinkService`، `GoogleMeetUrlValidator`، `FallbackLinkConfig`/`FallbackLinkProperties`، DTOهای `FallbackLinkRequest`/`FallbackLinkResponse` و مهاجرت `V45`) که پزشک نشانی را دستی ثبت می‌کند؛ هیچ اتصال Google Calendar یا Google Meet API وجود ندارد. این جریان آداپتور ارائه‌دهنده، انتخاب خودکار ارائه‌دهنده یا `failover` نیست. لایهٔ انتزاع/انتخاب ارائه‌دهنده، `enum`های `Provider`/`ProviderStatus`، پایش سلامت، `failover`، `reconnect` و اتصال بک‌اند به `infra/jitsi` **در کد فعلی وجود ندارند**.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- ارائه‌دهنده‌ها پشت یک پورت مشترک (`createRoom`، `join`، `getStatus`، `healthCheck`) قرار می‌گیرند و `ProviderSelectionService` در بک‌اند با اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` انتخاب می‌کند؛ فرانت‌اند هرگز انتخاب یا `fallback` نمی‌کند.
- `VirtualSession` با فیلدهای `provider`، `room_name`، `meeting_url`، `provider_status`، `fallback_reason` و `failover_count` تکمیل می‌شود و پشتهٔ چهارکانتینری `jitsi-web`/`jitsi-prosody`/`jitsi-jicofo`/`jitsi-jvb` به بک‌اند وصل می‌شود. جزئیات در [17-video-provider-architecture.md](17-video-provider-architecture.md) آمده است.
- یادداشت منبع: فایل `backend/docs/PRD.md` در مخزن موجود و در Git ردیابی می‌شود؛ الزامات هدف در سند ۱۷ و PRD آمده است.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود پورت و انتخاب متمرکز ارائه‌دهنده (لینک جایگزین دستی Phase 2 آداپتور نیست) | پیاده‌سازی پورت `VideoProvider`، `ProviderSelectionService` و آداپتور آیندهٔ `FALLBACK_LINK` (سند ۱۷، بخش ج) |
| نبود فیلدهای چند‌ارائه‌دهنده روی `VirtualSession` | مهاجرت پیشنهادی آیندهٔ `V46__multi_provider_video.sql` (ساخته‌نشده) و `enum`های `Provider`/`ProviderStatus`؛ `V45` فقط مهاجرت لینک جایگزین مشترک است |
| نبود اتصال بک‌اند به `Jitsi` سلف‌هاست | افزودن `HAMYAR_JITSI_*`، توکن `HS256` و `healthCheck` |
| شمارش‌ها و بخش‌های تفصیلی قدیمی | این نسخه بخش‌های هدف/شکاف را به همهٔ اسناد افزوده؛ جدول‌های تفصیلی تاریخی به‌عنوان مرجع نسخهٔ قبل باقی مانده‌اند |

---

این پوشه، بک‌اند **موجودِ** پروژهٔ همراه‌یار (`groupId = ir.ArkByte`، artifact `hamyar`) را مستند می‌کند.
محتوای آن با خواندن درخت سورس، فایل‌های پیکربندی، مهاجرت‌های Flyway و مجموعهٔ تست تولید و بازبینی شده
است. **هیچ فایل Java در جریان تولید این مستندات تغییر نکرده است**؛ پیاده‌سازی، مرجع نهایی (source of truth)
است و هرجا رفتاری از کد قابل تأیید نبوده، همان‌جا صریحاً «تأییدنشده» علامت خورده است.

همهٔ مسیرهای این مستندات نسبت به ریشهٔ پروژهٔ Maven — یعنی پوشه‌ای که `pom.xml` و `src/` در آن قرار دارد —
نوشته شده‌اند.

---

## هدف این مجموعه

هدف این است که یک توسعه‌دهندهٔ بک‌اند که کد را ننوشته بتواند:

- هر پکیج را پیدا کند و بداند چرا وجود دارد؛
- پیاده‌سازی هر endpoint را بی‌درنگ پیدا کند؛
- یک درخواست را از فیلتر → کنترلر → سرویس → ریپازیتوری → دیتابیس و بازگشت ردیابی کند؛
- بفهمد احراز هویت، Redis، ایمیل و زمان‌بند یادآوری‌ها چگونه کار می‌کنند؛
- بدون شکستن لایه‌بندی، قواعد مالکیت و محدودیت‌های دیتابیس، قابلیت جدید اضافه کند.

## نقشهٔ راهنما

| # | سند | به چه سؤالی پاسخ می‌دهد |
|---|-----|--------------------------|
| — | [README.md](README.md) | همین صفحه: دامنه، واقعیت‌های کلیدی، نحوهٔ خواندن مجموعه |
| ۰۱ | [01-system-overview.md](01-system-overview.md) | بک‌اند چه می‌کند، پشتهٔ فناوری، قابلیت‌های پیاده‌شده در برابر قابلیت‌های برنامه‌ریزی‌شده |
| ۰۲ | [02-overall-architecture.md](02-overall-architecture.md) | سبک معماری، مرزهای ماژول، خط لولهٔ پردازش درخواست |
| ۰۳ | [03-modules-and-packages.md](03-modules-and-packages.md) | هر ماژول: مسئولیت، پکیج‌ها، کلاس‌ها، موجودیت‌ها، APIها، وابستگی‌ها |
| ۰۴ | [04-architectural-layers.md](04-architectural-layers.md) | لایه‌های کنترلر، سرویس، ریپازیتوری، دامنه، DTO، mapper و استثنا با جزئیات |
| ۰۵ | [05-api-and-endpoints.md](05-api-and-endpoints.md) | همهٔ ۸۹ متد هندلر / ۸۸ مسیر، همراه با متد HTTP، DTOها، کدهای وضعیت، سرویس و ریپازیتوری |
| ۰۶ | [06-authentication-and-authorization.md](06-authentication-and-authorization.md) | ثبت‌نام، OTP، ورود، JWT، تمدید توکن، خروج، بازیابی رمز، نقش‌ها و ۷ نمودار توالی |
| ۰۷ | [07-database-architecture.md](07-database-architecture.md) | ۲۴ موجودیت (شرح تاریخی)، نمودار ER، محدودیت‌ها، تریگرها، ۴۳ مهاجرت ردیابی‌شده (`V1`–`V42` و `V44`؛ `V43` ردیابی‌نشده) |
| ۰۸ | [08-redis-and-caching.md](08-redis-and-caching.md) | ساختار کلیدها، TTLها، اسکریپت‌های Lua، رجیستری توکن دسترسی، کش‌های درون‌حافظه‌ای |
| ۰۹ | [09-email-and-notifications.md](09-email-and-notifications.md) | پورت ایمیل، آداپتور SMTP، قالب‌ها، فید درون‌برنامه‌ای، معناشناسی خطا |
| ۱۰ | [10-configuration-and-startup.md](10-configuration-and-startup.md) | `application.properties`، متغیرهای محیطی، beanها، پروفایل‌ها، ترتیب راه‌اندازی، ایرادهای پیکربندی |
| ۱۱ | [11-business-execution-flows.md](11-business-execution-flows.md) | ردیابی سرتاسری مهم‌ترین عملیات‌ها همراه با نمودار توالی |
| ۱۲ | [12-module-dependencies.md](12-module-dependencies.md) | ماتریس وابستگی ماژول‌ها، استفادهٔ بین‌ماژولی از ریپازیتوری، تحلیل چرخه |
| ۱۳ | [13-error-handling-and-validation.md](13-error-handling-and-validation.md) | سلسله‌مراتب استثناها، پوشش خطا (envelope)، نگاشت HTTP، سازوکارهای اعتبارسنجی |
| ۱۴ | [14-testing-architecture.md](14-testing-architecture.md) | برش‌های تست، ۳۳ کلاس تست / ۲۱۷ تست، پیکربندی H2، شکاف‌های پوشش |
| ۱۵ | [15-architectural-evaluation.md](15-architectural-evaluation.md) | نقاط قوت و ایرادهای تأییدشده، ریسک‌ها، گزینه‌های بهبود |
| ۱۶ | [16-developer-learning-roadmap.md](16-developer-learning-roadmap.md) | مسیر یادگیری ده‌مرحله‌ای همراه با فایل‌ها، متدها و تمرین‌ها |
| ۱۷ | [17-video-provider-architecture.md](17-video-provider-architecture.md) | معماری فعلی و هدف ویدیویی چند‌ارائه‌دهنده: انتزاع، انتخاب، داده، سلامت، `failover`، امنیت و API |

ترتیب پیشنهادی برای نخستین مطالعه: ۰۱ → ۰۲ → ۰۴ → ۰۶ → ۰۵ (به‌عنوان مرجع) → ۰۷ → ۱۱.
پس از آن، ۰۳ و ۰۵ را به‌عنوان جدول جست‌وجو به کار ببرید.

---

## واقعیت‌های کلیدی در یک نگاه

| موضوع | مقدار | منبع |
|-------|-------|------|
| زبان / زمان اجرا | Java 25 | `pom.xml` (`java.version`) |
| فریم‌ورک | Spring Boot 4.1.2 (Spring Framework 7، Jackson 3) | parent در `pom.xml` |
| ساخت | Maven Wrapper (`./mvnw`) | `mvnw`، `pom.xml` |
| لایهٔ وب | Spring MVC، servlet، بدون‌حالت (stateless) | `pom.xml`، `common/security/SecurityConfig.java` |
| دسترسی به داده | Spring Data JPA / Hibernate | `pom.xml` |
| دیتابیس (اجرا) | PostgreSQL 16 (btree_gist، محدودیت‌های exclusion، تریگرهای plpgsql) | `db/migration/V1__baseline_schema.sql` |
| دیتابیس (تست) | H2 در حافظه؛ اسکیما از روی موجودیت‌ها | `src/test/resources/application.properties` |
| مهاجرت‌ها | Flyway، ۴۳ مهاجرت ردیابی‌شده در `main` (`V1`–`V42` و `V44`)؛ درخت کاری ۴۵ فایل با `V43` و `V45` ردیابی‌نشده. `V45` فقط لینک جایگزین مشترک است، commit نشده و روی پایگاه‌دادهٔ عملیاتی/تولید اعمال نشده؛ اجرای آن در محیط جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1` شواهد تاریخی است | `src/main/resources/db/migration/` |
| کش / ذخیره‌گاه موقت | Redis (OTP، توکن‌های ثبت‌نام، رجیستری توکن دسترسی) | `spring-boot-starter-data-redis`، `auth/otp/OtpService.java` |
| احراز هویت | JWT دست‌ساز HS256 + توکن تمدید هش‌شده + کوکی‌های HttpOnly | `auth/service/JwtAccessTokenIssuer.java` |
| نقش‌ها | `PATIENT`، `DOCTOR`، `ADMIN` (بدون `ELDERLY`) | `user/domain/RoleName.java` |
| ایمیل | Spring Mail + JavaMailSender روی SMTP (پیش‌فرض Gmail)؛ خارج از prod آداپتور لاگ | `notification/email/` |
| مستندات API | springdoc-openapi 3.2.1، مسیرهای `/v3/api-docs` و `/swagger-ui/index.html` | `pom.xml`، `common/config/OpenApiConfig.java` |
| کنترلرها | خط پایهٔ `main`: ۲۸ کنترلر REST؛ درخت کاری: ۲۹ کنترلر REST شامل `FallbackLinkController` ردیابی‌نشده (شمارش فعلی؛ جدول تفصیلی فصل ۵ نسخهٔ قبل را نشان می‌دهد) | `*/api/*Controller.java` |
| موجودیت‌ها | ۴۴ کلاس `@Entity` (شمارش فعلی؛ `EntityModelTest` در نسخهٔ قبل ۲۴ مورد را assert می‌کرد) | `EntityModelTest` |
| تست‌ها | خط پایهٔ ردیابی‌شده: ۱۳۴ فایل `*Test*.java` شامل ۱۵ فایل تست ماژول `video`؛ درخت کاری: ۱۴۱ فایل تست شامل ۱۷ فایل تست ماژول `video` و ۷ فایل تست Phase 2 برای لینک جایگزین (فایل‌های ردیابی‌نشده) | `src/test/java/**` |
| زمان‌بندی | یک job با `@Scheduled` (ارسال یادآوری‌ها، پیش‌فرض ۶۰ ثانیه) | `common/config/SchedulingConfig.java`، `reminder/service/ReminderDispatchScheduler.java` |
| پیام‌رسانی / WebSocket | ندارد | `pom.xml` |

## اجرای محلی بک‌اند

برنامه پیش از بالا آمدن context اسپرینگ، فایل `.env` را با `dotenv-java` می‌خواند
(`HamyarApplication.main`). متغیرهای الزامی عبارت‌اند از `DB_URL`، `DB_USERNAME`، `DB_PASSWORD`،
`REDIS_HOST`، `REDIS_PORT`، `REDIS_PASSWORD`، `REDIS_DATABASE`، `MAIL_USERNAME`، `MAIL_PASSWORD`،
`HAMYAR_AUTH_JWT_SECRET` و `HAMYAR_CORS_ALLOWED_ORIGIN`. قواعد دقیق حل این مقادیر و دو کلید تکراری در
`application.properties` که پیکربندی مؤثر را تغییر می‌دهند، در
[10-configuration-and-startup.md](10-configuration-and-startup.md) آمده است.

## یادداشت‌های دقت و همگام‌سازی

- هر کلاس، متد، endpoint، جدول و property که در این مستندات نام برده شده از سورس خوانده شده است.
  جایی که رفتاری از کد قابل تأیید نبود، همان‌جا نوشته شده است.
- ارجاع سطح خط عمداً حذف شده است (زود کهنه می‌شود)؛ در عوض مسیر فایل و نام کامل کلاس/متد ذکر می‌شود.
- **زبان مستندات فارسی است**، اما شناسه‌های فنی (نام کلاس‌ها، پکیج‌ها، متدها، مسیر endpointها، نام
  propertyهای JSON، جدول‌ها و ستون‌ها، متغیرهای محیطی و کلیدهای پیکربندی) بدون تغییر باقی مانده‌اند.
- **دربارهٔ Swagger:** توصیف‌های `@Operation`/`@Schema`/`@Tag` داخل سورس Java هستند، و چون دامنهٔ این
  کار صریحاً «تغییر ندادن کد Java» را الزام کرده، این توصیف‌ها به انگلیسی باقی مانده‌اند. در عوض
  هم‌خوانی آن‌ها با کد (مسیرها، متدها، DTOها، نقش‌ها، کدهای وضعیت، ساختار خطا) به‌صورت مستند بررسی و
  ثبت شده است — به §۵.۱۵ در [05-api-and-endpoints.md](05-api-and-endpoints.md) و
  [13-error-handling-and-validation.md](13-error-handling-and-validation.md) نگاه کنید.
- دو مجموعهٔ مستندات قدیمی‌تر در پروژهٔ بزرگ‌تر وجود داشت که در جاهایی با کد اختلاف داشتند
  (`docs/api/Hamyar_API_Endpoints_by_Sprint.md` و یادداشت‌های ERD که در کامنت‌های کد به آن‌ها ارجاع شده
  اما در این workspace موجود نیستند). اختلاف‌های مهم برای نگهداری، در
  [15-architectural-evaluation.md](15-architectural-evaluation.md) و به‌تفکیک هر endpoint در
  [05-api-and-endpoints.md](05-api-and-endpoints.md) فهرست شده‌اند. در این نسخه از مستندات، مسیر
  `docs/api/...` وجود ندارد؛ هرجا به آن ارجاع داده شده، به‌عنوان «سند قدیمیِ بیرون از این workspace»
  علامت خورده است.
- وضعیت همگام‌سازی در بازبینی نسخهٔ قبل (تاریخچه): بیلد و کل مجموعهٔ تست (۲۱۷ تست) سبز بود و شمارش‌های آن
  مستندات (۱۷ کنترلر، ۸۹ هندلر، ۲۴ موجودیت، ۲۳ ریپازیتوری، ۹ mapper، ۸۷ DTO، ۱۵ هندلر استثنا،
  شمارش مهاجرت‌های آن زمان، ۳۳ کلاس تست و ۲۱۷ تست) با سورس همان زمان مطابقت داده شده بود.
- **به‌روزرسانی این بازبینی:** شمارش‌های بخش بالا متعلق به نسخهٔ قبل بود؛ اکنون مخزن ۲۸ کنترلر و ۴۴ موجودیت در خط پایهٔ ردیابی‌شده، ۴۳ مهاجرت ردیابی‌شده در `main` (و `V43` و `V45` ردیابی‌نشده در درخت کاری؛ درخت کاری ۲۹ کنترلر و ۴۵ فایل مهاجرت) و ۱۳۴ فایل تست ردیابی‌شده دارد. Phase 2 جریان دستی لینک جایگزین مشترک Google Meet را به مستندات افزوده است و سند [17-video-provider-architecture.md](17-video-provider-architecture.md) نیز موجود است.

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (وضعیت فعلی مستندات و ویدیو)، ب (هدف چند‌ارائه‌دهنده) و ج (شکاف) اضافه شد.
- سند ۱۷ به نقشهٔ راهنما اضافه شد و شمارش‌های کهنهٔ کنترلر/موجودیت/مهاجرت/تست اصلاح شدند.
- وجود فایل PRD در `backend/docs/PRD.md` (اکنون در Git ردیابی می‌شود) و مبنای الزامات هدف صریحاً ثبت شد.
- **به‌روزرسانی Phase 2:** جریان دستی لینک جایگزین مشترک Google Meet، کلاس‌های آن و وضعیت دقیق `V45` ثبت شد؛ `V46` فقط پیشنهاد آیندهٔ فرادادهٔ ارائه‌دهنده است و ساخته نشده است.
