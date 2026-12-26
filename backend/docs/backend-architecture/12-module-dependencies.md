# ۱۲. وابستگی‌های بین‌ماژولی

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام ماژول‌ها، کلاس‌ها و متدها داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند. ماتریس و نمودارها ذاتاً چپ‌به‌راست‌اند.

## الف) وضعیت فعلی (As-Is)

- ماتریس بخش ۱۲.۱ ماژول ویدیو و ماژول‌های جدیدتر (`assistant`، `payment`، `wallet`، `ticket`) را ندارد. وابستگی‌های واقعی ویدیو در کد فعلی:
  - `appointment → video`: `SessionService` به `JaasProperties`، `JaasTokenIssuer`، `JaasRoomService` و `SignedJaasToken` وابسته است؛ `AttendanceReportService` به `JaasAttendanceService`، `JaasWebhookProcessingStateService` و DTOهای حضور وابسته است؛ در Phase 2، `FallbackLinkController` به `FallbackLinkService` وابسته است.
  - `doctor → video`: `MeetingUrlGenerator` به `JaasProperties` وابسته است.
  - `video → appointment`: `JaasRoomService` و `JaasRoomBindingResolver`/`VirtualSessionRepository` به `VirtualSession`، `Appointment`، `VirtualSessionRepository` و `AppointmentStatus`/`ConsultationType` وابسته‌اند؛ `JaasAttendanceService` نیز به `VirtualSessionRepository` و `Appointment` نیاز دارد؛ در Phase 2، `FallbackLinkService` به `AppointmentRepository`، `VirtualSessionRepository`، `Appointment`، `AppointmentStatus`، `ConsultationType`، `VirtualSession` و DTOهای `FallbackLinkRequest`/`FallbackLinkResponse` وابسته است.
  - `video → doctor`: `JaasRoomService`، `JaasRoomBindingResolver` و `JaasWebhookProcessingStateService` از `MeetingUrlGenerator` استفاده می‌کنند.
  - `video → user/notification`: در کد فعلی ویدیو به `User`/`RoleName` برای تشخیص هویت شرکت‌کننده (`JaasParticipantIdentityResolver`) وابسته است؛ به `notification` وابسته نیست.
- **در کد فعلی وجود ندارد:** پورت مشترک ارائه‌دهنده که وابستگی مستقیم `appointment`/`doctor` به `JaaS` را قطع کند، و ماژول/کلاس مستقل یا آداپتور برای `Jitsi` سلف‌هاست. جریان دستی لینک جایگزین مشترک Google Meet وجود دارد اما آداپتور ارائه‌دهنده نیست و به Google API وابسته نیست؛ کلاس‌های آن در `video` و `appointment` هستند و وابستگی مستقیم `appointment → video` را حفظ می‌کنند.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- `appointment` و `doctor` فقط به پورت `VideoProvider` و `ProviderSelectionService` در ماژول `video` وابسته می‌شوند؛ آداپتورهای `SelfHostedJitsiProvider`، `JaasProvider` و `FallbackLinkProvider` جزئیات ارائه‌دهنده را پنهان می‌کنند.
- `video` می‌تواند برای `healthCheck` به سرویس‌های سلامت/پیکربندی وابسته باشد، اما نباید فرانت‌اند یا منطق انتخاب در لایه‌ای دیگر داشته باشد. انتخاب فقط در بک‌اند و در `ProviderSelectionService` متمرکز است.
- وابستگی مستقیم `MeetingUrlGenerator` به `JaasProperties` در حالت هدف به پورت/مدیریت اتاق منتقل می‌شود تا وابستگی `doctor → JaaS` حذف شود.
- چرخهٔ `appointment ↔ video` در سطح ماژول می‌تواند باقی بماند، اما باید مثل چرخه‌های فعلی فقط بین کلاس‌ها باشد و هیچ چرخهٔ constructor-injection نسازد.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| وابستگی مستقیم `appointment`/`doctor` به `Jaas*` | انتقال به پشت پورت `VideoProvider` |
| نبود آداپتور `Jitsi` سلف‌هاست و آداپتور ارائه‌دهنده برای `FALLBACK_LINK` (جریان دستی Phase 2 آداپتور نیست) | افزودن پیاده‌سازی‌ها در ماژول `video` در فازهای آینده |
| ماتریس قدیمی بدون `video`/`payment`/`wallet`/`ticket` | تکمیل ماتریس و بررسی چرخه‌های جدید |

