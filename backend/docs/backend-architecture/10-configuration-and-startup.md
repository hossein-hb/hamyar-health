# ۱۰. پیکربندی و راه‌اندازی اپلیکیشن

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام propertyها، متغیرهای محیطی، کلاس‌ها و فایل‌ها داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند.

## الف) وضعیت فعلی (As-Is)

- پیکربندی ویدیو در `backend/src/main/resources/application.properties` فقط با پیشوند `hamyar.jaas` است: `enabled` (`JAAS_ENABLED` پیش‌فرض `false`)، `app-id`، `api-key-id`، `private-key` (کلید `PKCS#8`)، `jwt-ttl-seconds` (۳۶۰۰)، `domain` (`8x8.vc`)، `webhook-secret`، `webhook-timestamp-tolerance-seconds` (۳۰۰)، `webhook-processing-max-attempts` (۵)، `claim-lease-seconds` (۳۰۰)، `retry-base-seconds` (۳۰)، `batch-size` (۵۰) و دو بازهٔ نظرسنجی (۳۰۰۰۰/۶۰۰۰۰ میلی‌ثانیه). `JaasProperties` این مقادیر را bind می‌کند و `JaasTokenIssuer` هنگام فعال بودن `JaaS` نبود `app-id`/`api-key-id`/`private-key` را با استثنا رد می‌کند.
- `compose.yaml` ریشه متغیرهای `JAAS_ENABLED`، `JAAS_APP_ID`، `JAAS_API_KEY_ID`، `JAAS_PRIVATE_KEY`، `JAAS_JWT_TTL_SECONDS`، `JAAS_DOMAIN`، `JAAS_WEBHOOK_SECRET` و پارامترهای پردازش وب‌هوک را به کانتینر `backend` می‌دهد؛ نام‌ها در `.env.example` ریشه هم هستند.
- پیکربندی لینک جایگزین مشترک Phase 2 فقط `hamyar.fallback-link.expiration-margin` است (پیش‌فرض `10m`، متغیر محیطی `HAMYAR_FALLBACK_LINK_EXPIRATION_MARGIN`) که `FallbackLinkProperties` آن را bind می‌کند و `FallbackLinkConfig` ثبت می‌کند. مقدار باید مثبت باشد و مقدار صفر/منفی یا تهی هنگام راه‌اندازی استثنا می‌دهد. این تنظیم مستقل از `hamyar.jaas.*` و پنجرهٔ ورود جلسه است و هیچ اعتبارنامهٔ Google API وجود ندارد.
- پشتهٔ `Jitsi` سلف‌هاست در `infra/jitsi/docker-compose.yaml` (پروژهٔ جدا `hamyar-jitsi`) و `infra/jitsi/.env.example` آماده است: `web`/`prosody`/`jicofo`/`jvb`، `PUBLIC_URL`، `DISABLE_HTTPS=1` پشت پروکسی لبه، `ENABLE_XMPP_WEBSOCKET=1`، `JVB_PORT=10000` (تنها `UDP` عمومی)، `ENABLE_AUTH=1`، `AUTH_TYPE=jwt`، `ENABLE_GUESTS=0`، `JWT_APP_ID`/`JWT_APP_SECRET`/`JWT_ACCEPTED_ISSUERS`/`JWT_ACCEPTED_AUDIENCES`/`JWT_ALLOW_EMPTY=0`. طبق `infra/jitsi/README.md` این پشته **هنوز راه‌اندازی نشده** و اتصال بک‌اند به آن (متغیرهای `HAMYAR_JITSI_*`) **در کد فعلی وجود ندارد**.
- تعداد jobهای `@Scheduled` فعلی بیش از یک است: `ReminderDispatchScheduler`، `AppointmentPaymentExpiryScheduler` (`hamyar.appointment.payment-expiry.*`) و `JaasWebhookProcessingScheduler` (`hamyar.jaas.webhook-processing-*`).
- `Actuator` و هیچ `endpoint` سلامت/متریک در `pom.xml`/کد نیست؛ `infra/jitsi/README.md` نیز نظارت را دستی/عملیاتی توصیه می‌کند.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- افزودن پیکربندی چند‌ارائه‌دهنده در `application.properties` (پیشنهاد پیشوند `hamyar.video.*`): اولویت/فعال‌بودن هر ارائه‌دهنده، بازهٔ `healthCheck` و TTL کش `ProviderStatus` و تنظیمات `Jitsi` سلف‌هاست (فعال‌سازی، دامنه، `appId`، راز `HS256`، `iss`/`aud`). مقادیر حساس فقط از متغیر محیطی خوانده شوند. انقضای لینک جایگزین مشترک Phase 2 از قبل با `hamyar.fallback-link.expiration-margin` پیکربندی می‌شود و نباید به پیکربندی انتخاب ارائه‌دهنده گره بخورد.
- بک‌اند باید ارائه‌دهندهٔ `SELF_HOSTED_JITSI` را بشناسد (`HAMYAR_JITSI_*` مطابق `infra/jitsi/README.md`: `HAMYAR_JITSI_DOMAIN`، `HAMYAR_JITSI_APP_ID`، `HAMYAR_JITSI_APP_SECRET`، `HAMYAR_JITSI_TOKEN_TTL`، `HAMYAR_JITSI_ENABLED`). این متغیرها هنوز در `compose.yaml` ریشه نیستند و باید **بدون دست زدن به `JAAS_*`** اضافه شوند.
- پشتهٔ `Jitsi` جدا از `compose.yaml` ریشه بماند (`name: hamyar-jitsi`، شبکه و `CONFIG` جدا)؛ استقرار production با فایل/پیکربندی مستقل (`PUBLIC_URL`، `JVB_ADVERTISE_IPS`، گواهی TLS در پروکسی لبه، پورت‌های `80/tcp`، `443/tcp`، `10000/udp`) انجام شود.
- `healthCheck`های هدف: برای `Jitsi` سلف‌هاست `web`/`prosody`/`jicofo`/`jvb` و برای `JaaS` اتصال‌پذیری، خطای احراز هویت و خطای ساخت اتاق.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود `HAMYAR_JITSI_*` در بک‌اند و `compose.yaml` | افزودن property/کلاس پیکربندی و متغیر محیطی بدون تغییر تنظیمات `JAAS_*` |
| نبود پیکربندی سلامت/اولویت ارائه‌دهنده (پیکربندی لینک جایگزین Phase 2 موجود است) | افزودن `hamyar.video.*` با پیش‌فرض‌های امن |
| نبود `Actuator`/سلامت | افزودن مکانیزم `healthCheck` مستقل یا `Actuator` اختیاری بدون شکستن بوت |
| `Jitsi` سلف‌هاست راه‌اندازی نشده | استقرار جداگانه با DNS/TLS/فایروال و `UDP 10000` طبق `infra/jitsi/README.md` |

