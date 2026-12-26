# ۱۳. مدیریت خطا و اعتبارسنجی

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام استثناها، کدهای خطا، مسیر `endpoint`ها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند.

## الف) وضعیت فعلی (As-Is)

- خطاهای ویدیوی فعلی و کد تولیدکننده:

| وضعیت | کد | استثنا / محل | نمونه در ویدیو |
|---|---|---|---|
| `403` | `AUTH-011` | `ForbiddenOperationException` | عدم مجوز نقش یا دسترسی |
| `404` | `RES-001` | `ResourceNotFoundException` | مالکیت نوبت در `SessionService` با `findByIdForParty` |
| `403` | `AUTH-012` | `SessionWindowException` | بیرون از پنجرهٔ ۱۵ دقیقه‌ای پیش/پس از نوبت در `SessionService.session` |
| `409` | `BIZ-004` | `ConflictException.invalidState` | نوبت لغو/تکمیل‌شده یا نامعتبر |
| `422` | `BIZ-010` | `BusinessRuleViolationException` | نوبت حضوری، یا `PUT /session/link` با `JaaS` فعال |
| `503` | `SRV-002` | `IntegrationUnavailableException` | نبود `JAAS_WEBHOOK_SECRET` (فقط وب‌هوک `POST /webhooks/jaas`)؛ `JAAS_ENABLED=false` در `GET /session` پاسخ `503` نمی‌دهد و `200` با `joinUrl`/`meeting` تهی می‌دهد |
| `401` | `AUTH-013` | `InvalidWebhookSignatureException` | امضای نامعتبر، بدون هدر یا زمان کهنه/آینده (`JaasSignatureVerifier`) |
| `400` | `VAL-001` | `InvalidWebhookPayloadException` | بدنهٔ وب‌هوک خوانا نیست یا فیلد لازم ندارد |
| `413` | `VAL-003` | `PayloadTooLargeException` | بدنهٔ وب‌هوک بیش از ۱۰۰KB |
| `415` | `VAL-002` | `HttpMediaTypeNotSupportedException` | نوع محتوا `application/json` نیست |

- نگاشت خطاهای لینک جایگزین مشترک Phase 2 (جریان دستی Google Meet): `GET /appointments/{id}/session/fallback-link` برای نبود توکن `401 AUTH-002`، برای نبود نوبت/نشست/لینک یا نبود مالکیت/طرف نبودن `404 RES-001`، برای وضعیت نامجاز `409 BIZ-004` و برای نوبت حضوری یا لینک منقضی `422 BIZ-010` برمی‌گرداند. `PUT /appointments/{id}/session/fallback-link` برای نبود توکن `401 AUTH-002`، برای نقش غیرپزشک `403 AUTH-011`، برای نبود نوبت/نشست/مالکیت پزشک `404 RES-001`، برای وضعیت نامجاز یا وجود لینک معتبر متفاوت `409 BIZ-004`، برای نشانی نامعتبر `422 VAL-010` روی فیلد `url` و برای نوبت حضوری یا زمان در/پس از `appointment.endAt` مقدار `422 BIZ-010` برمی‌گرداند.
- `InvalidWebhookSignatureException` و `InvalidWebhookPayloadException` و `PayloadTooLargeException` در جدول سلسله‌مراتب قدیمی فصل نیامده‌اند (در کد فعلی وجود دارند). **در کد فعلی وجود ندارد:** کد اختصاصی برای «ارائه‌دهندهٔ در دسترس نیست» یا «اتصال مجدد مجاز نیست». «لینک جایگزین منقضی شد» کد اختصاصی ندارد و در جریان دستی Phase 2 با `422 BIZ-010` گزارش می‌شود.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- کدهای خطای فعلی حفظ می‌شوند (هیچ تغییر شکستنی). خطاهای جدید باید از همان الگوی `ApiException` با کد پایدار و ترجیحاً `503 SRV-002` برای «هیچ ارائه‌دهندهٔ سالمی نیست» و `422 BIZ-010` یا کد جدید برای «اتصال مجدد در این وضعیت ممکن نیست» استفاده کنند. جریان دستی فعلی لینک جایگزین از کدهای موجود استفاده می‌کند (انقضا `422 BIZ-010`) و آداپتور/انتخاب خودکار آینده نباید قرارداد فعلی را بشکند.
- ورود خارج از نوبت/نقش نامجاز باید مثل فعلی `403 AUTH-011`/`401` باشد؛ کنترل مجوز پیش از هر پاسخ حاوی لینک جایگزین یا توکن است.
- خطاهای وب‌هوک هر ارائه‌دهنده باید امضای نامعتبر را رد کند (`401`) و هرگز راز یا محتوای حساس را در بدنهٔ خطا/لاگ افشا نکند.
- خطاهای گذرای سلامت/`healthCheck` باید به `ProviderStatus` و `failover` ترجمه شوند، نه به استثنای مدیریت‌نشده یا صفحهٔ ۵۰۰.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود خطاهای چند‌ارائه‌دهنده (سلامت/انتخاب)؛ جریان دستی لینک جایگزین از کدهای موجود استفاده می‌کند | افزودن کد و استثنای متناسب در `ErrorCodes` و `GlobalExceptionHandler` در فازهای آینده |
| جدول قدیمی ناقص | افزودن `InvalidWebhookSignatureException`، `InvalidWebhookPayloadException`، `PayloadTooLargeException` |
| نبود ترجمهٔ سلامت به خطا | تضمین پاسخ‌های کنترل‌شده در نبود ارائه‌دهنده و در `reconnect` |