---

## ۱۲.۱ ماتریس سطح ماژول

سطرها به ستون‌ها وابسته‌اند (خوانده‌شده از importها و امضای constructorها).

| ↓ وابسته به → | user | doctor | appointment | reminder | notification | assessment | admin | location | audit | auth | common |
|---|---|---|---|---|---|---|---|---|---|---|---|
| **auth** | ✔ | ✔ | — | — | ✔ | — | — | ✔ | ✔ | — | ✔ |
| **user** | — | ✔ | ✔ | ✔ | ✔ | ✔ | — | — | ✔ | — | ✔ |
| **doctor** | ✔ | — | ✔ | — | — | — | — | ✔ | — | — | ✔ |
| **appointment** | ✔ | ✔ | — | ✔ | ✔ | ✔ | — | — | ✔ | — | ✔ |
| **reminder** | ✔ | — | ✔ | — | ✔ | — | — | — | — | — | ✔ |
| **notification** | ✔ | — | — | — | — | — | — | — | — | — | ✔ |
| **assessment** | ✔ | ✔ | ✔ | — | — | — | — | — | ✔ | — | ✔ |
| **admin** | ✔ | ✔ | ✔ | — | ✔ | — | — | — | ✔ | — | ✔ |
| **location** | — | ✔ | — | — | — | — | — | — | — | — | ✔ |
| **audit** | — | — | — | — | — | — | — | — | — | — | — |
| **common** | ✔ | — | — | — | — | — | — | — | — | ✔ | — |

`audit` و `location` تقریباً برگ هستند؛ `auth` و `user` سنگین‌ترین مصرف‌کننده‌ها؛ `common` به `auth` و
`user` وابسته است که تنها وارونگی طراحی است (§۱۲.۴).

## ۱۲.۲ یال‌های واقعی سطح کلاس

**auth → user**
`AuthService` → `UserRepository`، `RoleRepository`، `UserPreferenceRepository`، `RefreshTokenRepository`؛
`User`، `Role`، `UserPreference`، `RefreshToken`.
`AuthMapper` → `UserMapper`، `User`، `UserPreference`.

**auth → doctor**
`AuthService` → `DoctorRepository`، `SpecialtyRepository`، `Doctor`، `DoctorVerificationStatus`،
`Specialty`؛ `AuthMapper.toNewDoctor`.

**auth → notification**
`OtpService` → `NotificationService.sendOtp`.

**auth → location / audit**
`AuthService` → `AddressService.apply/syncCoordinates`؛ `AuditService.recordActor`.

**user → reminder**
`UserService` → `ReminderService.realignAppointmentReminders`، `ReminderRepository`، `ReminderMapper`،
`ReminderResponse`.

**user → appointment**
`UserService` → `AppointmentRepository`، `BookingProposalRepository`، `AppointmentMapper`،
`AppointmentSummaryResponse`، `BookingProposalResponse`.

**user → assessment / notification / doctor / audit**
`AiAssessmentRepository`، `AssessmentMapper`، `AssessmentMessages`؛ `NotificationService.export`؛
`DoctorRepository`؛ `AuditService`.

**doctor → appointment**
`DoctorService` → `DoctorReviewRepository.summarizeApproved`؛
`AvailabilitySlotService` → `AppointmentRepository.existsBySlotIdAndStatusIn`، `existsBySlotId`؛
`DoctorController` → `AppointmentService.listForDoctor`.