---

## ۱۰.۱ نقطهٔ ورود

`src/main/java/ir/ArkByte/hamyar/HamyarApplication.java`

```java
@SpringBootApplication
public class HamyarApplication {
    public static void main(String[] args) {
        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
        dotenv.entries().forEach(entry -> System.setProperty(entry.getKey(), entry.getValue()));
        SpringApplication.run(HamyarApplication.class, args);
    }
}
```

دو چیز پیش از وجود Spring رخ می‌دهد:

1. فایل `.env` در پوشهٔ کاری خوانده می‌شود (در صورت نبودن نادیده گرفته می‌شود) و هر ورودی به یک
   **system property در JVM** کپی می‌شود.
2. `SpringApplication.run` context را بالا می‌آورد.

چون ورودی‌های `.env` به system property تبدیل می‌شوند، بر **متغیرهای محیطی سیستم‌عامل** و بر
`application.properties` اولویت دارند؛ `--key=value` در خط فرمان همچنان بر همه چیز اولویت دارد. این را
هنگامی که «مقداری تغییر نمی‌کند» به یاد داشته باشید: ویرایش `.env` همیشه بر متغیر export‌شده برنده است و
یک run configuration در IDE که `-D` می‌گذارد `.env` را شکست می‌دهد.

هیچ XML، هیچ `@ImportResource` و هیچ `SpringApplicationBuilder` برنامه‌نویسی‌شده وجود ندارد: پیکربندی یک
فایل properties به‌همراه annotationها است.

## ۱۰.۲ ترتیب راه‌اندازی