---

## ۱۳.۱ قرارداد خطا

هر شکستی که برنامه تولید می‌کند (نه خود کانتینر servlet) این بدنه را دارد:

```json
{
  "timestamp": "2026-11-28T09:15:22.418Z",
  "status": 422,
  "code": "VAL-010",
  "message": "اطلاعات ارسالی معتبر نیست",
  "fieldErrors": [
    { "field": "email", "message": "must be a well-formed email address" }
  ]
}
```

- `timestamp` — `Instant.now()` در لحظهٔ مدیریت (نکته: این یکی از `Instant.now()` استفاده می‌کند، نه
  `Clock` تزریق‌شده).
- `status` — همان کد وضعیت HTTP به‌صورت عددی.
- `code` — کد پایدار ماشین‌خوان از `ErrorCodes`.
- `message` — یک جملهٔ فارسی برای کاربر؛ فرانت‌اند آن را نشان می‌دهد.
- `fieldErrors` — برای شکست‌های غیر اعتبارسنجی فهرست تهی (در عمل هرگز `null` نیست، چون هر هندلر `List.of()`
  می‌فرستد).

هیچ RFC 7807 `ProblemDetail`، هیچ trace id، هیچ فیلد path و هیچ نام کلاس استثنا وجود ندارد (تنظیم‌های
سطح کانتینر `server.error.include-message=never` و `server.error.include-stacktrace=never` پاسخ‌های
Whitelabel را هم تمیز نگه می‌دارند).

## ۱۳.۲ سلسله‌مراتب استثناها

`ApiException` (abstract `RuntimeException`) حامل `HttpStatus status` و `String code` است. زیرکلاس‌ها فقط
همان دو مقدار را تثبیت می‌کنند.

```mermaid
classDiagram
    RuntimeException <|-- ApiException
    ApiException <|-- InvalidCredentialsException
    ApiException <|-- InvalidTokenException
    ApiException <|-- AccountLockedException
    ApiException <|-- AccountDisabledException
    ApiException <|-- ForbiddenOperationException
    ApiException <|-- SessionWindowException
    ApiException <|-- ResourceNotFoundException
    ApiException <|-- ConflictException
    ApiException <|-- BusinessRuleViolationException
    ApiException <|-- InvalidSortPropertyException
    ApiException <|-- IntegrationUnavailableException
    ApiException <|-- NotificationDeliveryException
    class ApiException {
        +HttpStatus getStatus()
        +String getCode()
    }
    class ConflictException {
        +duplicate(msg)
        +slotTaken()
        +overlap(msg)
        +invalidState(msg)
    }
```