**doctor → location**
`DoctorService` / `AuthService` → `AddressService`؛ `Doctor.address` از نوع `location.domain.Address` است.

**appointment → doctor**
`AppointmentService`، `BookingProposalService`، استفاده از `AvailabilitySlotRepository`،
`DoctorRepository`، `SlotTypes`، `MeetingUrlGenerator`، `AvailabilitySlot`، `Doctor`،
`SlotSessionType`.

**appointment → reminder**
`AppointmentService` → `ReminderService.syncAppointmentReminder/cancelAppointmentReminders`، `Reminder`.

**appointment → notification / assessment / audit / user**
`NotificationService`، `NotificationType`، `NotificationEntityType`؛ `AiAssessmentRepository`،
`AiAssessment`؛ `AuditService`؛ `User`، `UserRepository`.

**reminder → appointment**
`ReminderService` → `AppointmentRepository`، `AppointmentMapper`، `Appointment`، `AppointmentStatus`؛
`Reminder.appointment` از نوع `appointment.domain.Appointment` است.

**reminder → user / notification**
`User`، `UserRepository`، `UserPreference`، `UserPreferenceRepository`؛
`NotificationService.notifyReminder`.

**assessment → appointment**
`AssessmentService` → `BookingProposalService.createFromAssessment`، `BookingProposalResponse`،
`ConsultationType`؛ `AssessmentService.book`.

**admin → doctor / appointment / notification / user / audit**
`DoctorRepository`، `SpecialtyRepository`، `DoctorMapper`، `Doctor`، `DoctorVerificationStatus`؛
`DoctorReviewRepository`، `DoctorReview`؛ `NotificationService`؛ `UserRepository`، `UserMapper`؛
`AuditService`.

**location → doctor**
`LocationService` → `DoctorRepository.findDistrictsOfVerifiedDoctors`؛
`AddressService.apply(Doctor, AddressRequest)`.

**common → auth / user**
`SecurityConfig` و `JwtAuthenticationFilter` → `JwtAccessTokenIssuer`، `AccessTokenStore`،
`AuthCookieService`؛ `ActiveUserDirectory` → `UserRepository`.

## ۱۲.۳ استفادهٔ بین‌ماژولی از ریپازیتوری

```mermaid
flowchart LR
    subgraph Owned["مالک ریپازیتوری"]
        UR["UserRepository<br/>(user)"]
        AR["AppointmentRepository<br/>(appointment)"]
        REMR["ReminderRepository<br/>(reminder)"]
        DRR["DoctorReviewRepository<br/>(appointment)"]
        AVR["AvailabilitySlotRepository<br/>(doctor)"]
        AIR["AiAssessmentRepository<br/>(assessment)"]
        BPR["BookingProposalRepository<br/>(appointment)"]
        DR["DoctorRepository<br/>(doctor)"]
    end

    US["UserService"] --> UR
    US --> AR
    US --> REMR
    US --> AIR
    US --> BPR
    US --> DR
    DS["DoctorService"] --> DRR
    ASS["AvailabilitySlotService"] --> AVR
    ASS --> AR
    APS["AppointmentService"] --> AR
    APS --> AVR
    APS --> AIR
    APS --> DR
    BPS["BookingProposalService"] --> BPR
    BPS --> AVR
    BPS --> DR
    BPS --> AR
    RS["ReminderService"] --> REMR
    RS --> AR
    ANS["AdminService"] --> DR
    ANS --> DRR
    LS["LocationService"] --> DR
    AUDS["ActiveUserDirectory (common)"] --> UR
```