```mermaid
sequenceDiagram
    autonumber
    participant M as main()
    participant D as dotenv-java
    participant S as SpringApplication
    participant E as Environment
    participant F as Flyway
    participant H as Hibernate
    participant B as کارخانهٔ bean
    participant T as زمان‌بند

    M->>D: بارگذاری .env (ignoreIfMissing)
    D-->>M: ورودی‌ها
    M->>M: System.setProperty(key, value)
    M->>S: run(HamyarApplication, args)
    S->>E: ساخت منابع property
    E->>E: حل ${DB_URL}، ${REDIS_HOST}، ${HAMYAR_AUTH_JWT_SECRET}، ...
    Note over E: placeholder الزامی گم‌شده => PlaceholderResolutionException،<br/>context پیش از ساخت هر bean شکست می‌خورد
    S->>B: ساخت beanها به ترتیب وابستگی
    B->>B: JwtAccessTokenIssuer (خواندن کلید، شاید تولید کلید موقت)
    B->>B: AccessTokenStore، ActiveUserDirectory(Clock, UserRepository)
    B->>B: SecurityConfig (اعتبارسنجی origin در CORS، ساخت فیلتر + زنجیره)
    B->>B: PasswordConfig، TimeConfig (Clock، ZoneId)، WebConfig، SchedulingConfig
    B->>B: MailConfig (فقط اگر spring.mail.host تنظیم شده باشد)
    B->>B: JwtSecretGuard (فقط prod: پرتاب برای کلید ضعیف/غایب)
    S->>F: اجرای مهاجرت‌ها (spring.flyway.enabled=true)
    F->>F: V1..V12 روی DB_URL
    S->>H: ساخت EntityManagerFactory (ddl-auto، §۱۰.۶)
    S->>B: ریپازیتوری‌ها، سرویس‌ها، کنترلرها، mapperها، advice خطا
    S->>T: ثبت ReminderDispatchScheduler با @Scheduled (اولین اجرا پس از ۶۰ ثانیه)
    S-->>M: context آماده، Tomcat روی server.port (پیش‌فرض ۸۰۸۰)
```

پیامدهای ترتیب:

- **دسترسی به PostgreSQL در راه‌اندازی الزامی است** (Flyway + Hibernate). مقداردهی تنبل اسکیما وجود
  ندارد.
- **Redis در راه‌اندازی تماس نمی‌گیرد**؛ نبودن Redis فقط درخواست‌هایی را می‌شکند که از آن استفاده می‌کنند
  (ثبت‌نام، ورود، اعتبارسنجی توکن).
- **SMTP در راه‌اندازی تماس نمی‌گیرد**؛ رمز اشتباه فقط در اولین ارسال خود را نشان می‌دهد.
- `JwtAccessTokenIssuer` هرگز شکست نمی‌خورد: بدون کلید یک هشدار لاگ می‌کند و کلید موقت می‌سازد (توکن‌ها
  با ری‌استارت می‌میرند). در `prod`، `JwtSecretGuard` است که این را به شکست راه‌اندازی تبدیل می‌کند.

## ۱۰.۳ پیکربندی مؤثر (`application.properties`)