| استثنا | وضعیت | کد | محرک معمول |
|---|---|---|---|
| `InvalidCredentialsException` | ۴۰۱ | `AUTH-001` | رمز اشتباه در ورود یا تغییر رمز |
| `InvalidTokenException` | ۴۰۱ | `AUTH-002` | عدم تطابق/انقضای OTP، توکن تمدید بد، signup token بد، نبود توکن در تمدید |
| `AccountLockedException` | ۴۰۱ | `AUTH-003` | ۵ ورود ناموفق، یا تمدید در حالت قفل |
| `AccountDisabledException` | ۴۰۱ | `AUTH-004` | `is_active=false`، یا پروفایل پزشک `VERIFIED` نبودن در ورود |
| `ForbiddenOperationException` | ۴۰۳ | `AUTH-011` | پزشک تأییدنشده در انتشار اسلات؛ خلاصهٔ بیمار به‌اشتراک‌گذاشته‌نشده |
| `SessionWindowException` | ۴۰۳ | `AUTH-012` | درخواست لینک ورود پیش از `startAt − 15 min` یا پس از `endAt` |
| `ResourceNotFoundException` | ۴۰۴ | `RES-001` | «پیدا نشد» **و** «مال تو نیست» (آگاهانه) |
| `ConflictException` | ۴۰۹ | `BIZ-001` | ایمیل/کد ملی/شماره نظام/نام تخصص/نظر تکراری |
| `ConflictException.slotTaken` | ۴۰۹ | `BIZ-002` | اسلات قبلاً نوبت فعال دارد |
| `ConflictException.overlap` | ۴۰۹ | `BIZ-003` | اسلات باز هم‌پوشان، یا هم‌پوشانی بیمار |
| `ConflictException.invalidState` | ۴۰۹ | `BIZ-004` | انتقال غیرمجاز (ویرایش پیش‌نویس، اسلات دارای نوبت، قبلاً تأییدشده، …) |
| `BusinessRuleViolationException` | ۴۲۲ | `BIZ-010` | زمان گذشته، اسلات بسته، نوع جلسهٔ ناسازگار، ارزیابی متعلق به دیگران، تغییر وضعیت حساب خود، مختصات/شعاع نامعتبر |
| `InvalidSortPropertyException` | ۴۰۰ | `VAL-001` | `?sort=unknownProperty` |
| `IntegrationUnavailableException` | ۵۰۳ | `SRV-002` | stub تبدیل گفتار به متن |
| `NotificationDeliveryException` | ۵۰۳ | `SRV-003` | ایمیل OTP تحویل نشد |

فهرست کامل کدها (`common/exception/ErrorCodes`):
`VAL-001`، `VAL-002`، `VAL-003`، `VAL-010`، `AUTH-001`…`AUTH-004`، `AUTH-011`، `AUTH-012`، `AUTH-013`،
`RES-001`، `BIZ-001`…`BIZ-004`، `BIZ-010`، `SRV-001`، `SRV-002`، `SRV-003`.

## ۱۳.۳ مدیریت سراسری استثنا

`common/exception/GlobalExceptionHandler` (`@RestControllerAdvice`) **۱۵** متد `@ExceptionHandler` دارد که
بر اساس خاص‌بودن استثنا ارزیابی می‌شوند:

| هندلر | استثنا | وضعیت | کد | منبع پیام |
|---|---|---|---|---|
| `handleApiException` | `ApiException` | از استثنا | از استثنا | پیام استثنا |
| `handleValidation` | `MethodArgumentNotValidException` | ۴۲۲ | `VAL-010` | `fieldErrors` از binding result |
| `handleBind` | `BindException` | ۴۲۲ | `VAL-010` | bind شیء کوئری (`@ModelAttribute`) |
| `handleMethodValidation` | `HandlerMethodValidationException` | ۴۲۲ | `VAL-010` | اعتبارسنجی پارامتر سطح متد |
| `handleConstraintViolation` | `ConstraintViolationException` | ۴۲۲ | `VAL-010` | نقض محدودیت مسیر/کوئری |
| `handleUnreadable` | `HttpMessageNotReadableException` | ۴۰۰ | `VAL-001` | JSON بدشکل / نوع نادرست |
| `handleMissingParameter` | `MissingServletRequestParameterException` | ۴۰۰ | `VAL-001` | نام پارامتر گم‌شده |
| `handleTypeMismatch` | `MethodArgumentTypeMismatchException` | ۴۰۰ | `VAL-001` | نام پارامتر بد |
| `handleAccessDenied` | `AccessDeniedException` | ۴۰۳ | `AUTH-011` | جملهٔ ثابت |
| `handleAuthentication` | `AuthenticationException` | ۴۰۱ | `AUTH-002` | جملهٔ ثابت |
| `handleTooLarge` | `MaxUploadSizeExceededException` | ۴۱۳ | `VAL-003` | جملهٔ ثابت |
| `handleMediaType` | `HttpMediaTypeNotSupportedException` | ۴۱۵ | `VAL-002` | جملهٔ ثابت |
| `handleMethodNotSupported` | `HttpRequestMethodNotSupportedException` | ۴۰۵ | `VAL-001` | جملهٔ ثابت + هدر `Allow` با متدهای همان مسیر |
| `handleOptimisticLock` | `ObjectOptimisticLockingFailureException` | ۴۰۹ | `BIZ-004` | «هم‌زمان تغییر کرد، دوباره تلاش کنید» |
| `handleDataIntegrity` | `DataIntegrityViolationException` | ۴۰۹ | `BIZ-001` | با دقیق‌ترین علت لاگ می‌شود |
| `handleUnexpected` | `Exception` | ۵۰۰ | `SRV-001` | با stack trace لاگ می‌شود، بدنهٔ عمومی |

دو جزئیات Spring Framework 7 که اینجا دیده می‌شود:

- ثابت ۴۲۲ اکنون `HttpStatus.UNPROCESSABLE_CONTENT` است (نام قدیمی `UNPROCESSABLE_ENTITY` تغییر کرده).
- اعتبارسنجی شیء کوئری به‌صورت `BindException` می‌رسد، نه `MethodArgumentNotValidException`، و همین دلیل
  وجود هر دو هندلر است.

## ۱۳.۴ سازوکارهای اعتبارسنجی

