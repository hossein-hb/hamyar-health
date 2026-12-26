# ۲. معماری کلی

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و اصطلاحات فنی، نام کلاس‌ها، مسیر `endpoint`ها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند. نمودارهای `Mermaid` و `ASCII` ذاتاً چپ‌به‌راست‌اند.

## الف) وضعیت فعلی (As-Is)

- سبک معماری همچنان **مونولیت ماژولار package-by-feature با برش سه‌لایه‌ای** است؛ پکیج‌های هم‌سطح فعلی شامل ماژول‌های قدیمی به‌همراه `video`، `assistant`، `payment`، `wallet` و `ticket` هستند.
- ماژول `video` پیاده‌سازی `JaaS` را دارد (`api/JaasWebhookController`، `config/JaasProperties`/`JaasConfig`، `domain/JaasWebhookEvent`/`JaasParticipantConnection`، `repository/`، `service/Jaas*` شامل `JaasTokenIssuer`، `JaasRoomService`، `JaasSignatureVerifier`، پردازش وب‌هوک و محاسبهٔ حضور). Phase 2 در همین ماژول `FallbackLinkConfig`/`FallbackLinkProperties` و `FallbackLinkService`/`GoogleMeetUrlValidator` را برای لینک جایگزین مشترک Google Meet اضافه کرده است؛ این جریان دستی و جداگانه از `JaaS` است.
- `appointment/service/SessionService` مستقیماً به `JaasProperties`، `JaasTokenIssuer` و `JaasRoomService` وابسته است و `doctor/service/MeetingUrlGenerator` نیز به `JaasProperties` وابسته است. در Phase 2، `appointment/api/FallbackLinkController` به `video/service/FallbackLinkService` وابسته شده و `FallbackLinkService` به `AppointmentRepository`/`VirtualSessionRepository` و نوع‌های `appointment` وابسته است؛ نتیجه: `appointment → video`، `doctor → video` و `video → appointment`/`doctor` (وابستگی حلقه‌ای در سطح ماژول).
- **لایهٔ انتزاع ارائه‌دهنده در کد فعلی وجود ندارد** و پیاده‌سازی‌ها `JaaS`-محور هستند. انتخاب ارائه‌دهنده، پایش سلامت، `failover` و `reconnect` وجود ندارند. لینک جایگزین مشترک فقط به‌صورت جریان دستی Google Meet توسط پزشک پیاده‌سازی شده است و آداپتور ارائه‌دهنده، بخشی از انتخاب خودکار یا `failover` نیست.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- لایهٔ `Provider Abstraction Layer` در ماژول `video` به‌صورت یک پورت (مشابه پورت‌های `SymptomAnalyzer`/`EmailNotificationSender`) با متدهای `createRoom`، `join`، `getStatus` و `healthCheck` اضافه می‌شود.
- `ProviderSelectionService` انتخاب را فقط در بک‌اند و با اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` انجام می‌دهد؛ انتخاب هم‌زمانی‌امن و در حد امکان idempotent است و روی `VirtualSession` ذخیره می‌شود.
- فرانت‌اند هرگز ارائه‌دهنده انتخاب یا `fallback` نمی‌کند؛ `SessionService` فقط به پورت و سرویس انتخاب وابسته می‌شود، نه به کلاس‌های `JaaS`.
- `failover` جریان رسانهٔ زنده را جابه‌جا نمی‌کند؛ هر دو طرف باید خارج و با دادهٔ جدید وارد شوند و بازیابی ارائه‌دهندهٔ بالاتر جلسهٔ فعال را خودکار تغییر نمی‌دهد.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود پورت و آداپتورهای ارائه‌دهنده (جریان دستی لینک جایگزین Phase 2 آداپتور نیست) | تعریف پورت در `video` و پیاده‌سازی `SelfHostedJitsiProvider`/`JaasProvider`/آداپتور آیندهٔ `FallbackLinkProvider` |
| وابستگی مستقیم `SessionService` به `JAAS` | تزریق پورت و `ProviderSelectionService` به‌جای کلاس‌های `Jaas*` |
| نبود سرویس انتخاب/سلامت | ساخت `ProviderSelectionService` با قفل ردیف جلسه و کش کوتاه `ProviderStatus` |
| نبود `healthCheck` | افزودن سلامت چهار سرویس `Jitsi` و سلامت اتصال/احراز/ساخت اتاق `JaaS` |

---

## ۲.۱ سبک معماری‌ای که واقعاً پیاده شده است

بهترین توصیف برای این بک‌اند، **مونولیت ماژولار با ماژول‌بندی بر اساس قابلیت (package-by-feature) و یک
برش سه‌لایه‌ای کلاسیک درون هر ماژول** است، به‌همراه یک لایهٔ نازک **ports-and-adapters** برای سه چیزی که
با دنیای بیرون صحبت می‌کنند (ایمیل، تبدیل گفتار به متن، تحلیل علائم).

این پروژه معماری Clean یا Hexagonal کتاب‌درسی **نیست** و ادعای آن را هم ندارد:

| سبک نامزد | حکم | شاهد |
|---|---|---|
| معماری لایه‌ای | **بله** و الگوی غالب است | هر پکیج قابلیت دارای `api` (کنترلر + DTO) → `service` → `repository` → `domain` است، با `mapper` در میانه. کنترلرها فقط سرویس را صدا می‌زنند؛ سرویس‌ها ریپازیتوری و mapper را؛ موجودیت‌ها هرگز از کنترلر بیرون نمی‌آیند. |
| مونولیت ماژولار | **بله** | یک اپلیکیشن Spring Boot، یک دیتابیس، یک deployable، اما کد بر اساس قابلیت کسب‌وکار گروه‌بندی شده است (`auth`، `user`، `doctor`، `appointment`، `reminder`، `notification`، `assessment`، `admin`، `location`، `audit`)، هرکدام با پکیج‌ها، موجودیت‌ها، ریپازیتوری‌ها و سرویس‌های خودش. |
| Domain-Driven Design | **تا حدی، فقط در واژگان** | واژگان دامنه وجود دارد (`Appointment`، `AvailabilitySlot`، `BookingProposal`، `Reminder`، `DoctorReview`، enumهایی مثل `AppointmentStatus`) و موجودیت‌ها چند invariant دارند (`Reminder.markNotificationSent`)، اما مدل عمدتاً **بی‌جان (anemic)** است: موجودیت‌ها getter/setter لومبوک‌اند و قواعد کسب‌وکار در سرویس‌ها زندگی می‌کنند. aggregate، value object یا domain event وجود ندارد. |
| Clean Architecture | **خیر** | کلاس‌های سرویس مستقیماً `org.springframework.stereotype.Service`، `@Transactional` و ریپازیتوری‌های Spring Data را import می‌کنند؛ کنترلرها HTTP را می‌شناسند (`ResponseEntity` و در یک مورد `HttpServletRequest` برای خواندن/نوشتن attribute و کوکی)؛ DTOها در `api.dto` داخل پکیج وب هستند. قاعدهٔ وابستگی درونی/بیرونی وجود ندارد. |
| Hexagonal | **جزئی، تنها سه پورت** | `SymptomAnalyzer`، `SpeechToTextClient`، `EmailNotificationSender` پورت‌های واقعی با آداپتورهای قابل تعویض هستند. بقیه (دیتابیس، Redis، HTTP) از طریق انتزاع‌های فریم‌ورک و بدون پورت استفاده می‌شوند. |
| CQRS / رویدادمحور | **خیر** | نوشتن و خواندن از همان سرویس‌ها و ریپازیتوری‌ها استفاده می‌کنند؛ event bus وجود ندارد. اثرهای بین‌ماژولی فراخوانی مستقیم متد هستند (`AppointmentService` → `ReminderService`، `NotificationService`). |

نتیجهٔ عملی: قاعده‌ای که هنگام افزودن کد باید رعایت کنید «حفظ وارونگی وابستگی» نیست، بلکه **«داخل برش
ماژول بمان و از mapper استفاده کن»** است — کنترلر → سرویس → ریپازیتوری، DTO ورودی و خروجی، هیچ موجودیتی
از لایهٔ سرویس بیرون نمی‌زند.

## ۲.۲ ساختار کلی

```
src/main/java/ir/ArkByte/hamyar/
├── HamyarApplication.java            نقطهٔ ورود، بارگذاری .env، اجرای Spring
├── common/                           عرضی، بدون قابلیت کسب‌وکار
│   ├── config/                       OpenAPI، رمزها، زمان‌بندی، زمان، MVC، مستندسازی خطا
│   ├── exception/                    سلسله‌مراتب ApiException، GlobalExceptionHandler، DTOهای خطا
│   ├── integration/                  پورت SpeechToTextClient + آداپتور not-configured
│   ├── mapper/                       PageMapper (Page → PageResponse)
│   ├── security/                     SecurityConfig، JwtAuthenticationFilter، guard، user directory
│   ├── util/                         Digits
│   └── web/                          HamyarPrincipal، PageResponse، resolver لیست سفید مرتب‌سازی
├── auth/                             ثبت‌نام، ورود، توکن‌ها، OTP، کوکی‌ها
├── user/                             حساب کاربر، تنظیمات، خروجی داده
├── doctor/                           کشف، پروفایل، دسترس‌پذیری
├── appointment/                      نوبت‌ها، جلسات، پیشنهادها، نظرات، خلاصه‌های به‌اشتراک‌گذاشته
├── reminder/                         یادآوری‌های نوبت، برنامهٔ روز، زمان‌بند ارسال
├── notification/                     فید درون‌برنامه‌ای + پورت/آداپتورها/قالب‌های ایمیل
├── assessment/                       تحلیل قاعده‌محور علائم + ارجاع
├── admin/                            تأیید، بازبینی، دادهٔ مرجع
├── location/                         استان/شهر/منطقه، آدرس ساخت‌یافته
├── audit/                            انتشار شناسهٔ عامل برای تریگرها
├── video/                            یکپارچه‌سازی ویدیو (`JaaS` امروز؛ زیرساخت `Jitsi` سلف‌هاست آماده)
└── ماژول‌های افزوده‌شده: assistant/، payment/، wallet/، ticket/
```

هر ماژول قابلیت همان شکل درونی را تکرار می‌کند:

```
<module>/
├── api/            کلاس‌های @RestController (+ api/dto/ رکوردهای request و response)
├── domain/         کلاس‌های @Entity و enumها
├── mapper/         کلاس‌های @Component دست‌نویس برای تبدیل موجودیت ↔ DTO
├── repository/     اینترفیس‌های Spring Data JPA
└── service/        منطق کسب‌وکار و مرزهای تراکنش با @Service
```

همهٔ ماژول‌ها هر پنج بخش را ندارند: `audit` فقط `domain`، `repository`، `service` دارد؛ `location` هیچ
`mapper` ندارد؛ `notification` دارای `email/` (آداپتورها) و `mapper/` است.

## ۲.۳ مسئولیت لایه‌ها و جهت وابستگی

```mermaid
flowchart TB
    subgraph Client["کلاینت‌ها"]
        FE["فرانت‌اند / Swagger UI / صفحهٔ ابزاری"]
    end

    subgraph Web["مرز HTTP و امنیت"]
        F["JwtAuthenticationFilter<br/>OncePerRequestFilter"]
        SC["SecurityFilterChain<br/>authorizeHttpRequests + CORS"]
        GEH["GlobalExceptionHandler<br/>@RestControllerAdvice"]
        LCA["LogoutCookieAdvice<br/>ResponseBodyAdvice"]
    end

    subgraph API["لایهٔ api"]
        C["@RestController<br/>۱۷ کنترلر، ۸۹ هندلر"]
        DTO["رکوردهای api.dto<br/>اعتبارسنجی + @Schema"]
    end

    subgraph SVC["لایهٔ service"]
        S["@Service<br/>۱۹ کلاس<br/>مرزهای @Transactional"]
        MAP["mapper به‌صورت @Component<br/>موجودیت به DTO، DTO به موجودیت"]
    end

    subgraph REPO["لایهٔ repository"]
        R["اینترفیس‌های Spring Data JPA<br/>۲۳ اینترفیس، JPQL، EntityGraph، قفل"]
    end

    subgraph DOM["لایهٔ domain"]
        E["کلاس‌های @Entity + enumها<br/>۲۴ موجودیت، اعتبارسنجی JPA"]
    end

    subgraph INFRA["زیرساخت"]
        PG[("PostgreSQL 16<br/>محدودیت‌ها + تریگرها")]
        RD[("Redis<br/>OTP، توکن‌ها")]
        SMTP["سرور SMTP"]
    end

    FE -->|"HTTP"| F
    F --> SC
    SC --> C
    C -->|"DTO درخواست"| S
    S --> MAP
    S --> R
    MAP --> E
    R --> E
    R --> PG
    S --> RD
    S -->|"NotificationService"| SMTP
    C -->|"DTO پاسخ"| FE
    GEH -.->|"پوشش خطا"| FE
    LCA -.->|"افزودن Set-Cookie به خطای خروج"| FE