| property | مقدار | نکات |
|---|---|---|
| `spring.application.name` | `hamyar` | |
| `spring.profiles.default` | `dev` | فقط روی beanهای `@Profile` اثر دارد؛ §۱۰.۵ |
| `spring.datasource.url` | `${DB_URL}` | **بدون پیش‌فرض** |
| `spring.datasource.username` | `${DB_USERNAME}` | بدون پیش‌فرض |
| `spring.datasource.password` | `${DB_PASSWORD}` | بدون پیش‌فرض |
| `spring.flyway.enabled` | `true` | مهاجرت‌ها در هر شروع اجرا می‌شوند |
| `logging.level.ir.ArkByte.hamyar` | `INFO` | |
| `spring.jpa.hibernate.ddl-auto` | `validate` | Hibernate فقط اسکیما را اعتبارسنجی می‌کند؛ Flyway تغییر می‌دهد |
| `spring.jpa.open-in-view` | `false` | mapperها به `@EntityGraph` تکیه دارند |
| `spring.data.web.pageable.max-page-size` | `100` | |
| `spring.data.web.pageable.default-page-size` | `20` | |
| `spring.servlet.multipart.max-file-size` | `10MB` | آپلود صدا |
| `spring.servlet.multipart.max-request-size` | `12MB` | |
| `hamyar.cors.allowed-origin` | `http://localhost:5173` **سپس** `${HAMYAR_CORS_ALLOWED_ORIGIN}` | مقدار مؤثر: متغیر محیطی، **بدون پیش‌فرض** |
| `hamyar.cors.allow-credentials` | `true` | `SecurityConfig` در برابر `*` همراه credentials خطا می‌دهد |
| `hamyar.time-zone` | `Asia/Tehran` | bean `ZoneId`؛ روزهای تقویمی، تولید اسلات |
| `hamyar.pricing.min-fee-toman` | `10000` | حداقل تعرفهٔ پزشک به تومان صحیح؛ از طریق `PricingProperties` خوانده می‌شود و در `DoctorPricingResponse.minFee` برمی‌گردد |
| `hamyar.pricing.max-fee-toman` | `10000000` | حداکثر تعرفهٔ پزشک به تومان صحیح؛ از طریق `PricingProperties` خوانده می‌شود و در `DoctorPricingResponse.maxFee` برمی‌گردد |
| `hamyar.appointment.payment-timeout-minutes` | `15` | مهلت پرداخت نوبت `PENDING_PAYMENT` به دقیقه؛ از طریق `AppointmentPaymentProperties` خوانده می‌شود و در `AppointmentPreviewResponse.paymentTimeoutMinutes` برمی‌گردد. باید مثبت باشد؛ مقدار صفر یا منفی هنگام راه‌اندازی خطا می‌دهد |
| `hamyar.appointment.payment-expiry.enabled` | `true` | فعال/غیرفعال‌کردن کامل Scheduler انقضای مهلت پرداخت؛ با `false` کامپوننت Scheduler ساخته نمی‌شود و هیچ job زمان‌بندی‌شده‌ای اجرا نمی‌شود. در `application.properties` تست به‌صورت پیش‌فرض `false` است تا تست‌ها اجرای خودکار نداشته باشند |
| `hamyar.appointment.payment-expiry.scan-interval-ms` | `30000` | فاصلهٔ `fixedDelay` اجرای Scheduler به میلی‌ثانیه؛ از طریق `AppointmentPaymentExpiryProperties` bind می‌شود و باید مثبت باشد؛ صفر یا منفی هنگام راه‌اندازی خطا می‌دهد |
| `hamyar.fallback-link.expiration-margin` | `${HAMYAR_FALLBACK_LINK_EXPIRATION_MARGIN:10m}` | حاشیهٔ انقضای لینک جایگزین مشترک پس از `appointment.endAt`؛ باید یک مدت مثبت باشد (`FallbackLinkProperties`) و مستقل از `hamyar.jaas.*` است |
| `hamyar.appointment.payment-expiry.batch-size` | `50` | حداکثر تعداد نوبت/پرداخت هر فاز در هر دور Scheduler؛ باید مثبت باشد؛ صفر یا منفی هنگام راه‌اندازی خطا می‌دهد |
| `spring.data.redis.host/port/password/database` | `${REDIS_*}` | بدون پیش‌فرض |
| `spring.jpa.show-sql` | فقط `dev=true`؛ `prod=false` | در تنظیمات مشترک خاموش است |
| `hamyar.auth.cookie-secure` / `cookie-same-site` | `dev=false/Lax`؛ `prod=true/Lax` | کوکی‌های نشست در همهٔ محیط‌ها `HttpOnly` هستند |
| `hamyar.auth.jwt-secret` | `${HAMYAR_AUTH_JWT_SECRET}` | در dev تهی مجاز، در prod کشنده |
| `server.error.include-message` | `never` | بدنه‌های خطا فقط از advice می‌آیند |
| `server.error.include-stacktrace` | `never` | |
| `server.forward-headers-strategy` | `native` | `Location`/redirect درست پشت پروکسی |
| `spring.mail.host` | `smtp.gmail.com` | مقدار ثابت، قابل بازنویسی با env/sysprop |
| `spring.mail.port` | `587` | |
| `spring.mail.username` | `${MAIL_USERNAME}` | بدون پیش‌فرض |
| `spring.mail.password` | `${MAIL_PASSWORD}` | بدون پیش‌فرض |

propertyهایی که با `@Value` خوانده می‌شوند اما در `application.properties` **نیستند** (همه در کد پیش‌فرض
دارند): `hamyar.auth.cookie-secure` (`false`)، `hamyar.auth.cookie-same-site` (`Lax`)،
`spring.mail.from` (تهی)، `hamyar.reminder.dispatch-interval-ms` (`60000`)،
`hamyar.reminder.dispatch-initial-delay-ms` (`60000`).