| سازوکار | محل | مثال | نتیجه |
|---|---|---|---|
| Bean Validation روی recordهای درخواست | `@Valid @RequestBody` | `@Email @NotBlank @Size(max=254) String email` | ۴۲۲ `VAL-010` با خطاهای فیلد |
| قواعد بین‌فیلدی | متدهای `@AssertTrue` + `@JsonIgnore` | `CreateSlotRequest.isAddressPresent()`، `BookAppointmentRequest.isShareSummaryConsistent()` | ۴۲۲ با پیام همان متد |
| اعتبارسنجی شیء کوئری | `@Valid @ModelAttribute` | `DoctorNearbyParams` (`@DecimalMin` روی lat/lng) | ۴۲۲ از طریق `BindException` |
| اعتبارسنجی متد | محدودیت روی `@RequestParam`/`@PathVariable` | `@PathVariable` با `@Min` در برخی هندلرها | ۴۲۲ از طریق `HandlerMethodValidationException` |
| bind enum | مبدل Spring | `?status=CONFIRMED`، `?sessionType=VIRTUAL` | ۴۰۰ `VAL-001` برای مقدار ناشناس |
| لیست سفید مرتب‌سازی | `SortWhitelistArgumentResolver` | `?sort=passwordHash` | ۴۰۰ `VAL-001` («مرتب‌سازی پشتیبانی نمی‌شود») |
| قواعد کسب‌وکار سطح سرویس | `if` صریح + استثنای type‌دار | `requireBookable`، `requireConfirmed` | ۴۰۹/۴۲۲ با پیام فارسی |
| اعتبارسنجی اختصاصی نشانی لینک جایگزین | `GoogleMeetUrlValidator.validate` | `https://meet.google.com/abc-defg-hij`؛ رد HTTP، پورت، query/fragment، userinfo، غیر ASCII یا بیش از ۵۰۰ کاراکتر | ۴۲۲ `VAL-010` روی فیلد `url` بدون بازتاب نشانی |
| محدودیت‌ها و تریگرهای دیتابیس | PostgreSQL | `uq_appt_active_slot`، `tr_appt_slot_type_match` | ۴۰۹ `BIZ-001` (`DataIntegrityViolationException`) |
| اندازهٔ فایل / نوع رسانه | servlet + Spring | صدای ۱۱ مگابایتی | ۴۱۳ `VAL-003` / ۴۱۵ `VAL-002` |

موجودیت‌ها هم annotationهای Jakarta Validation دارند (`User.@Pattern("^[0-9]{10}$")`،
`Address.@Pattern`، `AvailabilitySlot.@NotNull`) که ذخیره‌های برنامه‌نویسی‌شده را محافظت می‌کنند اما توسط
`@Valid` روی DTOها **فعال نمی‌شوند** — شیء اعتبارسنجی‌شده در لایهٔ وب همان DTO است.

## ۱۳.۵ استثناهای امنیتی: دو مسیر

دو تولیدکنندهٔ مستقل ۴۰۱/۴۰۳ وجود دارد و باید هم‌خوان بمانند:

1. **زنجیرهٔ فیلتر** (`SecurityConfig`): `authenticationEntryPoint` پاسخ
   `401 {"code":"AUTH-002","message":"برای دسترسی به این بخش باید وارد شوید"}` و `accessDeniedHandler` پاسخ
   `403 {"code":"AUTH-011","message":"شما به این بخش دسترسی ندارید"}` را مستقیماً با Jackson می‌نویسند، چون
   هیچ کنترلری اجرا نشده و advice نمی‌تواند کمک کند.
2. **امنیت متد** (`@PreAuthorize`) استثنای `AccessDeniedException` را **داخل** dispatch پرتاب می‌کند، پس به
   `GlobalExceptionHandler.handleAccessDenied` می‌رسد و همان بدنهٔ ۴۰۳ را می‌سازد.

هر دو از `ErrorResponse` استفاده می‌کنند، پس شکل یکسان است؛ فقط تولیدکننده متفاوت است.

## ۱۳.۶ شکست‌های سطح دیتابیس

| شکست | مثال | ترجمه |
|---|---|---|
| نقض یکتایی | ایمیل تکراری که دیر گرفته می‌شود | `DataIntegrityViolationException` → ۴۰۹ `BIZ-001` |
| محدودیت exclusion | دو بیمار با زمان‌های هم‌پوشان | `DataIntegrityViolationException` → ۴۰۹ `BIZ-001` (مگر اینکه `existsPatientOverlap` زودتر گرفته باشد → `BIZ-003`) |
| عدم‌تطابق FK ترکیبی | زمان‌های نوبت برابر با اسلات نیست | `DataIntegrityViolationException` → ۴۰۹ `BIZ-001` |
| رد تریگر | نظر برای نوبت تکمیل‌نشده | `DataIntegrityViolationException` → ۴۰۹ `BIZ-001` |
| قفل خوش‌بینانه | دو ویرایش هم‌زمان یک اسلات/نوبت/پزشک | `ObjectOptimisticLockingFailureException` → ۴۰۹ `BIZ-004` |
| محدودیت حذف FK | حذف کاربری که نوبت دارد | `DataIntegrityViolationException` → ۴۰۹ `BIZ-001` |