```

خواندن فلش‌ها: **`api` به `service`، `service` به `repository`، `mapper` و `domain`، و `repository` به
`domain` وابسته است.** `domain` به هیچ‌چیز جز Jakarta Persistence/Validation و Lombok وابسته نیست.
`common` توسط همهٔ لایه‌ها استفاده می‌شود و `domain` هرگز به `common` وابسته نمی‌شود، مگر دو helper کوچک.

دو انحراف از قاعدهٔ لایه‌ای خالص، واقعی و آگاهانه است:

1. **کنترلرها گاهی مفهومی متعلق به یک ریپازیتوری را از طریق سرویس ماژول دیگر صدا می‌زنند.** مثلاً
   `DoctorController` وابستهٔ `AppointmentService` است (نه `AppointmentRepository`) — این هنوز از سرویس
   می‌گذرد.
2. **سرویس‌های یک ماژول در چند جا از ریپازیتوری ماژول دیگر استفاده می‌کنند**
   (`UserService` از `ReminderRepository`، `AppointmentRepository`، `AssessmentRepository`،
   `BookingProposalRepository` می‌خواند؛ `DoctorService` از `DoctorReviewRepository`). ماتریس کامل در
   [12-module-dependencies.md](12-module-dependencies.md) آمده است.

## ۲.۴ چرخهٔ اجرای درخواست HTTP (همان‌طور که پیاده شده است)

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت
    participant T as Tomcat (تعبیه‌شده)
    participant CF as فیلتر CORS
    participant JF as JwtAuthenticationFilter
    participant AC as FilterSecurityInterceptor
    participant MS as پروکسی امنیت متد
    participant CT as کنترلر
    participant SV as سرویس
    participant RP as ریپازیتوری
    participant DB as PostgreSQL

    C->>T: درخواست HTTP
    T->>CF: dispatch
    CF->>JF: همان‌مبدأ / مبدأ مجاز
    JF->>JF: خواندن Authorization: Bearer یا کوکی hamyar_access_token
    JF->>JF: JwtAccessTokenIssuer.verify (HS256، exp، iat، iss)
    JF->>JF: AccessTokenStore.isActive (Redis)
    JF->>JF: ActiveUserDirectory.isActive (کش ۳۰ ثانیه‌ای روی DB)
    JF->>AC: SecurityContext با HamyarPrincipal + ROLE_x
    AC->>AC: قواعد authorizeHttpRequests (پیشوندهای عمومی، در غیر این صورت authenticated)
    AC->>MS: @PreAuthorize روی متد/کلاس کنترلر
    MS->>CT: فراخوانی هندلر با DTO دارای @Valid و @AuthenticationPrincipal
    CT->>SV: فراخوانی متد سرویس (تراکنش اینجا شروع می‌شود)
    SV->>RP: query / قفل
    RP->>DB: SQL
    DB-->>RP: ردیف‌ها
    RP-->>SV: موجودیت‌ها
    SV->>SV: mapper موجودیت → DTO
    SV-->>CT: DTO پاسخ
    CT-->>C: ۲۰۰/۲۰۱/۲۰۴ + JSON (یا ErrorResponse از advice)
```