### متغیرهای محیطی الزامی

`DB_URL`، `DB_USERNAME`، `DB_PASSWORD`، `REDIS_HOST`، `REDIS_PORT`، `REDIS_PASSWORD`، `REDIS_DATABASE`،
`MAIL_USERNAME`، `MAIL_PASSWORD`، `HAMYAR_AUTH_JWT_SECRET`، `HAMYAR_CORS_ALLOWED_ORIGIN`.

نبودن هر یک، راه‌اندازی را در مرحلهٔ حل placeholder متوقف می‌کند (خطا نام placeholder را می‌گوید، مثلاً
`Could not resolve placeholder 'DB_URL'`).

## ۱۰.۴ پیکربندی beanها بر اساس موضوع

| موضوع | کلاس پیکربندی / کامپوننت | beanهای تعریف‌شده |
|---|---|---|
| رمزها | `common/config/PasswordConfig` | `PasswordEncoder` → `BCryptPasswordEncoder` |
| زمان | `common/config/TimeConfig` | `Clock.systemUTC()`، `ZoneId` از `hamyar.time-zone` |
| زمان‌بندی | `common/config/SchedulingConfig` | فعال‌سازی `@Scheduled` (یک job) |
| MVC | `common/config/WebConfig` | ثبت `SortWhitelistArgumentResolver` در موقعیت ۰ |
| امنیت | `common/security/SecurityConfig` | `JwtAuthenticationFilter`، `SecurityFilterChain`، `CorsConfigurationSource` |
| لینک جایگزین مشترک | `video/config/FallbackLinkConfig` | ثبت `FallbackLinkProperties` با پیشوند `hamyar.fallback-link` |
| مستندات API | `common/config/OpenApiConfig`، `ApiErrorResponsesCustomizer` | bean `OpenAPI`، پاسخ‌های خطای مشترک |
| انتقال ایمیل | `notification/email/MailConfig` | `JavaMailSender` (مشروط به `spring.mail.host`) |
| Audit | `audit/service/AuditService` | از `EntityManager`/`EntityManagerFactory` استفاده می‌کند، bean اختصاصی ندارد |
| بقیه | `@Service`، `@Component`، `@Repository` | اسکن کامپوننت زیر `ir.ArkByte.hamyar` |

تزریق وابستگی **همه‌جا با constructor** است — حتی یک `@Autowired` روی فیلد وجود ندارد. همین دلیل است که
یک وابستگی چرخه‌ای تصادفی در راه‌اندازی سریع شکست می‌خورد، نه اینکه بی‌صدا با تزریق فیلد حل شود.

## ۱۰.۵ پروفایل‌ها: چه هست و چه نیست
- فایل‌های `application.properties`، `application-dev.properties` و `application-prod.properties` در
  `src/main/resources` وجود دارند. فایل `src/test/resources/application.properties` در classpath تست جایگزین
  فایل پایه می‌شود و H2 را با `create-drop` و Flyway خاموش پیکربندی می‌کند.
- `spring.profiles.default=dev` تنظیمات `dev` را به‌صورت پیش‌فرض فعال می‌کند، از جمله `show-sql=true`:
  - `LoggingEmailNotificationSender` با `@Profile("!prod")` → در `dev` و در اجرای پیش‌فرض فعال است.
  - `JwtSecretGuard` با `@Profile("prod")` → غیرفعال است مگر `-Dspring.profiles.active=prod` (یا
    `SPRING_PROFILES_ACTIVE=prod`) داده شود.
- فعال‌سازی production با `SPRING_PROFILES_ACTIVE=prod` (Compose: `SPRING_PROFILES_ACTIVE=prod`)
  بارگذاری SMTP و guard کلید JWT را فعال می‌کند. `application-prod.properties` نیز `ddl-auto=validate`,
  `show-sql=false`, `cookie-secure=true`, `cookie-same-site=Lax` و logging در سطح `INFO` را اعمال می‌کند;
  کلیدهای دسترسی production باید از environment تأمین شوند، نه از فایل‌های properties.

## ۱۰.۶ ایرادهای پیکربندی که باید بدانید