به پیام عمومی `BIZ-001` توجه کنید: «این داده با محدودیت‌های سیستم تناقض دارد». علت دقیق فقط در لاگ سرور
است (`log.warn` با `getMostSpecificCause().getMessage()`) که آگاهانه است — پیام دیتابیس می‌تواند نام
ستون و مقدار داشته باشد.

## ۱۳.۷ چه چیزی به‌صورت مرکزی مدیریت **نمی‌شود**

- **`RedisConnectionFailureException`** که داخل `JwtAuthenticationFilter` بالا می‌آید هرگز به advice
  نمی‌رسد (در زنجیرهٔ فیلتر رخ می‌دهد)، پس کانتینر صفحهٔ ۵۰۰ پیش‌فرض خود را برمی‌گرداند.
- **`NoResourceFoundException`** برای URL ناشناس یک استثنای Spring 6.1+ است؛ در advice فهرست نشده، پس
  مسیرهای ناشناس بدنهٔ خطای پیش‌فرض Boot را می‌دهند نه `ErrorResponse`.
- **`IllegalArgumentException` / `IllegalStateException`** ناشی از خطای برنامه‌نویسی به
  `handleUnexpected` می‌افتند → ۵۰۰ `SRV-001` با stack trace در لاگ.
- **پیام‌های Bean Validation** روی DTOها انگلیسی‌اند («must be a well-formed email address») در حالی که
  پیام‌های سرویس فارسی‌اند — پس `fieldErrors[].message` دوزبانه است، و چند DTO پیام فارسی هم می‌دهند
  (مثلاً `RegisterRequest.nationalId`، `CreateSlotRequest`).

## ۱۳.۸ نمونه‌های واقعی خطا (شکل‌های واقعی)

شکست اعتبارسنجی (فیلد الزامی بدنه گم شده):

```json
{
  "timestamp": "2026-11-28T09:15:22.418Z",
  "status": 422,
  "code": "VAL-010",
  "message": "اطلاعات ارسالی معتبر نیست",
  "fieldErrors": [{ "field": "slotId", "message": "must not be null" }]
}
```

تعارض کسب‌وکار (اسلات قبلاً رزرو شده):

```json
{
  "timestamp": "2026-11-28T09:16:03.002Z",
  "status": 409,
  "code": "BIZ-002",
  "message": "این زمان قبلاً رزرو شده است",
  "fieldErrors": []
}
```

شکست احراز هویت (بدون کوکی و بدون هدر):

```json
{
  "timestamp": "2026-11-28T09:17:44.771Z",
  "status": 401,
  "code": "AUTH-002",
  "message": "برای دسترسی به این بخش باید وارد شوید",
  "fieldErrors": []
}
```

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (جدول واقعی خطاهای ویدیو/وب‌هوک)، ب (سیاست خطاهای هدف بدون شکستن قرارداد) و ج (شکاف) اضافه شد.
- استثناهای وب‌هوک (`InvalidWebhookSignatureException`، `InvalidWebhookPayloadException`، `PayloadTooLargeException`) به مستندات افزوده شدند.
- در نسخهٔ پیشین، خطاکاری `PUT /session/link` همیشه `422 BIZ-010` ثبت شده بود؛ **به‌روزرسانی Phase 1:** این خطا فقط با `JaaS` فعال است و با `JaaS` غیرفعال لینک ذخیره می‌شود. خطاهای `failover`/`reconnect` هنوز وجود ندارند.
- **به‌روزرسانی Phase 2:** نگاشت کامل خطاهای `GET`/`PUT /appointments/{id}/session/fallback-link`، اعتبارسنجی `GoogleMeetUrlValidator` و استفادهٔ انقضای لینک از `422 BIZ-010` ثبت شد؛ کد اختصاصی جدیدی اضافه نشده است.