ویژگی‌های کلیدی:

- **بدون‌حالت (Stateless)**: `SessionCreationPolicy.STATELESS`؛ نه `HttpSession`، نه ذخیره‌سازی
  `SecurityContextRepository`.
- **فیلتر هرگز درخواست را رد نمی‌کند.** توکن نبودن یا نامعتبر بودن فقط درخواست را احراز هویت‌نشده
  باقی می‌گذارد؛ سپس قواعد مجوز `401 AUTH-002` (entry point) یا `403 AUTH-011` (امنیت متد →
  `AccessDeniedException` → advice) تولید می‌کنند.
- **مرز تراکنش، متد سرویس است**، نه کنترلر و نه ریپازیتوری. مقدار پیش‌فرض سطح کلاس در تقریباً همهٔ
  سرویس‌ها `@Transactional(readOnly = true)` است و متدهای تغییردهنده `@Transactional` دارند.
- **`open-in-view` خاموش است** (`spring.jpa.open-in-view=false`)، و همین دلیل استفادهٔ ریپازیتوری‌ها از
  `@EntityGraph` و ذکر «requires fetched: …» در mapperها است — لمس یک association تنبل بیرون از تراکنش
  شکست می‌خورد.
- **`AuthController` امروز هیچ `HttpServletResponse` تزریق نمی‌کند**: توکن‌ها به‌صورت `ResponseCookie`
  ساخته می‌شوند (`AuthCookieService.issue`/`cleared`) و کنترلر آن‌ها را به‌صورت هدر `Set-Cookie` روی
  `ResponseEntity` می‌گذارد. تنها استفادهٔ باقی‌مانده از `HttpServletResponse` در لایهٔ وب،
  `SecurityConfig` است که در `authenticationEntryPoint`/`accessDeniedHandler` بدنهٔ خطای ۴۰۱/۴۰۳ را
  می‌نویسد (چون هیچ کنترلری اجرا نشده است).