این‌ها از خود فایل تأیید شده‌اند، نه سلیقهٔ سبک‌نویسی:

1. **`hamyar.cors.allowed-origin` دو بار اعلان شده است**؛ اعلان دوم پیش‌فرض ندارد، پس fallback
   localhost مرده است و برنامه بدون `HAMYAR_CORS_ALLOWED_ORIGIN` بالا نمی‌آید.
2. **`spring.mail.host` سخت‌کد** به `smtp.gmail.com` است. هر ارائه‌دهندهٔ دیگر به بازنویسی محیطی
   (`SPRING_MAIL_HOST`) نیاز دارد و منطق STARTTLS در `MailConfig` به پورت ۵۸۷ گره خورده است.
3. **`server.port` تنظیم نشده**، پس پیش‌فرض ۸۰۸۰ اعمال می‌شود و باید به‌ازای محیط بازنویسی شود (مثلاً
   `--server.port=`).
4. **بدون Actuator**، پس هیچ endpoint سلامت برای probe آمادگی دیتابیس، Redis یا ایمیل وجود ندارد.

## ۱۰.۷ اجرای محلی

```bash
# ۱. PostgreSQL 16 با btree_gist، Redis، و متغیرهای §۱۰.۳ در .env یا export‌شده
./mvnw spring-boot:run
```

برای یک اجرای یک‌بارمصرف بدون PostgreSQL باید هم Flyway و هم مهاجرت‌ها را بی‌اثر کنید، چون آن‌ها از
`btree_gist`، `EXCLUDE`، JSONB و plpgsql استفاده می‌کنند که H2 نمی‌تواند اجرا کند:

```bash
DB_URL='jdbc:h2:mem:hamyar;DB_CLOSE_DELAY=-1' DB_USERNAME=sa DB_PASSWORD= \
REDIS_HOST=localhost REDIS_PORT=6379 REDIS_PASSWORD= REDIS_DATABASE=0 \
MAIL_USERNAME=dev@example.com MAIL_PASSWORD=dev \
HAMYAR_AUTH_JWT_SECRET=dev-only-secret-key-0123456789abcdef \
HAMYAR_CORS_ALLOWED_ORIGIN=http://localhost:5173 \
./mvnw spring-boot:run \
  -Dspring-boot.run.arguments="--spring.flyway.enabled=false --spring.jpa.hibernate.ddl-auto=create-drop"
```

مجموعهٔ تست دقیقاً همین راهبرد H2 را به کار می‌برد (`src/test/resources/application.properties`) و همین
دلیل است که تریگرها و محدودیت‌های مخصوص PostgreSQL توسط تست‌ها پوشش داده نمی‌شوند.

## ۱۰.۸ پورت‌ها و URLها پس از اجرا

| URL | محتوا |
|---|---|
| `http://localhost:8080/v3/api-docs` | OpenAPI JSON |
| `http://localhost:8080/v3/api-docs.yaml` | OpenAPI YAML |
| `http://localhost:8080/swagger-ui/index.html` | Swagger UI |
| `http://localhost:8080/` | صفحهٔ ابزاری درون‌بسته (`src/main/resources/static/index.html`) |
| `http://localhost:8080/actuator/**` | **در دسترس نیست** (وابستگی Actuator وجود ندارد) |

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (تنظیمات `hamyar.jaas.*` و `compose.yaml`، پشتهٔ آمادهٔ `infra/jitsi` و نبود اتصال بک‌اند، تعداد واقعی jobها و نبود `Actuator`)، ب (پیکربندی هدف `HAMYAR_JITSI_*`، سلامت و لینک جایگزین) و ج (شکاف) اضافه شد.
- تصریح شد که پشتهٔ `Jitsi` در پروژهٔ جدا `hamyar-jitsi` است و فقط `jvb` با `UDP 10000` به شبکهٔ عمومی نیاز دارد.
- **به‌روزرسانی Phase 2:** پیکربندی واقعی `hamyar.fallback-link.expiration-margin` (پیش‌فرض `10m`، متغیر محیطی `HAMYAR_FALLBACK_LINK_EXPIRATION_MARGIN`، اعتبارسنجی مدت مثبت) و `FallbackLinkConfig` ثبت شد؛ تصریح شد که این تنظیم مستقل از `JaaS` است و هیچ اعتبارنامهٔ Google API وجود ندارد.