| مصرف‌کننده | ریپازیتوری بیگانه | چرا این‌طور شده | هزینه |
|---|---|---|---|
| `UserService` | `AppointmentRepository`، `BookingProposalRepository`، `AiAssessmentRepository`، `ReminderRepository`، `DoctorRepository` | خروجی داده و تصمیم حذف به «هر چیز متعلق به این کاربر» نیاز دارند | `user` ماندگاری پنج ماژول دیگر را می‌شناسد |
| `DoctorService` | `DoctorReviewRepository` | امتیاز در هر projection پزشک لازم است | `doctor` به یک ریپازیتوری `appointment` وابسته است |
| `AvailabilitySlotService` | `AppointmentRepository` | آزاد/ارجاع‌دار بودن اسلات واقعیتی از جنس نوبت است | همان |
| `ReminderService` | `AppointmentRepository` | یادآوری نوبت و برنامهٔ روزانه | `reminder` وضعیت نوبت را می‌خواند |
| `LocationService` | `DoctorRepository` | مناطق از پزشکان تأییدشده مشتق می‌شوند | جغرافیا پزشکان را می‌شناسد |
| `BookingProposalService` | `AvailabilitySlotRepository`، `DoctorRepository`، `AppointmentRepository` | اعتبارسنجی پیشنهاد آینهٔ رزرو است | انتظار می‌رود (به‌هرحال `AppointmentService.book` را صدا می‌زند) |
| `ActiveUserDirectory` | `UserRepository` | فیلتر باید بداند حساب فعال است | `common` به سمت `user` اشاره می‌کند |

## ۱۲.۴ تحلیل چرخه

**چرخه‌های نمودار ماژولی (واقعی):**

- `appointment ↔ doctor` — `DoctorController` → `AppointmentService`، و
  `AppointmentService`/`AvailabilitySlotService` → `DoctorRepository`/`AvailabilitySlotRepository`.
- `appointment ↔ reminder` — `AppointmentService` → `ReminderService`، و `ReminderService` →
  `AppointmentRepository`/`AppointmentMapper`.
- `assessment ↔ appointment` — `AssessmentService` → `BookingProposalService`، و
  `AppointmentService`/`BookingProposalService` → `AiAssessmentRepository`.
- `user ↔ reminder` — `UserService` → `ReminderService`، و `ReminderService` → `UserRepository`.
- `common ↔ auth/user` — `common.security` → کلاس‌های توکن `auth` و `UserRepository`.

**چرخهٔ نمودار bean: هیچ.** بالا آمدن موفق برنامه این را اثبات می‌کند: تزریق constructor اسپرینگ روی
چرخه سریع شکست می‌خورد و هیچ `@Lazy` یا `@Autowired(required=false)` برای شکستن چرخه استفاده نشده است.
به‌طور مشخص:

- `ReminderService` وابستهٔ `AppointmentService` **نیست** (از `AppointmentRepository` و
  `AppointmentMapper` استفاده می‌کند) و همین `appointment ↔ reminder` را در سطح bean می‌شکند.
- `DoctorService` وابستهٔ `AppointmentService` **نیست** (فقط `DoctorController` هست) و همین
  `doctor ↔ appointment` را می‌شکند.
- `BookingProposalService` وابستهٔ `AppointmentService` است؛ `AppointmentService` وابستهٔ
  `BookingProposalService` **نیست**، پس `assessment → appointment` در سطح bean یک‌طرفه است.

پس چرخه‌های ماژولی زمان-کامپایل هستند (درخت پکیج مشترک، نوع‌های مشترک)، نه چرخهٔ مقداردهی زمان اجرا.

## ۱۲.۵ اشیای دامنهٔ مشترک