## ۲.۵ ماژول‌ها چگونه با هم حرف می‌زنند

هیچ event bus درون‌فرآیندی و هیچ facade مشترک «سرویس دامنه» وجود ندارد. سه سازوکار استفاده می‌شود:

1. **تزریق مستقیم constructor از سرویس ماژول دیگر.** `AppointmentService` متدهای
   `ReminderService.syncAppointmentReminder(...)`، `SessionService.openIfVirtual(...)`،
   `NotificationService.notifyAppointment(...)`، `AuditService.recordActor(...)` را صدا می‌زند.
2. **استفادهٔ مجدد از ریپازیتوری ماژول دیگر برای خواندنی که به use case فراخوان تعلق دارد.**
   `UserService.dataExport` مستقیماً یادآوری‌ها، نوبت‌ها، ارزیابی‌ها و پیشنهادها را می‌خواند.
3. **اثرهای سطح دیتابیس** که هیچ کد Java صریحاً ایجادشان نمی‌کند: تریگرهای audit روی `appointments`،
   `prescriptions`، `prescription_items`، `medical_documents`؛ محدودیت‌های exclusion دسترس‌پذیری؛
   ایندکس‌های یکتای جزئی.

نتیجه یک مونولیت با **کوپلینگ زمان کامپایل اما بدون واسطهٔ زمان اجرا** است: دنبال کردن در دیباگر آسان،
استخراج به سرویس‌های جدا در آینده سخت‌تر.

## ۲.۶ «پورت‌ها» کجا هستند

> **بازبینی:** پورت ویدیو (`createRoom`، `join`، `getStatus`، `healthCheck`) در کد فعلی **وجود ندارد** و در حالت هدف اضافه می‌شود.

| پورت | آداپتور(ها) | سازوکار انتخاب |
|---|---|---|
| `common/integration/SpeechToTextClient` | `NotConfiguredSpeechToTextClient` | تنها پیاده‌سازی؛ `IntegrationUnavailableException` پرتاب می‌کند |
| `assessment/service/SymptomAnalyzer` | `RuleBasedSymptomAnalyzer` | تنها پیاده‌سازی؛ یک آداپتور LLM آینده می‌تواند بدون تغییر `AssessmentService` اضافه شود |
| `notification/email/EmailNotificationSender` | `LoggingEmailNotificationSender`، `SmtpEmailNotificationSender` | `Logging…` با `@Profile("!prod")`؛ `Smtp…` با `@Primary` + `@ConditionalOnProperty(prefix="spring.mail", name="host")` |

این سه، تنها جاهایی هستند که «تعویض پیاده‌سازی بدون تغییر فراخوان» طراحی شده است. هر وابستگی زیرساختی
دیگر (Redis، JPA، انتقال SMTP) مستقیماً استفاده می‌شود.