| نوع | مالک | مصرف‌کننده |
|---|---|---|
| `User` | `user` | auth، doctor، appointment، reminder، notification، assessment |
| `Doctor` | `doctor` | appointment، admin، location، assessment (فقط از طریق تخصص) |
| `Specialty` | `doctor` | auth (ثبت‌نام پزشک)، assessment، admin، پیشنهادهای نوبت |
| `AvailabilitySlot` | `doctor` | appointment (رزرو، پیشنهادها)، reminder (غیرمستقیم از طریق نوبت‌ها) |
| `Appointment` | `appointment` | reminder، assessment (پیوند)، user (خروجی داده) |
| `AiAssessment` | `assessment` | appointment (پیوند + خلاصهٔ به‌اشتراک‌گذاشته)، user (خروجی داده) |
| `Address` / `City` / `Province` | `location` | doctor (پروفایل)، auth (ثبت‌نام پزشک) |
| استفادهٔ مجدد DTO | — | `AppointmentSummaryResponse` توسط `appointment` تولید و توسط `doctor` (برنامه) و `user` (خروجی) مصرف می‌شود؛ `BookingProposalResponse` توسط `appointment` و `assessment`؛ `SpecialtyResponse` توسط `doctor` و `admin`؛ `UserSummaryResponse` توسط `user` و `admin` |

## ۱۲.۶ مشکلات کوپلینگ که باید بدانید

از کد تأیید شده (نه حدس):

1. **`UserService` گسترده‌ترین سرویس است**: وابستگی‌های constructor آن به doctor، appointment،
   assessment، reminder، notification و audit می‌رسد. هر تغییری در ماندگاری نوبت/ارزیابی/یادآوری، این
   ماژول را لمس می‌کند.
2. **نوع‌های موجودیت از مرز ماژول در امضای متد عبور می‌کنند**، مثلاً
   `AddressService.apply(ir.ArkByte.hamyar.doctor.domain.Doctor, AddressRequest)` — یک سرویس `location`
   موجودیت `doctor` را می‌گیرد، پس `location` بدون جابه‌جایی یا انتزاع `Doctor` قابل استخراج نیست. همین
   دربارهٔ `NotificationService.notify(User, …)` و `ReminderService.syncAppointmentReminder(Appointment)`
   صادق است.
3. **`common` بدون وابستگی نیست.** `common.security` از `auth` و `user` import می‌کند، پس `common` به‌عنوان
   کتابخانهٔ مستقل قابل استفادهٔ مجدد نیست و تغییری در `JwtAccessTokenIssuer` به سیم‌کشی امنیتی سرریز
   می‌کند.
4. **DTOها بین ماژول‌ها به اشتراک گذاشته می‌شوند** (`AppointmentSummaryResponse` در `user` و `doctor`)، پس
   تغییر شکل پاسخ چند مصرف‌کننده دارد، هرچند endpoint در یک ماژول زندگی می‌کند.
5. **`BookingProposalService` اعتبارسنجی رزرو را تکرار می‌کند** (باز/آینده/آزاد بودن اسلات، سازگاری نوع)
   به‌جای فراخوانی یک اعتبارسنج مشترک؛ قواعد مرجع در `AppointmentService` هستند. دو جا باید هم‌زمان
   نگهداری شوند.
6. **`AuditService` روی غیر PostgreSQL بی‌صدا no-op است** — برای تست‌های H2 درست است، اما یعنی یک dialect
   بدپیکربندی‌شده در production انتساب عامل را بدون هیچ خطایی متوقف می‌کند.

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (وابستگی‌های واقعی `appointment ↔ video` و `doctor → video`)، ب (کاهش کوپلینگ با پورت و سرویس انتخاب) و ج (شکاف) اضافه شد.
- وابستگی `video → user` برای تشخیص هویت و وابستگی `AttendanceReportService → video` ثبت شد.
- **به‌روزرسانی Phase 2:** وابستگی `appointment → video` از مسیر `FallbackLinkController → FallbackLinkService` و وابستگی `video → appointment` از مسیر `FallbackLinkService` به ریپازیتوری‌ها/دامنهٔ `appointment` ثبت شد؛ تصریح شد که جریان دستی لینک جایگزین آداپتور ارائه‌دهنده یا وابسته به Google API نیست.