## ۲.۷ نمودار معماری با مرزهای ماژول

> **یادداشت بازبینی:** در معماری هدف، یک پورت `VideoProvider` و سرویس `ProviderSelectionService` در ماژول `video` اضافه می‌شود و `appointment` فقط از طريق پورت با آنی صحبت می‌کند. جزئیات در [17-video-provider-architecture.md](17-video-provider-architecture.md).

```mermaid
flowchart LR
    subgraph Edge["لبه (کنترلرها)"]
        AUTHAPI["auth.api"]
        USERAPI["user.api"]
        DOCAPI["doctor.api"]
        APPAPI["appointment.api"]
        REMAPI["reminder.api"]
        NOTAPI["notification.api"]
        ASSAPI["assessment.api"]
        ADMAPI["admin.api"]
        LOCAPI["location.api"]
    end

    subgraph Core["سرویس‌های کسب‌وکار"]
        AUTHS["auth.service + auth.otp"]
        USERS["user.service"]
        DOCS["doctor.service"]
        APPS["appointment.service"]
        REMS["reminder.service"]
        NOTS["notification.service"]
        ASSS["assessment.service"]
        ADMS["admin.service"]
        LOCS["location.service"]
        AUDS["audit.service"]
    end

    subgraph Data["لایهٔ ماندگاری"]
        REPOS["ریپازیتوری‌های Spring Data"]
        ENT["۲۴ کلاس @Entity"]
        FLY["Flyway V1..V12"]
    end

    subgraph Ext["بیرونی"]
        REDIS[("Redis")]
        PG[("PostgreSQL")]
        MAIL["SMTP"]
    end

    AUTHAPI --> AUTHS
    USERAPI --> USERS
    DOCAPI --> DOCS
    DOCAPI --> APPS
    APPAPI --> APPS
    REMAPI --> REMS
    NOTAPI --> NOTS
    ASSAPI --> ASSS
    ADMAPI --> ADMS
    LOCAPI --> LOCS

    AUTHS --> USERS
    AUTHS --> DOCS
    AUTHS --> NOTS
    AUTHS --> AUDS
    AUTHS --> LOCS
    AUTHS --> REDIS
    USERS --> REMS
    USERS --> NOTS
    APPS --> REMS
    APPS --> NOTS
    APPS --> DOCS
    APPS --> AUDS
    ASSS --> APPS
    ASSS --> DOCS
    ADMS --> DOCS
    ADMS --> NOTS
    ADMS --> AUDS

    AUTHS --> REPOS
    USERS --> REPOS
    DOCS --> REPOS
    APPS --> REPOS
    REMS --> REPOS
    NOTS --> REPOS
    ASSS --> REPOS
    ADMS --> REPOS
    LOCS --> REPOS
    REPOS --> ENT
    ENT --> PG
    FLY --> PG
    NOTS --> MAIL
```

> نکته: حلقهٔ `appointment ↔ doctor` در این نمودار نشان داده نشده است تا خوانایی حفظ شود؛ وجود آن در
> [12-module-dependencies.md](12-module-dependencies.md) توضیح داده شده است (چرخهٔ سطح کلاس، نه چرخهٔ
> bean).

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (وضعیت فعلی ماژول `video` و وابستگی مستقیم به `JaaS`)، ب (پورت ارائه‌دهنده/انتخاب متمرکز) و ج (شکاف) اضافه شد.
- ماژول‌های `video`، `assistant`، `payment`، `wallet` و `ticket` به درخت ساختار افزوده شدند.
- تصریح شد که پورت ویدیو و `ProviderSelectionService` در کد فعلی وجود ندارند و در حالت هدف اضافه می‌شوند.
- **به‌روزرسانی Phase 2:** جریان دستی لینک جایگزین مشترک Google Meet و کلاس‌های `FallbackLinkController`/`FallbackLinkService`/`GoogleMeetUrlValidator`/`FallbackLinkProperties` در وضعیت فعلی ثبت شد؛ تصریح شد که این جریان آداپتور ارائه‌دهنده یا انتخاب خودکار نیست.
