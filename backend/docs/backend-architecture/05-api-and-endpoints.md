# ۵. معماری API و endpointها

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و مسیر `endpoint`ها، متدهای HTTP، نام DTOها و کدهای خطا داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند.

## الف) وضعیت فعلی (As-Is)

قراردادهای پایهٔ بخش ۵.۱ تا ۵.۱۳ توضیح داده شده‌اند، اما شمارش و فهرست کنترلرها قدیمی است: مخزن فعلی **۲۸ کنترلر** دارد (از جمله `video/api/JaasWebhookController` و کنترلرهای `payment`، `wallet`، `ticket`، `assistant` و اسناد پزشکی). `endpoint`های ویدیوی فعلی:

| متد + مسیر | احراز هویت | درخواست / پاسخ | رفتار فعلی (کد) |
|---|---|---|---|
| `GET /appointments/{id}/session` | طرفین نوبت (`findByIdForParty`) | — / `SessionInfoResponse` | پنجرهٔ ۱۵ دقیقه پیش تا `endAt`؛ ورود اول `SCHEDULED` را `IN_PROGRESS` می‌کند (مستقل از `JaaS`)؛ با `JaaS` فعال پاسخ شامل `joinUrl` و `meeting` با `room` و توکن `RS256` است؛ با `JaaS` غیرفعال پاسخ `200` با دادهٔ ذخیره‌شده و `joinUrl=null`/`meeting=null` است؛ هدر `Cache-Control: no-store` |
| `PUT /appointments/{id}/session/link` | `ROLE_DOCTOR` + مالک | `SessionLinkRequest{joinUrl}` / `SessionInfoResponse` | با `JaaS` فعال **`422 BIZ-010`** برمی‌گرداند («اتاق جلسه به‌صورت خودکار ساخته می‌شود و قابل جایگزینی نیست») و چیزی ذخیره نمی‌کند؛ با `JaaS` غیرفعال لینک را ذخیره می‌کند و `200` با دادهٔ ذخیره‌شده و `joinUrl=null`/`meeting=null` می‌دهد و هیچ جلسهٔ `JaaS` جدیدی ساخته یا به‌روز نمی‌شود |
| `GET /appointments/{id}/session/fallback-link` | پزشک یا بیمار همان نوبت (`findByIdForParty`) | — / `FallbackLinkResponse{appointmentId,url,expiresAt}` | لینک جایگزین مشترک Google Meet را برمی‌گرداند؛ فقط برای نوبت‌های `PENDING`/`CONFIRMED`/`COMPLETED` تا زمانی که لینک منقضی نشده است، از جمله پس از پایان نوبت؛ هدرهای `Cache-Control: no-store` و `Pragma: no-cache`. خطاها: `401 AUTH-002`، `404 RES-001` (نوبت/نشست/لینک نبود یا طرف نوبت نباشد)، `409 BIZ-004` (وضعیت نامجاز)، `422 BIZ-010` (نوبت حضوری یا لینک منقضی) |
| `PUT /appointments/{id}/session/fallback-link` | `ROLE_DOCTOR` + مالکیت پزشک (`findByIdAndDoctorUserIdForUpdate`) | `FallbackLinkRequest{url}` / `FallbackLinkResponse` | ثبت دستی نشانی Google Meet توسط پزشک؛ فقط `PENDING`/`CONFIRMED` و پیش از `appointment.endAt`؛ در یا پس از `endAt` رد با `422 BIZ-010`؛ اعتبارسنجی `GoogleMeetUrlValidator` فقط `https://meet.google.com/xxx-xxxx-xxx` تا ۵۰۰ کاراکتر (`422 VAL-010` روی فیلد `url`)؛ همان URL معتبر idempotent (`200`)، URL معتبر متفاوت `409 BIZ-004`، جایگزینی لینک منقضی فقط پیش از `endAt`؛ نبود نشست مجازی `404 RES-001` و نشست ساخته نمی‌شود؛ نقش غیرپزشک `403 AUTH-011`؛ `401 AUTH-002`؛ هدرهای `no-store`/`no-cache` |
| `GET /appointments/{id}/attendance-report` | طرفین نوبت | — / `AttendanceReportResponse` | گزارش حضور مشتق از رویدادهای ذخیره‌شدهٔ `JaaS`؛ برای نوبت حضوری `422 BIZ-010` |
| `POST /webhooks/jaas` | عمومی با امضای `X-Jaas-Signature` (معاف از CSRF) | بدنهٔ خام JSON | `200` دریافت/تکراری، `400` بدنهٔ بد، `401` امضای نامعتبر، `413` حجم بیش از ۱۰۰KB، `415` نوع محتوا، `503` نبود راز وب‌هوک |
| `GET /appointments/{id}/session` (بیرون پنجره) | طرفین | — | `403 AUTH-012` با زمان `availableFrom` (`SessionWindowException`) |

**در کد فعلی وجود ندارد:** `endpoint`های وضعیت ارائه‌دهنده، `join` جداگانه، `end session` صریح، `reconnect` و رویداد `failover`. `endpoint`های لینک جایگزین مشترک (جریان دستی Google Meet) وجود دارند، اما بخشی از انتخاب خودکار ارائه‌دهنده یا `failover` نیستند.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

| قابلیت PRD | وضعیت فعلی | مسیر هدف (پیشنهادی، بدون شکسن قرارداد) |
|---|---|---|
| دریافت جلسهٔ مجازی | موجود: `GET /appointments/{id}/session` | حفظ مسیر و پاسخ؛ افزودن اختیاری `provider` و `providerStatus` |
| لینک جایگزین مشترک دستی (Google Meet) | **موجود:** `GET`/`PUT /appointments/{id}/session/fallback-link` (Phase 2، مستقل از `JaaS`) | حفظ مسیر و قرارداد فعلی؛ آداپتور آیندهٔ `FallbackLinkProvider` و انتخاب خودکار نباید مسیر دستی فعلی را تغییر شکستنی بدهد |
| ورود (`join`) | در پاسخهمان `GET /session` ادغام شده | حفظ `meeting`/`joinUrl`؛ در صورت نیاز `POST /appointments/{id}/session/join` افزایشی |
| وضعیت ارائه‌دهنده (`provider status`) | **وجود ندارد** | `GET /appointments/{id}/session/provider-status` یا فیلد در پاسخ جلسه |
| پایان جلسه (`end session`) | غیرمستقیم با `PATCH /appointments/{id}/complete|cancel` | `POST /appointments/{id}/session/end` افزایشی در صورت نیاز |
| اتصال مجدد (`reconnect`) | **وجود ندارد** | `POST /appointments/{id}/session/reconnect` با ارزیابی مجدد و خروج/ورود دوباره |
| رویداد `failover` | **وجود ندارد** | فیلد `failoverOccurred`/`fallbackReason` در پاسخ یا `GET /appointments/{id}/session/failover-events` |

- انتخاب ارائه‌دهنده فقط در بک‌اند است؛ API هرگز از کلاینت ارائه‌دهنده یا `fallback` نمی‌پذیرد.
- **هیچ تغییر شکستنی** در مسیرها، متدها، نام فیلدها یا کدهای خطای فعلی مجاز نیست؛ همهٔ افزوده‌ها اختیاری یا `endpoint` جدیدند.
- `PUT /appointments/{id}/session/link` با `JaaS` فعال `422` است و با `JaaS` غیرفعال لینک را ذخیره می‌کند ولی `joinUrl`/`meeting` تهی برمی‌گرداند؛ هر تغییر رفتاری آن باید آگاهانه و مستند باشد و به لینک جایگزین مشترک PRD گره بخورد.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود `endpoint`های `provider status`/`reconnect`/`end`/`failover` | افزودن افزایشی با حفظ قرارداد |
| نبود فیلدهای ارائه‌دهنده در پاسخ | افزودن `provider`/`providerStatus` به `SessionInfoResponse` به‌صورت اختیاری |
| ناهم‌خوانی جدول قدیمی `PUT /session/link` | اصلاح مستندات به رفتار واقعی: `422 BIZ-010` با `JaaS` فعال و ذخیرهٔ لینک با پاسخ بدون دادهٔ ورود با `JaaS` غیرفعال |
| نبود آداپتور `FALLBACK_LINK` و انتخاب خودکار (جریان دستی Phase 2 موجود است) | افزودن آداپتور آینده و اتصال به `ProviderSelectionService` بدون تغییر مسیر دستی فعلی |

---

## ۵.۱ قراردادهایی که برای هر endpoint برقرار است

| موضوع | قاعده | محل پیاده‌سازی |
|---|---|---|
| آدرس پایه | بدون context path؛ مسیرها همان‌هایی هستند که در ادامه می‌آید | `application.properties` (بدون `server.servlet.context-path`) |
| نوع محتوا | پیش‌فرض `application/json`؛ دو مسیر multipart (`POST /assessments/voice`، `POST /voice-assistant/appointments`) | کنترلرها |
| احراز هویت | `Authorization: Bearer <jwt>` **یا** کوکی HttpOnly به نام `hamyar_access_token`؛ هدر اولویت دارد | `JwtAuthenticationFilter` |
| عمر توکن | ۹۰۰ ثانیه (۱۵ دقیقه) برای دسترسی، ۷ روز برای تمدید | `hamyar.auth.access-token-ttl`، `hamyar.auth.refresh-token-ttl` (`JwtAccessTokenIssuer`، `JwtRefreshTokenIssuer`) |
| مسیرهای عمومی | endpointهای احراز هویت (به‌جز logout)، `GET /specialties`، سطح عمومی پزشک، جغرافیا، OpenAPI/Swagger، `GET /` | `SecurityConfig.apiSecurity` |
| قواعد نقش | `@PreAuthorize` روی کلاس یا متد کنترلر (`hasRole('DOCTOR'|'PATIENT'|'ADMIN')`) | کنترلرها |
| قواعد مالکیت | با **کوئری‌های مقید ریپازیتوری** (`findByIdAndUserId`، `findByIdForParty`، …) اعمال می‌شود، نه با مقایسهٔ id پس از خواندن | ریپازیتوری‌ها |
| اعتبارسنجی | `@Valid` روی بدنه‌ها، `@Valid @ModelAttribute` روی اشیای کوئری، محدودیت‌ها روی recordهای DTO | DTOها + `GlobalExceptionHandler` |
| پوشش صفحه | `{ content, page, size, totalElements, totalPages }`؛ `?page=&size=&sort=field,dir`، حداکثر ۱۰۰، پیش‌فرض ۲۰ | `PageResponse`، `PageMapper`، `application.properties` |
| ایمنی مرتب‌سازی | فقط propertyهای مجاز؛ بقیه `400 VAL-001` (`InvalidSortPropertyException`) | `SortWhitelistArgumentResolver` |
| بدنهٔ خطا | `{ timestamp, status, code, message, fieldErrors }` | `ErrorResponse` |
| کدهای موفقیت | `200` خواندن/به‌روزرسانی، `201` ایجاد (با `Location` وقتی آدرس منبع معنا دارد)، `204` حذف/عملیات تکمیلی | کنترلرها |

**شکست اعتبارسنجی فیلد** به‌صورت `422 VAL-010` است (نه ۴۰۰). JSON بدشکل، پارامتر کوئری گم‌شده یا نوع
پارامتر نادرست `400 VAL-001` است. این عدم‌تقارن آگاهانه است و در `GlobalExceptionHandler` دیده می‌شود.

### ۵.۱.۱ endpointهای لینک جایگزین مشترک (Phase 2 — پیاده‌شده)

این دو مسیر از `FallbackLinkController` در `appointment/api` سرو می‌شوند و جریان دستی Google Meet هستند؛ اتصال Google Calendar/Google Meet API، آداپتور ارائه‌دهنده، انتخاب خودکار یا `failover` ندارند. پاسخ هر دو با `Cache-Control: no-store` و `Pragma: no-cache` ارسال می‌شود و نشانی ارسالی هیچ‌گاه در پیام خطا یا لاگ بازتاب نمی‌یابد.

| متد + مسیر | احراز هویت | درخواست | پاسخ | قواعد رفتار |
|---|---|---|---|---|
| `GET /appointments/{id}/session/fallback-link` | پزشک یا بیمار همان نوبت؛ مالکیت با `AppointmentRepository.findByIdForParty` | — | `FallbackLinkResponse{appointmentId, url, expiresAt}` | وضعیت‌های `PENDING`/`CONFIRMED`/`COMPLETED`؛ بازیابی پیش از شروع و پس از پایان نوبت تا زمان انقضا مجاز است؛ نوبت حضوری یا لینک منقضی `422 BIZ-010`؛ وضعیت نامجاز `409 BIZ-004`؛ نبود نوبت/نشست/لینک یا نبود مالکیت `404 RES-001`؛ بدون توکن `401 AUTH-002` |
| `PUT /appointments/{id}/session/fallback-link` | فقط `ROLE_DOCTOR` (`@PreAuthorize("hasRole('DOCTOR')")`) + مالکیت پزشک با `findByIdAndDoctorUserIdForUpdate` | `FallbackLinkRequest{url}` (`@NotBlank`, `@Size(max = 500)`) | `FallbackLinkResponse{appointmentId, url, expiresAt}` | فقط `PENDING`/`CONFIRMED` و زمان پیش از `appointment.endAt`؛ در یا پس از `endAt` رد می‌شود (`422 BIZ-010`)؛ اعتبارسنجی با `GoogleMeetUrlValidator` (فقط `https`، میزبان دقیق `meet.google.com`، مسیر `xxx-xxxx-xxx` با حروف کوچک، بدون query/fragment/port/userinfo، حداکثر ۵۰۰ کاراکتر) و خطای `422 VAL-010` روی فیلد `url`؛ لینک معتبر فعلی با همان URL پاسخ یکسان می‌دهد و URL معتبر متفاوت `409 BIZ-004` است؛ لینک منقضی فقط پیش از `endAt` جایگزین می‌شود؛ نبود نشست مجازی `404 RES-001` است و نشست ساخته نمی‌شود؛ نقش غیرپزشک `403 AUTH-011`؛ بدون توکن `401 AUTH-002` |

## ۵.۲ فهرست کلی

> **شمارش تاریخی (خط پایهٔ مستندات پیشین، نه مخزن فعلی):** پاراگراف زیر و جدول این بخش از نسخهٔ قبل مانده‌اند. در آن نسخه اپلیکیشن **۱۷ کنترلر REST**، **۸۹ متد هندلر** و **۸۸ مسیر یکتا بر اساس متد+مسیر** ارائه می‌داد (دو هندلر
`POST /voice-assistant/appointments` — JSON و multipart — یک مسیر را به اشتراک می‌گذارند). ۲۱ مسیر عمومی
است (۲ صفحهٔ ایستا، ۹ POST عمومی احراز هویت، ۱ تخصص، ۳ جغرافیا و ۶ GET پزشک)؛ بقیه توکن لازم دارند و
۲۲ هندلر افزون بر آن قاعدهٔ نقش دارند (۱۱ مورد سطح متد `DOCTOR`، ۲ مورد `PATIENT` و ۹ هندلر
`/admin/**` زیر قاعدهٔ سطح کلاس `ADMIN`).

> **شمارش تأییدشدهٔ درخت کاری فعلی (بازبینی مستقیم `*Controller.java`):** اکنون **۲۹ کنترلر REST**، **۱۳۷ متد هندلر** و **۱۳۶ مسیر یکتا بر اساس متد+مسیر** وجود دارد (دو هندلر `POST /voice-assistant/appointments` — JSON و multipart — یک مسیر را به اشتراک می‌گذارند). خط پایهٔ ردیابی‌شدهٔ `main` **۲۸ کنترلر**، **۱۳۵ متد هندلر** و **۱۳۴ مسیر یکتا** دارد؛ دو هندلر و دو مسیر افزودهٔ درخت کاری از `FallbackLinkController` ردیابی‌نشده است (`GET`/`PUT /appointments/{id}/session/fallback-link`). جدول کنترلرهای زیر همان فهرست تاریخی نسخهٔ قبل است و کنترلرهای افزودهٔ بعدی مانند `FallbackLinkController` و ماژول‌های `payment`/`wallet`/`ticket`/`assistant`/`video` را ندارد.

| کنترلر | مسیر پایه | هندلرها | تگ OpenAPI |
|---|---|---|---|
| `AuthController` | `/auth` | ۱۰ | Authentication |
| `UserController` | `/users/me` | ۷ | Account |
| `SpecialtyController` | `/specialties` | ۱ | Specialties |
| `DoctorController` | `/doctors` | ۸ | Doctors |
| `AvailabilitySlotController` | `/doctors` | ۷ | Doctor Availability |
| `AppointmentController` | `/appointments` | ۸ | Appointments |
| `SessionController` | `/appointments` | ۲ | Appointment Sessions |
| `BookingProposalController` | `/voice-assistant/appointments` | ۶ | Booking Proposals |
| `ReviewController` | `/appointments`، `/doctors`، `/reviews` | ۳ | Reviews |
| `SharedSummaryController` | `/doctors/me/appointments` | ۱ | Shared Summaries |
| `ReminderController` | `/reminders` | ۶ | Reminders |
| `ScheduleController` | `/schedule` | ۱ | Schedule |
| `NotificationController` | `/notifications` | ۳ | Notifications |
| `AssessmentController` | `/assessments` | ۷ | Assessments |
| `AdminController` | `/admin` | ۹ | Administration |
| `LocationController` | `/locations` | ۳ | Locations |

`EndpointRouteCoverageTest` جدول مسیرهای مورد انتظار را با مسیرهای واقعی کد مقایسه می‌کند. جدول فعلی ۱۰۲ مسیر
دارد و دو مسیر `GET`/`PUT /appointments/{id}/session/fallback-link` و `FallbackLinkController` در `Stage 2.7.1`
نیز به آن اضافه شدند. عدد ۸۰ endpoint مربوط به فهرست مستندشده در شماره‌گذاری Sprint 2–4 است؛ مسیرهای
افزوده پس از آن سند شامل سه مسیر `/auth/password/*`، دو گام OTP ثبت‌نام، سه مسیر `/locations` و
مسیرهای بعدی مانند لینک جایگزین مشترک هستند.

---

## ۵.۳ endpointهای احراز هویت — `auth/api/AuthController.java`

همه عمومی هستند به‌جز `logout`. توکن‌ها روی endpointهای ایجادکنندهٔ نشست **هرگز** در بدنهٔ JSON نیستند:
`AuthCookieService` آن‌ها را به‌صورت `ResponseCookie` می‌سازد و کنترلر هر یک را به‌عنوان هدر `Set-Cookie`
روی `ResponseEntity` می‌گذارد (helper خصوصی `withCookies`).

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `POST /auth/register/send-code` | گام ۱: ارسال کد ۶ رقمی و بازگرداندن request token | عمومی | `SendOtpRequest{email}` | `OtpTokenResponse{token,message}` | ۲۰۰ | ۴۰۹ `BIZ-001` ایمیل گرفته / `BIZ-004` cooldown، ۵۰۳ `SRV-003` شکست ایمیل |
| `POST /auth/register/verify-code` | گام ۲: تبدیل کد به sign-up token | عمومی | `VerifyOtpRequest{email,code,requestToken}` | `OtpTokenResponse` | ۲۰۰ | ۴۰۱ `AUTH-002` نادرست/منقضی، ۴۰۹ `BIZ-004` تعداد تلاش |
| `POST /auth/register` | گام ۳: ساخت `PATIENT` و ورود | عمومی | `RegisterRequest` | `AuthSessionResponse{user,tokenType,expiresIn}` + ۲ کوکی | ۲۰۱ | ۴۰۱ `AUTH-002` signup token نامعتبر، ۴۰۹ `BIZ-001`، ۴۲۲ `VAL-010` |
| `POST /auth/doctor/register` | گام ۳ (پزشک): ساخت `DOCTOR` + پروفایل `PENDING`، **بدون نشست** | عمومی | `DoctorRegisterRequest` | `MessageResponse` | ۲۰۱ | ۴۰۱ `AUTH-002`، ۴۰۴ `RES-001` تخصص/شهر، ۴۰۹ `BIZ-001` ایمیل/کد ملی/شماره نظام |
| `POST /auth/password/send-code` | گام ۱ بازیابی | عمومی | `SendOtpRequest` | `OtpTokenResponse` | ۲۰۰ | ۴۰۴ `RES-001` ایمیل ناشناس، ۴۰۹ `BIZ-004`، ۵۰۳ `SRV-003` |
| `POST /auth/password/verify-code` | گام ۲ بازیابی | عمومی | `VerifyOtpRequest` | `OtpTokenResponse` | ۲۰۰ | ۴۰۱ `AUTH-002`، ۴۰۹ `BIZ-004` |
| `POST /auth/password/reset` | گام ۳: ذخیرهٔ هش، پاک کردن قفل، ابطال همهٔ توکن‌ها | عمومی | `ResetPasswordRequest{email,token,newPassword}` | `MessageResponse` | ۲۰۰ | ۴۰۱ `AUTH-002`، ۴۰۴ `RES-001` |
| `POST /auth/login` | اعتبارنامه → کوکی‌های نشست | عمومی | `LoginRequest{email,password}` | `AuthSessionResponse` + ۲ کوکی | ۲۰۰ | ۴۰۱ `AUTH-001` اعتبارنامهٔ اشتباه، `AUTH-003` قفل، `AUTH-004` غیرفعال/پزشک تأییدنشده |
| `POST /auth/refresh` | چرخش توکن تمدید | عمومی | `RefreshTokenRequest` اختیاری یا کوکی `hamyar_refresh_token` | `AuthSessionResponse` + کوکی‌ها | ۲۰۰ | ۴۰۱ `AUTH-002`، `AUTH-004` |
| `POST /auth/logout` | ابطال توکن(های) تمدید و منقضی‌کردن کوکی‌ها | احرازشده | `LogoutRequest` اختیاری یا کوکی | — | ۲۰۴ | ۴۰۱ `AUTH-002` |

**نکتهٔ مسیر خطای خروج:** کوکی‌های پاک‌سازی پیش از فراخوانی سرویس ساخته و در request attribute
`LogoutCookieAdvice.CLEARED_COOKIES` گذاشته می‌شوند. اگر سرویس توکن را رد کند و پاسخ `401` با بدنهٔ
`ErrorResponse` تولید شود، `LogoutCookieAdvice` همان دو هدر `Set-Cookie` (`Max-Age=0`) را به آن پاسخ
اضافه می‌کند؛ بنابراین مرورگر در هر دو حالت بیرون می‌رود. در مسیر ۲۰۴ هم همان دو کوکی روی
`ResponseEntity` نوشته می‌شوند.

---

## ۵.۴ endpointهای حساب — `user/api/UserController.java`

`@SecurityRequirement` و پیشوند `/users/me` در سطح کلاس؛ هر عملیات فقط روی فراخوان عمل می‌کند.

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `GET /users/me` | پروفایل خود (کد ملی هرگز برنمی‌گردد) | هر نقش | — | `UserProfileResponse` | ۲۰۰ | ۴۰۱، ۴۰۴ `RES-001` |
| `PUT /users/me` | جایگزینی `fullName`، `phone`، `birthDate` | هر نقش | `UpdateProfileRequest` | `UserProfileResponse` | ۲۰۰ | ۴۰۱، ۴۲۲ `VAL-010` |
| `PUT /users/me/password` | بررسی رمز فعلی، ذخیرهٔ هش جدید، ابطال توکن‌های تمدید | هر نقش | `ChangePasswordRequest` | — | ۲۰۴ | ۴۰۱ `AUTH-001` رمز فعلی اشتباه |
| `DELETE /users/me` | حذف سخت (بدون ردپای پزشکی) یا غیرفعال‌سازی | هر نقش | — | — | ۲۰۴ | ۴۰۱ |
| `GET /users/me/preferences` | تنظیمات؛ پیش‌فرض‌ها در اولین خواندن ساخته می‌شوند | هر نقش | — | `UserPreferencesResponse` | ۲۰۰ | ۴۰۱ |
| `PUT /users/me/preferences` | به‌روزرسانی کل شیء + بازتنظیم زمان یادآوری‌های آینده | هر نقش | `UpdatePreferencesRequest` | `UserPreferencesResponse` | ۲۰۰ | ۴۰۱، ۴۲۲ `VAL-010` |
| `GET /users/me/data-export` | پروفایل، تنظیمات، یادآوری‌ها، نوبت‌ها، ارزیابی‌ها، پیشنهادها، اعلان‌ها | هر نقش | — | `UserDataExportResponse` | ۲۰۰ | ۴۰۱ |

---

## ۵.۵ دادهٔ مرجع و کشف پزشک — `doctor/api/*.java`

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `GET /specialties` | انتخابگر تخصص به ترتیب الفبا | عمومی | — | `List<SpecialtyResponse>` | ۲۰۰ | — |
| `GET /doctors` | جست‌وجوی پزشکان `VERIFIED` | عمومی | `DoctorSearchParams` (`specialtyId`، `sessionType`، `name`، `date`، `provinceId`، `cityId`، `district`) + pageable | `PageResponse<DoctorProfileResponse>` | ۲۰۰ | ۴۲۲ در bind نامعتبر |
| `GET /doctors/nearby` | پزشکان `VERIFIED` با اسلات حضوری باز در یک شعاع | عمومی | `DoctorNearbyParams` (`lat`، `lng`، `radiusKm` پیش‌فرض ۱۰، حداکثر ۱۰۰) | `List<DoctorProfileResponse>` | ۲۰۰ | ۴۲۲ `BIZ-010` مختصات/شعاع نامعتبر |
| `GET /doctors/{id}` | پروفایل عمومی پزشک `VERIFIED` همراه تعرفه‌های عمومی (`inPersonFee`، `virtualFee`، `currency`) | عمومی | path `id` | `DoctorProfileResponse` | ۲۰۰ | ۴۰۴ `RES-001` |
| `GET /doctors/me/profile` | پروفایل خود شامل وضعیت تأیید، ایمیل، شماره نظام | `ROLE_DOCTOR` | — | `DoctorOwnProfileResponse` | ۲۰۰ | ۴۰۳ `AUTH-011`، ۴۰۴ `RES-001` |
| `PUT /doctors/me/profile` | به‌روزرسانی تخصص، بیو، آدرس، مختصات، پذیرش نوبت | `ROLE_DOCTOR` | `UpdateDoctorProfileRequest` | `DoctorOwnProfileResponse` | ۲۰۰ | ۴۰۴ تخصص، ۴۲۲ قواعد آدرس |
| `GET /doctors/me/pricing` | تعرفهٔ خود به تومان صحیح همراه `minFee` و `maxFee` قابل تنظیم | `ROLE_DOCTOR` | — | `DoctorPricingResponse` | ۲۰۰ | ۴۰۳ `AUTH-011`، ۴۰۴ `RES-001` |
| `PUT /doctors/me/pricing` | ذخیرهٔ تعرفه‌ها؛ `null` نوع جلسه را غیرقابل‌رزرو می‌کند؛ تغییر تعرفه در `audit_logs` با مقدار قبلی/جدید ثبت می‌شود | `ROLE_DOCTOR` | `DoctorPricingRequest{inPersonFee,virtualFee}` | `DoctorPricingResponse` | ۲۰۰ | ۴۰۳ `AUTH-011`، ۴۰۴ `RES-001`، ۴۲۲ `VAL-010` غیرصحیح/خارج از محدوده |
| `GET /doctors/me/appointments` | برنامهٔ خود پزشک؛ بدون فیلتر `status` نوبت‌های `PENDING_PAYMENT` هم دیده می‌شوند؛ نوبت‌های سررسیدشدهٔ همان پزشک پیش از خواندن به `EXPIRED` تبدیل می‌شوند | `ROLE_DOCTOR` | `status`، `sessionType`، `date`، pageable (مرتب‌سازی پیش‌فرض `createdAt` نزولی، سپس `id` نزولی) | `PageResponse<AppointmentSummaryResponse>` | ۲۰۰ | ۴۰۳، ۴۰۴ |
| `GET /doctors/{id}/slots` | اسلات‌ها با وضعیت `AVAILABLE`/`BOOKED`/`UNAVAILABLE`/`PAST`، بدون آدرس جلسه و بدون داده بیمار | عمومی | `SlotQueryParams` (`from`، `to`، `sessionType`) + `includeUnavailable` | `List<SlotResponse>` | ۲۰۰ | ۴۰۴ `RES-001` |
| `GET /doctors/{id}/next-available` | زودترین اسلات باز یک نوع | عمومی | `sessionType` اختیاری | `SlotResponse` | ۲۰۰ | **۲۰۴ وقتی وجود ندارد**، ۴۰۴ |
| `POST /doctors/me/slots` | انتشار یک پنجره | `ROLE_DOCTOR` | `CreateSlotRequest` | `DoctorSlotResponse` | ۲۰۱ | ۴۰۳ `AUTH-011` تأییدنشده، ۴۰۹ `BIZ-003` هم‌پوشانی، ۴۲۲ past/آدرس |
| `POST /doctors/me/slots/bulk` | تولید پنجره‌های هفتگی تکرارشونده | `ROLE_DOCTOR` | `BulkCreateSlotsRequest` | `BulkCreateSlotsResponse{createdCount,skippedConflicts}` | ۲۰۱ | ۴۰۳، ۴۲۲ بازهٔ بیش از یک سال / زمان نامعتبر |
| `GET /doctors/me/slots` | اسلات‌های خود شامل بسته + آدرس جلسه | `ROLE_DOCTOR` | `SlotQueryParams`، `onlyOpen` (پیش‌فرض false) | `List<DoctorSlotResponse>` | ۲۰۰ | ۴۰۳، ۴۰۴ |
| `PUT /doctors/me/slots/{slotId}` | ویرایش جزئی اسلات خود؛ نگه‌داشتن پرداخت سررسیدشده ابتدا منقضی می‌شود و مانع ویرایش ساختاری نیست | `ROLE_DOCTOR` | `UpdateSlotRequest` | `DoctorSlotResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` نوبت فعال یا نگه‌داشتن باز / `BIZ-003` هم‌پوشانی، ۴۲۲ |
| `DELETE /doctors/me/slots/{slotId}` | حذف اسلات؛ فقط نوبت‌های `EXPIRED` که هیچ رکورد وابسته‌ای (پرداخت حتی `PENDING`/`REJECTED`/`CANCELED`، مالی، refund، cancellation، reminder، جلسهٔ مجازی، تیکت، پیشنهاد، نظر، مدرک، نسخه، اعلان یا جابه‌جایی) ندارند همراه اسلات حذف می‌شوند؛ اسلات قفل ردیف می‌شود؛ اگر نوبت `EXPIRED` رکورد وابسته داشته باشد یا نوبت فعال/نگه‌داشتن باز باشد `409 BIZ-004` برمی‌گردد | `ROLE_DOCTOR` | — | — | ۲۰۴ | ۴۰۴، ۴۰۹ `BIZ-004` اسلات نوبت فعال، نگه‌داشتن باز یا نوبت منقضی با سابقهٔ مالی/رکورد وابسته دارد |

---

## ۵.۶ نوبت‌ها — `appointment/api/AppointmentController.java`

`@SecurityRequirement` در سطح کلاس؛ همهٔ مسیرها `authenticated` هستند، با قاعدهٔ نقش سطح متد روی سه
مورد.

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `POST /appointments/preview` | خلاصهٔ رزرو بدون اثر جانبی همراه `priceAmount` (مبلغ GROSS قابل پرداخت بیمار = تعرفهٔ خالص + کارمزد روی آن)، `priceCurrency` و `paymentTimeoutMinutes`؛ نگه‌داشتن سررسیدشده اسلات را اشغال حساب نمی‌کند | هر نقش | `AppointmentPreviewRequest{doctorId,slotId,sessionType}` | `AppointmentPreviewResponse` | ۲۰۰ | ۴۰۴ اسلات، ۴۲۲ `BIZ-010` پزشک نادرست/بسته/گذشته/نوع ناسازگار/نبود سیاست کارمزد، ۴۲۲ `VAL-010` فقدان تعرفه |
| `POST /appointments` | رزرو اسلات به صورت `PENDING_PAYMENT` با snapshot مالی کامل (`priceAmount` برابر GROSS، `doctorNetAmount`، `commissionAmount`، `commissionRate`، `commissionPolicyId`) و `paymentExpiresAt` (مهلت پیش‌فرض ۱۵ دقیقه)؛ نگه‌داشتن سررسیدشدهٔ همان اسلات و بیمار پیش از بررسی‌ها منقضی می‌شود؛ بدون ساخت جلسه/یادآوری/اعلان تا تأیید پرداخت؛ اسلات تا پایان مهلت نگه داشته می‌شود؛ پرداخت موفق (کیف پول یا callback درگاه) نوبت را `CONFIRMED` و `finalizeConfirmation` را اجرا می‌کند | هر نقش | `BookAppointmentRequest` | `BookAppointmentResponse` + `Location: /appointments/{id}` | ۲۰۱ | ۴۰۳ `AUTH-011` پزشک تأییدنشده، ۴۰۹ `BIZ-002` اسلات گرفته (نگه‌داشتن باز) / `BIZ-003` هم‌پوشانی بیمار، ۴۲۲ `BIZ-010` ارزیابی متعلق به دیگران/نبود سیاست کارمزد، ۴۲۲ `VAL-010` فقدان تعرفه |
| `GET /appointments` | نوبت‌های خود؛ نگه‌داشتن‌های سررسیدشده پیش از خواندن به `EXPIRED` تبدیل می‌شوند | هر نقش | `status` تکرارشدنی، `from`، `to`، pageable (پیش‌فرض `createdAt` نزولی، سپس `id` نزولی) | `PageResponse<AppointmentSummaryResponse>` | ۲۰۰ | ۴۰۱ |
| `GET /appointments/{id}` | جزئیات برای طرفین همراه `reminderIds`؛ نگه‌داشتن سررسیدشدهٔ همین نوبت پیش از نمایش به `EXPIRED` تبدیل می‌شود؛ پس از پرداخت `status=CONFIRMED`، `paymentExpiresAt=null` و برای مجازی اطلاعات جلسه از `GET /appointments/{id}/session` در پنجرهٔ مجاز در دسترس است | فقط طرفین | — | `AppointmentResponse` | ۲۰۰ | ۴۰۴ اگر طرف نباشد |
| `PATCH /appointments/{id}/reschedule` | جابه‌جایی به اسلات دیگر (ردیف قدیمی `CANCELLED` + دلیل `RESCHEDULED`) و snapshot مالی کامل تعرفهٔ خالص + کارمزد روی نوبت جدید `CONFIRMED`؛ نوبت `PENDING_PAYMENT` قابل جابه‌جایی نیست (`409 BIZ-004`)؛ نگه‌داشتن سررسیدشده اول `EXPIRED` و سپس `409 BIZ-004` با پیام «مهلت پرداخت این نوبت تمام شده است» و نوبت `EXPIRED` هم `409 BIZ-004` | فقط طرفین | `RescheduleAppointmentRequest` | `AppointmentResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-002`/`BIZ-003`/`BIZ-004` (از جمله `PENDING_PAYMENT`/`EXPIRED`)، ۴۲۲ `BIZ-010`/`VAL-010` فقدان تعرفه یا سیاست کارمزد |
| `PATCH /appointments/{id}/cancel` | لغو تا وقتی فعال و پیش از شروع؛ لغو `PENDING_PAYMENT` بدون جریمه و بدون رکورد مالی/اعلان؛ نگه‌داشتن سررسیدشده اول `EXPIRED` و سپس `409 BIZ-004` با پیام «مهلت پرداخت این نوبت تمام شده است» | فقط طرفین | `CancelAppointmentRequest` اختیاری | `AppointmentResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` |
| `PATCH /appointments/{id}/complete` | بستن ویزیت توسط پزشک | `ROLE_DOCTOR` + مالک | — | `AppointmentResponse` (نمای پزشک) | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` نه `CONFIRMED`، ۴۲۲ هنوز شروع نشده |
| `PUT /appointments/{id}/share-summary` | بیمار ارزیابی را وصل/قطع می‌کند | `ROLE_PATIENT` + مالک | `ShareSummaryRequest` | `AppointmentResponse` (نمای بیمار) | ۲۰۰ | ۴۰۴، ۴۲۲ `BIZ-010` ارزیابی متعلق به خودش نیست |

### ۵.۶.۱ پرداخت نوبت و کیف پول — `payment/api/PaymentController.java` و `wallet/api/WalletController.java`

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `GET /wallet` | کیف پول بیمار و ایجاد کیف با موجودی صفر در اولین دسترسی | `ROLE_PATIENT` | — | `WalletResponse` | ۲۰۰ | ۴۰۱، ۴۰۳ |
| `GET /wallet/transactions` | تاریخچهٔ دفتر کیف پول | `ROLE_PATIENT` | pageable | `PageResponse<WalletTransactionResponse>` | ۲۰۰ | ۴۰۱، ۴۰۳ |
| `GET /payments/me/transactions` | تاریخچهٔ فقط‌خواندنی پرداخت‌های نوبت و بازپرداخت‌های لغو از رکوردهای موجود پرداخت/بازپرداخت؛ هر بازپرداخت مبلغ واقعی، وضعیت، مقصد `WALLET`/`GATEWAY` و جریمهٔ لغوی جداگانه دارد؛ رکورد تکراری نمی‌سازد | `ROLE_PATIENT` + مالک | pageable | `PageResponse<PatientFinancialTransactionResponse>` | ۲۰۰ | ۴۰۱، ۴۰۳ |
| `POST /wallet/topup` | شروع شارژ کیف پول با درگاه Mock | `ROLE_PATIENT` | `PaymentInitiateRequest` | `PaymentInitiateResponse` | ۲۰۱ | ۴۲۲ `VAL-010`، ۵۰۳ `SRV-002` |
| `POST /payments/appointments/{appointmentId}/wallet` | پرداخت نوبت از کیف پول به مبلغ کامل GROSS از snapshot نوبت (تعرفهٔ خالص + کارمزد)؛ برای `PENDING_PAYMENT` با مهلت باز نوبت `CONFIRMED` و `finalizeConfirmation` اجرا می‌شود؛ پاسخ `appointmentId` و `appointmentStatus` دارد؛ نوبت `CONFIRMED` قدیمی با snapshot مالی معتبر بدون تغییر وضعیت و بدون finalize مجدد پذیرفته می‌شود؛ برداشت کیف پول برابر GROSS، تخصیص پزشک برابر NET و سهم پلتفرم برابر کارمزد است | `ROLE_PATIENT` + مالک | — | `PaymentResponse` | ۲۰۰ | ۴۰۳، ۴۰۴، ۴۰۹ `BIZ-004` (مهلت تمام‌شده با پیام «مهلت پرداخت این نوبت تمام شده است»، `EXPIRED`، `CANCELLED`، `COMPLETED`، تلاش پرداخت تکراری)، ۴۲۲ `BIZ-010` (موجودی ناکافی، نوبت قدیمی بدون snapshot مالی که باید لغو و دوباره رزرو شود، یا snapshot ناسازگار/پزشک نامعتبر) |
| `POST /payments/appointments/{appointmentId}/initiate` | شروع پرداخت نوبت با درگاه Mock به مبلغ کامل GROSS از snapshot نوبت؛ فقط `PENDING_PAYMENT` با مهلت باز یا `CONFIRMED` قدیمی با snapshot مالی معتبر؛ نوبت بدون snapshot مالی جدید با `422 BIZ-010` رد و به لغو و رزرو مجدد راهنمایی می‌شود | `ROLE_PATIENT` + مالک | — | `PaymentInitiateResponse` | ۲۰۱ | ۴۰۳، ۴۰۴، ۴۰۹ `BIZ-004` (مهلت تمام‌شده/`EXPIRED`/`CANCELLED`/`COMPLETED`/پرداخت در حال انجام یا تأییدشده)، ۴۲۲ `BIZ-010` (نبود snapshot مالی معتبر/ناسازگار)، ۵۰۳ |
| `GET /payments/callback` | callback عمومی درگاه Mock؛ موفقیت تأییدشده نوبت `PENDING_PAYMENT` مهلت‌دار را `CONFIRMED` و finalize می‌کند؛ callback دیررس روی `EXPIRED`/`CANCELLED` کل مبلغ را از مسیر `refundLateCollection` برمی‌گرداند؛ callback تکراری idempotent است | عمومی | `paymentId`، `success`، `authority`، `gatewayReference` اختیاری | `PaymentCallbackResponse` | ۲۰۰ | ۵۰۳ `SRV-002` |
| `GET /payments/{id}` | جزئیات پرداخت برای مالک یا مدیر | مالک یا `ROLE_ADMIN` | — | `PaymentResponse` (شامل `appointmentId` و `appointmentStatus`) | ۲۰۰ | ۴۰۱، ۴۰۴ |

---

## ۵.۷ جلسات، پیشنهادها، نظرات، خلاصهٔ به‌اشتراک‌گذاشته

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `GET /appointments/{id}/session` | جزئیات حضور؛ آدرس ورود فقط داخل پنجره | فقط طرفین | — | `SessionInfoResponse` | ۲۰۰ | ۴۰۳ `AUTH-011`/`AUTH-012` بیرون پنجره، ۴۰۴، ۴۰۹ `BIZ-004` لغو/تکمیل‌شده |
| `PUT /appointments/{id}/session/link` | با `JaaS` فعال `422 BIZ-010` می‌دهد؛ با `JaaS` غیرفعال لینک را ذخیره می‌کند و `joinUrl`/`meeting` تهی برمی‌گرداند | `ROLE_DOCTOR` + مالک | `SessionLinkRequest{joinUrl}` | `SessionInfoResponse` | ۲۰۰ (فقط `JaaS` غیرفعال) | ۴۰۴، ۴۰۹ `BIZ-004`، ۴۲۲ `BIZ-010` (حضوری یا `JaaS` فعال) |
| `GET /appointments/{id}/attendance-report` | گزارش حضور از رویدادهای `JaaS` | طرفین نوبت | — | `AttendanceReportResponse` | ۲۰۰ | ۴۰۴، ۴۲۲ حضوری |
| `POST /voice-assistant/appointments` (JSON) | تحلیل متن به پیشنهاد `DRAFT` | هر نقش | `VoiceBookingRequest{text}` | `VoiceBookingResponse{transcript,proposal}` | ۲۰۱ | ۴۲۲ `BIZ-010` متن خالی |
| `POST /voice-assistant/appointments` (multipart، part با نام `audio`) | تبدیل گفتار سپس تحلیل | هر نقش | فایل `audio` | `VoiceBookingResponse` | ۲۰۱ | ۴۱۳ `VAL-003`، ۴۱۵ `VAL-002`، ۴۲۲، ۵۰۳ `SRV-002` |
| `GET /voice-assistant/appointments/{proposalId}` | خواندن یک پیشنهاد؛ پیش‌نویس کهنه `EXPIRED` می‌شود | مالک | — | `BookingProposalResponse` | ۲۰۰ | ۴۰۴ |
| `PUT /voice-assistant/appointments/{proposalId}` | اصلاح پزشک/اسلات/نوع | مالک | `UpdateBookingProposalRequest` | `BookingProposalResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-002`/`BIZ-004`، ۴۲۲ |
| `POST /voice-assistant/appointments/{proposalId}/confirm` | رزرو اسلات پیشنهادی به صورت `PENDING_PAYMENT` (جلسه/یادآوری/اعلان تا تأیید پرداخت ساخته نمی‌شود) | مالک | `ConfirmBookingProposalRequest` اختیاری | `BookAppointmentResponse` + `Location` | ۲۰۱ | ۴۰۴، ۴۰۹، ۴۲۲ |
| `DELETE /voice-assistant/appointments/{proposalId}` | علامت `REJECTED` روی پیشنهاد | مالک | — | — | ۲۰۴ | ۴۰۴، ۴۰۹ `BIZ-004` |
| `POST /appointments/{id}/review` | ثبت نظر روی ویزیت تکمیل‌شده (بدون تأیید) | `ROLE_PATIENT` + مالک | `CreateReviewRequest{rating,comment}` | `ReviewResponse` | ۲۰۱ | ۴۰۴، ۴۰۹ `BIZ-001` قبلاً نظر داده، ۴۲۲ تکمیل‌نشده |
| `GET /doctors/{id}/reviews` | نظرات تأییدشدهٔ پزشک `VERIFIED` | عمومی | pageable (پیش‌فرض `createdAt,desc`) | `PageResponse<ReviewResponse>` | ۲۰۰ | ۴۰۴ |
| `DELETE /reviews/{id}` | حذف نظر خود نویسنده | نویسندهٔ احرازشده | — | — | ۲۰۴ | ۴۰۴ |
| `GET /doctors/me/appointments/{id}/patient-summary` | خلاصهٔ ارزیابی به‌اشتراک‌گذاشته | `ROLE_DOCTOR` + مالک | — | `SharedSummaryResponse` | ۲۰۰ | ۴۰۳ `AUTH-011` به اشتراک گذاشته نشده، ۴۰۴ |

---

## ۵.۸ یادآوری‌ها، برنامه — `reminder/api/*.java`

یادآور دیگر توسط کاربر ساخته نمی‌شود: با ثبت نوبت (یا تغییر زمانش) به‌صورت خودکار ساخته و فعال می‌شود،
زمانش `شروع نوبت − مدت تنظیم‌شده` است و با لغو نوبت لغو می‌شود. تنها ویرایش کاربر، تعیین زمان اختصاصی
همان یادآور و خاموش‌کردن اعلان آن است.

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `GET /reminders` | یادآوری‌های نوبت‌های خود با فیلتر `status`/`type`/`from`/`to` | هر نقش | `ReminderFilterParams` + pageable | `PageResponse<ReminderResponse>` | ۲۰۰ | ۴۲۲ `VAL-010` اگر `from` بعد از `to` باشد |
| `GET /reminders/today` | وقوع‌های روز محلی | هر نقش | — | `List<ReminderOccurrenceResponse>` | ۲۰۰ | ۴۰۱ |
| `GET /reminders/{id}` | یک یادآوری خود | مالک | — | `ReminderResponse` | ۲۰۰ | ۴۰۴ |
| `PATCH /reminders/{id}/complete` | `COMPLETED` + اکشن `DONE`؛ پس از آن هیچ تغییری دوباره فعالش نمی‌کند | مالک | — | `ReminderResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` |
| `PATCH /reminders/{id}/dismiss` | خاموش‌کردن اعلان پیش از نوبت: `DISMISSED` + اکشن `DISMISS`؛ فقط `CONFIRMED` | مالک | — | `ReminderResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` |
| `PATCH /reminders/{id}/lead-time` | تنظیمات همان یادآور: کلید فعال/غیرفعال و فاصلهٔ ارسال به‌صورت ساعت و دقیقهٔ مستقل: `remindAt = startAt − (hours × 60 + minutes)`، پاک‌شدن `notificationSentAt`، `DISMISSED` برای خاموش و `CONFIRMED` برای روشن | مالک | `UpdateReminderLeadTimeRequest{active, hours, minutes}` | `ReminderResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` یادآوری لغو/تکمیل‌شده، ۴۲۲ `VAL-010` ساعت خارج از ۰…۲۴ یا دقیقه خارج از ۰…۵۹ یا مجموع خارج از ۵…۱۴۴۰، یا `BIZ-010` زمان گذشته (فقط یادآور روشن) / نوبت شروع‌شده یا لغوشده |
| `GET /schedule` | یک روز محلی: یادآوری‌ها + نوبت‌های لغونشده | هر نقش | `date` (`YYYY-MM-DD`، پیش‌فرض امروز) | `ScheduleResponse` | ۲۰۰ | ۴۰۱ |

`ReminderResponse` و `ReminderOccurrenceResponse` علاوه بر زمان یادآور، `appointmentStartAt`،
`leadTimeMinutes` مؤثر و `leadTimeCustomized` را برمی‌گردانند تا صفحهٔ یادآوری‌ها بدون درخواست اضافه کار
کند. نبود `leadTimeMinutes` اختصاصی یعنی «از تنظیم کلی کاربر پیروی کن» و همان ردیف‌ها با تغییر
`PUT /users/me/preferences` دوباره محاسبه می‌شوند.

`ReminderResponse` همچنین `active` (کلید روشن/خاموش همان یادآور)، `remindBeforeHours` و
`remindBeforeMinutes` را دارد؛ ساعت و دقیقه همیشه تقسیم همان `leadTimeMinutes` مؤثر هستند و ستون‌های
`is_active`، `remind_before_hours` و `remind_before_minutes` (Migration `V17`) منبع ذخیرهٔ آن‌اند.
یادآور غیرفعال با وجود داشتن زمان، هرگز توسط `ReminderDispatchScheduler` ارسال نمی‌شود و هنگام ارسال هم
وضعیتش دوباره خوانده می‌شود.

---

## ۵.۹ اعلان‌ها — `notification/api/NotificationController.java`

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `GET /notifications` | فید خود، جدیدترین اول | هر نقش | `unreadOnly` (پیش‌فرض false) + pageable (`createdAt,desc`) | `PageResponse<NotificationResponse>` | ۲۰۰ | ۴۰۱ |
| `PATCH /notifications/{id}/read` | علامت‌گذاری یکی به‌عنوان خوانده (idempotent) | مالک | — | `NotificationResponse` | ۲۰۰ | ۴۰۴ |
| `POST /notifications/read-all` | علامت‌گذاری کل فید خوانده‌نشده | هر نقش | — | — | ۲۰۴ | ۴۰۱ |

---

## ۵.۱۰ ارزیابی‌ها — `assessment/api/AssessmentController.java`

| متد + مسیر | هدف | احراز هویت | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|---|
| `POST /assessments` | تحلیل، ذخیره و بازگرداندن با سلب مسئولیت | هر نقش | `AssessmentRequest{text}` | `AssessmentResponse` | ۲۰۱ | ۴۰۴، ۴۲۲ `VAL-010` |
| `POST /assessments/voice` | تبدیل گفتار سپس تحلیل | هر نقش | `audio` | `VoiceAssessmentResponse` | ۲۰۱ | ۴۱۳، ۴۱۵، ۴۲۲، **۵۰۳ `SRV-002`** |
| `GET /assessments` | تاریخچهٔ خود | هر نقش | pageable (`createdAt,desc`) | `PageResponse<AssessmentResponse>` | ۲۰۰ | ۴۰۱ |
| `GET /assessments/{id}` | یک ارزیابی خود | مالک | — | `AssessmentResponse` | ۲۰۰ | ۴۰۴ |
| `POST /assessments/{id}/book` | ساخت پیشنهاد پیش‌نویس از پیشنهاد تخصص | مالک | `sessionType` اختیاری | `BookingProposalResponse` | ۲۰۱ | ۴۰۴، ۴۲۲ `BIZ-010` بدون تخصص / اضطراری |
| `POST /assessments/{id}/feedback` | امتیاز سودمندی ۱–۵، یک‌بار | مالک | `AssessmentFeedbackRequest` | `AssessmentResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` قبلاً امتیاز داده |
| `DELETE /assessments/{id}` | حذف دادهٔ سلامت ذخیره‌شده | مالک | — | — | ۲۰۴ | ۴۰۴ |

---

## ۵.۱۱ مدیریت — `admin/api/AdminController.java`

`@PreAuthorize("hasRole('ADMIN')")` در سطح کلاس.

| متد + مسیر | هدف | درخواست | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|
| `GET /admin/doctors` | صف تأیید بر اساس وضعیت | `status` اختیاری، pageable (`createdAt,desc`) | `PageResponse<AdminDoctorSummaryResponse>` | ۲۰۰ | ۴۰۳ |
| `PATCH /admin/doctors/{id}/verify` | تأیید؛ اطلاع به پزشک | — | `AdminDoctorSummaryResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` قبلاً تأیید شده |
| `PATCH /admin/doctors/{id}/reject` | رد با دلیل؛ اطلاع به پزشک | `AdminRejectDoctorRequest` | `AdminDoctorSummaryResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` تأییدشده |
| `PATCH /admin/users/{id}/status` | فعال/غیرفعال کردن حساب | `AdminUpdateUserStatusRequest{isActive}` | `UserSummaryResponse` | ۲۰۰ | ۴۰۴، ۴۲۲ `BIZ-010` حساب خود |
| `POST /admin/specialties` | افزودن تخصص | `AdminSpecialtyRequest{name}` | `SpecialtyResponse` | ۲۰۱ | ۴۰۹ `BIZ-001` |
| `PUT /admin/specialties/{id}` | تغییر نام تخصص | `AdminSpecialtyRequest` | `SpecialtyResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-001` |
| `GET /admin/reviews` | صف بازبینی | `isApproved` اختیاری، pageable (`createdAt,desc`) | `PageResponse<AdminReviewSummaryResponse>` | ۲۰۰ | ۴۰۳ |
| `PATCH /admin/reviews/{id}/approve` | انتشار نظر | — | `AdminReviewSummaryResponse` | ۲۰۰ | ۴۰۴، ۴۰۹ `BIZ-004` |
| `GET /admin/assessment-scenarios` | مجموعهٔ سناریوی KPI-6 از classpath | — | `List<AssessmentScenarioResponse>` | ۲۰۰ | ۴۰۳ |

---

## ۵.۱۲ جغرافیا — `location/api/LocationController.java`

| متد + مسیر | هدف | احراز هویت | پاسخ | موفقیت | خطاها |
|---|---|---|---|---|---|
| `GET /locations/provinces` | همهٔ استان‌ها به ترتیب الفبا | عمومی | `List<ProvinceResponse>` | ۲۰۰ | — |
| `GET /locations/provinces/{id}/cities` | شهرهای یک استان | عمومی | `List<CityResponse>` | ۲۰۰ | ۴۰۴ `RES-001` |
| `GET /locations/cities/{id}/districts` | مناطق پزشکان تأییدشدهٔ آن شهر | عمومی | `List<DistrictResponse>` | ۲۰۰ | ۴۰۴ `RES-001` |

---

## ۵.۱۳ از endpoint تا سرویس، ریپازیتوری و موجودیت

این جدول کوتاه‌ترین مسیر از یک URL تا SQLی است که آن را سرو می‌کند. `AR` = `AppointmentRepository`،
`ASR` = `AiAssessmentRepository`، `AVR` = `AvailabilitySlotRepository`، `BPR` =
`BookingProposalRepository`، `DR` = `DoctorRepository`، `DRR` = `DoctorReviewRepository`، `NR` =
`NotificationRepository`، `RTR` = `RefreshTokenRepository`، `REMR` = `ReminderRepository`،
`UPR` = `UserPreferenceRepository`، `UR` = `UserRepository`، `VSR` =
`VirtualSessionRepository`.

| گروه endpoint | متد کنترلر | متد سرویس | ریپازیتوری‌ها | موجودیت‌های درگیر |
|---|---|---|---|---|
| `/auth/register*` | `sendRegistrationCode`، `verifyRegistrationCode`، `register` | `AuthService.*` | `UR`، `RoleRepository`، `UPR`، `RTR` | `users`، `roles`، `user_preferences`، `refresh_tokens` |
| `/auth/doctor/register` | `registerDoctor` | `AuthService.registerDoctor` | `UR`، `RoleRepository`، `UPR`، `DR`، `SpecialtyRepository` | + `doctors`، `addresses` |
| `/auth/password/*` | `sendPasswordResetCode`، `verifyPasswordResetCode`، `resetPassword` | `AuthService.*` | `UR`، `RTR` | `users`، `refresh_tokens` |
| `/auth/login` | `login` | `AuthService.login` | `UR`، `DR`، `RTR` | `users`، `refresh_tokens` |
| `/auth/refresh` | `refresh` | `AuthService.refresh` | `RTR` | `refresh_tokens` |
| `/auth/logout` | `logout` | `AuthService.logout` | `RTR` | `refresh_tokens` |
| `/users/me*` | `profile`، `updateProfile`، `changePassword`، `deleteAccount`، `preferences`، `updatePreferences`، `dataExport` | `UserService.*` | `UR`، `UPR`، `RTR`، `DR`، `REMR`، `AR`، `ASR`، `BPR`، `NR` | `users`، `user_preferences`، `refresh_tokens`، + خواندن `reminders`، `appointments`، `ai_assessments`، `booking_proposals`، `notifications` |
| `/specialties` | `list` | `SpecialtyService.list` | `SpecialtyRepository` | `specialties` |
| `/doctors` (جست‌وجو) | `search` | `DoctorService.search` | `DR.findAll(DoctorSpecifications.verified)`، `DRR.summarizeApproved` | `doctors`، `users`، `specialties`، `addresses`، `cities`، `provinces`، `availability_slots` (EXISTS) |
| `/doctors/nearby` | `nearby` | `DoctorService.nearby` | `DR.findNearbyVerified` | همان بالا |
| `/doctors/{id}` | `publicProfile` | `DoctorService.publicProfile` | `DR.findByIdAndVerificationStatus`، `DRR.summarizeApproved` | `doctors`، `users`، `specialties` |
| `/doctors/me/profile` | `ownProfile`، `updateOwnProfile` | `DoctorService.*` | `DR.findByUserId`، `SpecialtyRepository`، `DRR` | `doctors`، `addresses` |
| `/doctors/me/appointments` | `ownAppointments` | `AppointmentService.listForDoctor` | `DR.findByUserId`، `AR.findAll(AppointmentSpecifications.heldByDoctor)` | `appointments`، `users`، `doctors`، `availability_slots` |
| `/doctors/me/slots*` | `create`، `bulkCreate`، `listOwnSlots`، `update`، `delete` | `AvailabilitySlotService.*` | `DR`، `AVR`، `AR.existsBySlotId*` | `availability_slots`، `appointments` |
| `/doctors/{id}/slots`، `/next-available` | `publicSlots`، `nextAvailable` | `AvailabilitySlotService.*` | `DR`، `AVR`، `AR` | `availability_slots` |
| `/appointments/preview` | `preview` | `AppointmentService.preview` | `AVR.findById`، `UPR.findByUserId` | `availability_slots`، `user_preferences` |
| `POST /appointments` | `book` | `AppointmentService.book` | `AVR.findByIdForUpdate`، `AR.existsPatientOverlap`، `ASR`، `AR.save` | `appointments` (تا تأیید پرداخت: بدون `virtual_sessions`، `reminders` و `notifications`) |
| `GET /appointments`، `/appointments/{id}` | `listOwn`، `get` | `AppointmentService.*` | `AR.findAll(AppointmentSpecifications.ownedBy)`، `AR.findByIdForParty` | `appointments` |
| `/appointments/{id}/reschedule` | `reschedule` | `AppointmentService.reschedule` | `AR.findByIdForParty`، `AVR.findByIdForUpdate`، `AR.save`، `REMR`، `VSR` | `appointments`، `reminders`، `virtual_sessions` |
| `/appointments/{id}/cancel` | `cancel` | `AppointmentService.cancel` | `AR`، `REMR`، `VSR`، `AVR` (آزادسازی اتاق) | `appointments`، `reminders`، `virtual_sessions`، `availability_slots` |
| `/appointments/{id}/complete` | `complete` | `AppointmentService.complete` | `AR.findByIdAndDoctorUserId`، `VSR` | `appointments`، `virtual_sessions`، `notifications` |
| `/appointments/{id}/share-summary` | `shareSummary` | `AppointmentService.shareSummary` | `AR.findByIdAndPatientId`، `ASR` | `appointments` |
| `/appointments/{id}/session` | `session` | `SessionService.session` | `AR.findByIdForParty`، `VSR` | `appointments`، `virtual_sessions`، `availability_slots` |
| `/appointments/{id}/session/link` | `updateLink` | `SessionService.updateLink` | `AR.findByIdAndDoctorUserId`، `AVR` | `availability_slots` |
| `/voice-assistant/appointments*` | `createFromText`، `createFromAudio`، `get`، `update`، `confirm`، `reject` | `BookingProposalService.*` | `BPR`، `DR`، `AVR`، `AR`، `SpecialtyRepository`، `UR` | `booking_proposals`، `appointments` |
| `/appointments/{id}/review`، `/reviews/{id}` | `create`، `delete` | `ReviewService.*` | `AR.findByIdAndPatientId`، `DRR`، `UR` | `doctor_reviews` |
| `/doctors/{id}/reviews` | `listForDoctor` | `ReviewService.listForDoctor` | `DR`، `DRR.findApprovedByDoctor` | `doctor_reviews` |
| `/doctors/me/appointments/{id}/patient-summary` | `patientSummary` | `SharedSummaryService.patientSummary` | `AR.findByIdAndDoctorUserId` | `appointments`، `ai_assessments` |
| `/reminders*` | `list`، `today`، `get`، `complete`، `dismiss`، `setLeadTime` | `ReminderService.*` | `REMR`، `UPR`، `AR` | `reminders` |
| `/schedule` | `schedule` | `ReminderService.schedule` | `REMR.findRelevantForDay`، `AR.findAll(AppointmentSpecifications.ownedBy)` | `reminders`، `appointments` |
| `/notifications*` | `feed`، `markRead`، `markAllRead` | `NotificationService.*` | `NR` | `notifications` |
| `/assessments*` | `create`، `createFromAudio`، `history`، `get`، `book`، `feedback`، `delete` | `AssessmentService.*` | `ASR`، `UR`، `SpecialtyRepository`، `BPR` (از طریق `BookingProposalService`) | `ai_assessments`، `booking_proposals` |
| `/admin/*` | ۹ هندلر | `AdminService.*` | `DR`، `UR`، `SpecialtyRepository`، `DRR` | `doctors`، `users`، `specialties`، `doctor_reviews`، `notifications` |
| `/locations/*` | `provinces`، `cities`، `districts` | `LocationService.*` | `ProvinceRepository`، `CityRepository`، `DR` | `provinces`، `cities`، `addresses`، `doctors` |

---

## ۵.۱۴ مسیر اجرا، به‌صورت مشخص

مسیر عمومی چنین است:

```
درخواست HTTP
  → Tomcat → فیلتر CORS
  → JwtAuthenticationFilter (هدر یا کوکی → اعتبارسنجی JWT → زنده‌بودن در Redis → فعال‌بودن حساب)
  → FilterSecurityInterceptor (قواعد عمومی / authenticated)
  → @PreAuthorize (نقش)
  → متد کنترلر  (@Valid body / @ModelAttribute برای شیء کوئری، @AuthenticationPrincipal)
  → متد سرویس      (تراکنش شروع می‌شود؛ مالکیت + قواعد کسب‌وکار)
  → متد ریپازیتوری   (JPQL / derived query؛ fetch با @EntityGraph)
  → JDBC → PostgreSQL
  → موجودیت‌ها
  → Mapper              (موجودیت → record پاسخ)
  → کنترلر record را برمی‌گرداند
  → Jackson سریال می‌کند → پاسخ HTTP
```

### ردیابی الف — `POST /appointments` (رزرو)

1. `AppointmentController.book` مقدار `BookAppointmentRequest` + `HamyarPrincipal` را می‌گیرد.
2. `AppointmentService.book(userId, request)` (`@Transactional`):
   `UserRepository.findById` → `AvailabilitySlotRepository.findByIdForUpdate` (قفل ردیف) →
   `requireSlotDoctor` (تأییدشده + پذیرش نوبت) → `resolveType` (حالت `BOTH` نیاز به انتخاب صریح دارد) →
   `expireDueForSlot` و `expireDueForPatient` (انقضای اتمیک نگه‌داشتن‌های سررسیدشده) →
   `requireBookable` (کوئری زمان‌دار `existsActiveBySlotIdAt`) (باز، آینده، بدون نوبت فعال روی اسلات) →
   `AppointmentRepository.existsPatientOverlap` → `AiAssessmentRepository.findByIdAndUserId` →
   `AppointmentMapper.toNewAppointmentFromSlot` (وضعیت `PENDING_PAYMENT`) → `snapshotPrice` →
   `paymentExpiresAt = Instant.now(clock) + hamyar.appointment.payment-timeout-minutes` →
   `AppointmentRepository.save` → `AuditService.recordActor`. در این مرحله هیچ جلسهٔ مجازی، یادآوری یا
   اعلان `APPOINTMENT_BOOKED` ساخته نمی‌شود؛ این اثرها در `AppointmentService.finalizeConfirmation`
   بعد از تأیید پرداخت (پرداخت از کیف پول یا callback موفق درگاه، در همان تراکنش) اجرا می‌شوند.
3. `AppointmentMapper.toBookResponse` مقدار `BookAppointmentResponse` را با `paymentExpiresAt` و
   `reminderIds` خالی می‌سازد.
4. کنترلر آن را در `ResponseEntity.created(Location: /appointments/{id})` می‌پیچد.

جریان کلی رزرو: `رزرو → PENDING_PAYMENT → پرداخت تا N دقیقه` (پیش‌فرض ۱۵ دقیقه).
پرداخت موفق از کیف پول (`POST /payments/appointments/{id}/wallet`) یا callback موفق درگاه Mock نوبت را در
همان تراکنش `CONFIRMED` می‌کند و `finalizeConfirmation` (جلسهٔ مجازی، یادآوری، اعلان `APPOINTMENT_BOOKED`
برای بیمار و پزشک) را اجرا می‌کند. اگر مهلت گذشته باشد، ابتدا `EXPIRED` ثبت و `409 BIZ-004` با پیام
«مهلت پرداخت این نوبت تمام شده است» برگردانده می‌شود؛ callback دیررس برای نوبت `EXPIRED` یا `CANCELLED`
فقط کل مبلغ را از مسیر `refundLateCollection` به‌صورت بازپرداخت شبیه‌سازی‌شده در صف قرار می‌دهد و
allocation/تأیید/اعلان نمی‌سازد.

انقضای lazy: هر خواندن یا نوشتن مرتبط (رزرو، پیشنهاد رزرو، ویرایش/حذف اسلات، لغو، جابه‌جایی،
`GET /appointments`، `GET /appointments/{id}`، `GET /doctors/me/appointments`) نگه‌داشتن‌های
`PENDING_PAYMENT` سررسیدشده را به `EXPIRED` می‌برد (`expireIfDue` روی موجودیت یا متدهای bulk
`expireDueForSlot`/`expireDueForPatient`/`expireDueForDoctor`). خواندن‌های اسلات، اولین زمان آزاد،
`nearby` و `preview` با شرط زمان‌دار `payment_expires_at > now` نگه‌داشتن سررسیدشده را آزاد می‌بینند.

Scheduler انقضا (`AppointmentPaymentExpiryScheduler`): به‌صورت دوره‌ای با `fixedDelay` از
`hamyar.appointment.payment-expiry.scan-interval-ms` (پیش‌فرض ۳۰ ثانیه) و `batch-size` (پیش‌فرض ۵۰)
اجرا می‌شود و با `hamyar.appointment.payment-expiry.enabled=false` کاملاً غیرفعال می‌شود. نوبت‌های
`PENDING_PAYMENT` سررسیدشده را در تراکنش جداگانه و با قفل `FOR UPDATE SKIP LOCKED` به `EXPIRED`
می‌برد؛ سپس برای هر نوبت `EXPIRED` که هنوز اعلان نگرفته (چه با Scheduler و چه با انقضای lazy) دقیقاً
یک اعلان درون‌برنامه‌ای `APPOINTMENT_PAYMENT_EXPIRED` برای بیمار با `entityType=APPOINTMENT` و
`entityId=appointmentId` می‌سازد و `payment_expiry_notified_at` را ست می‌کند. متن اعلان («مهلت پرداخت
نوبت تمام شد» / لغو رزرو با ذکر نام پزشک و امکان رزرو دوباره) قیمت یا اطلاعات مالی ندارد و به پزشک
اعلانی فرستاده نمی‌شود. پرداخت‌های `PENDING` درگاه برای نوبت‌های `EXPIRED`/`CANCELLED` هم در همین
دوره با `PaymentService.expirePending` منقضی می‌شوند؛ callback موفق دیررس همچنان از مسیر
`refundLateCollection` کل مبلغ را برمی‌گرداند و allocation/تأیید/اعلان نمی‌سازد.

### ردیابی ب — `GET /doctors` (جست‌وجو)

1. `DoctorController.search` مقدار `DoctorSearchParams` را با `@Valid @ModelAttribute` و `Pageable` را با
   `SortWhitelistArgumentResolver` bind می‌کند.
2. `DoctorService.search` مقدار `date` را به بازهٔ `[dayStart, dayEnd)` در `Asia/Tehran` تبدیل می‌کند،
   `name` را trim، `district` را با `Address.keyOf` نرمال و `ConsultationType` را با `SlotTypes.of` به
   `SlotSessionType` map می‌کند.
3. `DoctorRepository.findAll(DoctorSpecifications.verified(...))` یک کوئری Criteria با `@EntityGraph` روی
   `user, specialty, address, address.city, address.city.province` اجرا می‌کند؛ هر فیلتر اختیاری که مقدار
   نداشته باشد به کوئری اضافه نمی‌شود.
4. برای هر پزشک، `DoctorService.toProfile` متد `DoctorReviewRepository.summarizeApproved` را صدا می‌زند
   (یک کوئری aggregate برای هر ردیف — نکتهٔ N+1 در
   [15-architectural-evaluation.md](15-architectural-evaluation.md)).
5. `PageMapper.toPageResponse` صفحه را در `PageResponse` می‌پیچد.

### ردیابی ج — `PATCH /reminders/{id}/complete`

1. `ReminderController.complete` → `ReminderService.complete` (`@Transactional`).
2. `ReminderRepository.findByIdAndUserId` (مالکیت در کوئری، در غیر این صورت ۴۰۴).
3. `requireConfirmed` → `409 BIZ-004` برای هر حالت دیگر.
4. `reminder.setStatus(COMPLETED)`، `setCompletedAt(now)`، `save`.
5. `ReminderMapper.toResponse(reminder, now)` → `ReminderResponse`.

## ۵.۱۵ قابلیت تیکت پشتیبانی

مسیرهای کاربر (`PATIENT`/`DOCTOR`) زیر `/tickets` و مسیرهای مدیریت زیر `/admin/tickets` هستند. جزئیات کامل قرارداد در `docs/api/openapi.yaml` (تگ‌های `Tickets` و `Admin Tickets`) و راهنمای فارسی در `docs/features/tickets.md` آمده است؛ خلاصهٔ معماری:

| متد و مسیر | دسترسی | توضیح |
|---|---|---|
| `POST /tickets` | `PATIENT`, `DOCTOR` | ثبت تیکت با وضعیت اولیه `OPEN`؛ پاسخ 201 با `TicketDetailResponse` |
| `GET /tickets` | `PATIENT`, `DOCTOR` | فهرست تیکت‌های خود کاربر با `status`, `category`, `page`, `size` (حداکثر 100) |
| `GET /tickets/meta` | `PATIENT`, `DOCTOR` | دسته‌ها و انواع مشکل مجاز نقش کاربر با برچسب فارسی |
| `GET /tickets/{id}` | `PATIENT`, `DOCTOR` | جزئیات تیکت خود کاربر همراه `resolvedAt` و پاسخ‌ها؛ تیکت دیگران 404 `RES-001` |
| `GET /admin/tickets` | `ADMIN` | فهرست صفحه‌بندی‌شده با فیلترهای `status`, `category`, `issueType`, `userRole`, `priority`, `assignedToMe`, `unassigned`, `q`, `sort`, `page`, `size` |
| `GET /admin/tickets/stats` | `ADMIN` | شمارش وضعیت‌ها و تیکت‌های بدون مسئول |
| `GET /admin/tickets/{id}` | `ADMIN` | جزئیات کامل با اطلاعات تماس ثبت‌کننده و پیام‌ها با هویت فرستنده |
| `PATCH /admin/tickets/{id}/status` | `ADMIN` | تغییر وضعیت با `status` و `note` (برای `RESOLVED`/`REJECTED` الزامی) |
| `PATCH /admin/tickets/{id}/priority` | `ADMIN` | تغییر یا حذف اولویت (`priority: null`) فقط روی تیکت فعال |
| `POST /admin/tickets/{id}/messages` | `ADMIN` | پاسخ ادمین؛ 201 با `AdminTicketMessageResponse` |

**قوانین اعتبارسنجی و ارتباط‌ها**

- `subject` پس از trim بین 1 تا 150 و `description` بین 10 تا 2000 کاراکتر است. `issueType` باید با `category` و نقش کاربر در `TicketIssuePolicy` سازگار باشد، وگرنه 422 `VAL-010`.
- بیمار فقط می‌تواند تراکنش کیف پول خودش را در دستهٔ `WALLET_TRANSACTION` ارجاع دهد و پزشک فقط تراکنش مالی خودش را؛ هر دو اختیاری‌اند. در `APPOINTMENT_SESSION` ارجاع `appointmentId` الزامی است و نوبت باید متعلق به کاربر باشد (بیمار از `patientId`، پزشک از `doctorUserId`). در `OTHER` هیچ ارجاعی مجاز نیست. ارجاع متعلق به کاربر دیگر یا ناموجود 404 `RES-001` است.
- تیکت فعال تکراری برای همان تراکنش یا نوبت 409 `BIZ-004` است.
- تغییر وضعیت فقط در انتقال‌های `OPEN → IN_REVIEW/REJECTED` و `IN_REVIEW → RESOLVED/REJECTED` مجاز است؛ هر انتقال دیگر یا هر تغییر روی تیکت بسته 409 `BIZ-004` است. `OPEN → IN_REVIEW` در صورت نبود مسئول، ادمین فعلی را مسئول می‌کند. `RESOLVED`/`REJECTED` مقدار `resolvedAt` را تنظیم می‌کند.
- پاسخ ادمین فقط روی تیکت فعال مجاز است؛ تیکت `OPEN` را `IN_REVIEW` می‌کند و ادمین پاسخ‌دهنده را مسئول می‌کند (از جمله انتقال از ادمین دیگر).
- `note` وضعیت `RESOLVED`/`REJECTED` و متن پاسخ ادمین به‌صورت `TicketMessage` ذخیره می‌شوند.

**اعلان‌ها و حریم خصوصی**

- تغییر وضعیت و پاسخ ادمین برای ثبت‌کننده اعلان `TICKET_UPDATED` با `NotificationEntityType.TICKET` و `entityId=ticketId` می‌سازند؛ تغییر اولویت اعلان نمی‌سازد.
- `TicketMapper` هویت فرستندهٔ غیر از مالک تیکت را هرگز برنمی‌گرداند و آن را با `senderType=SUPPORT` و برچسب「پشتیبان همیار」نمایش می‌دهد. پاسخ‌های ادمین در `AdminTicketMapper` شناسه، نام و نقش فرستنده را دارند.
- این سرویس‌ها هیچ وضعیت مالی، پرداخت یا بازگشت وجهی را تغییر نمی‌دهند.

**مجوزها**

- `SecurityConfig` مسیرهای `/tickets` و `/tickets/**` را فقط برای `PATIENT` و `DOCTOR` مجاز می‌کند و کلاس `AdminTicketController` با `@PreAuthorize("hasRole('ADMIN')")` محافظت می‌شود. `TicketService` نقش فراخوان را دوباره بررسی می‌کند و `AdminTicketService.requireAdmin` نقش واقعی کاربر را کنترل می‌کند. نقش `SUPPORT` وجود ندارد؛ فقط مقدار `TicketSenderType.SUPPORT` برای سمت پیام‌ها استفاده می‌شود.

**انتخاب تراکنش/نوبت و فرانت‌اند**

- فرانت‌اند (`TicketNewPage`) فهرست تراکنش‌های کیف پول، تراکنش‌های مالی پزشک و نوبت‌ها را با پارامترهای `page` و `size=20` از APIهای موجود می‌گیرد و امکان صفحه‌بندی تا رکوردهای قدیمی‌تر از 100 مورد اول را می‌دهد.
- صفحه‌های کاربر: `/tickets`, `/tickets/new`, `/tickets/:id`؛ صفحه‌های ادمین: `/admin/tickets`, `/admin/tickets/:id` با محافظ نقش در `App.jsx`.
- فعلاً پاسخ کاربر به تیکت وجود ندارد و فقط ادمین پاسخ می‌دهد.

## ۵.۱۶ نکات و اختلاف‌های سطح endpoint

- **هم‌خوانی Swagger با این سند:** توصیف‌های `@Operation` در کد Java برای هر عملیات، همان مسیر، متد،
  DTO و کدهای وضعیت این جدول‌ها را ذکر می‌کنند؛ این هم‌خوانی به‌صورت نمونه‌ای بازبینی شده است. تنها
  اختلاف شناخته‌شده، توصیف `PUT /users/me/password` است که ادعا می‌کند «هر توکن دسترسی» هم ابطال می‌شود،
  در حالی که `UserService.changePassword` فقط توکن‌های تمدید را ابطال می‌کند (نکتهٔ P4 در فصل ۱۵).
- **دو مجموعهٔ مستندات قدیمی با کد اختلاف داشتند.** `EndpointRouteCoverageTest` در ابتدا همان ۸۰ مسیر
  شماره‌گذاری‌شدهٔ Sprint را کدگذاری می‌کرد که وجود دارند و اکنون جدول آن ۱۰۲ مسیر، از جمله دو مسیر لینک
  جایگزین مشترک، را پوشش می‌دهد. مستندات قدیمی‌تر پروژه
  (`docs/api/Hamyar_API_Endpoints_by_Sprint.md` — که در این workspace موجود نیست) هنوز `ELDERLY`،
  مخاطبان خانوادگی و `PUT /appointments/{id}/reminders` را توصیف می‌کند که هیچ‌کدام وجود ندارند؛ در
  مقابل، مسیرهای بازیابی رمز و جغرافیا را که وجود دارند حذف کرده است. کد و این سند مرجع هستند.
- **`GET /` فایل `src/main/resources/static/index.html` را برمی‌گرداند**، یک صفحهٔ ابزاری که سه جریان
  احراز هویت را اجرا می‌کند. عمومی است (`SecurityConfig`)، توسط مدیریت منابع ایستای Spring سرو می‌شود و
  بخشی از API جیسون نیست.
- **دو هندلر `POST /voice-assistant/appointments`** آگاهانه‌اند: OpenAPI فقط یک عملیات برای هر متد+مسیر
  نگه می‌دارد، پس هندلر JSON توصیف هر دو را حمل می‌کند و هندلر multipart هیچ `@Operation` ندارد.
- **`OPTIONS`** توسط پیکربندی CORS مدیریت می‌شود (`allowedMethods` شامل آن است) و جداگانه مجوز نمی‌گیرد.
- **بدون نسخه‌بندی** (بدون `/v1`)، بدون ETag/`If-Match` (قفل خوش‌بینانه فقط وقتی عدم‌تطابق `@Version`
  داخل تراکنش تشخیص داده شود، به‌صورت ۴۰۹ ظاهر می‌شود).

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (جدول واقعی `endpoint`های ویدیوی فعلی شامل `GET /webhooks/jaas` و `GET /attendance-report`)، ب (نگاشت قابلیت‌های PRD به مسیرهای افزایشی) و ج (شکاف) اضافه شد.
- در نسخهٔ پیشین، رفتار `PUT /appointments/{id}/session/link` به‌صورت همیشگی `422 BIZ-010` ثبت شده بود؛ این ادعا کهنه است.
- **به‌روزرسانی Phase 1:** `GET /session` و `PUT /session/link` با `JaaS` فعال/غیرفعال اصلاح شدند و فیلد `meeting.room` مستند شد؛ `roomName` در `API` وجود ندارد.
- الزام «هیچ تغییر شکستنی» و منع انتخاب ارائه‌دهنده از سمت کلاینت ثبت شد.
- **به‌روزرسانی Phase 2:** `GET`/`PUT /appointments/{id}/session/fallback-link`، قرارداد درخواست/پاسخ، احراز هویت و مالکیت، قواعد ثبت/جایگزینی/انقضا، خطاها و هدرهای `no-store` مستند شد؛ این جریان دستی Google Meet است و آداپتور/انتخاب خودکار نیست؛ `V46` فقط پیشنهاد آینده است.
- **به‌روزرسانی Stage 2.8.2-A:** هر دو مسیر لینک جایگزین و `FallbackLinkController` در `EndpointRouteCoverageTest` (اضافه‌شده در `Stage 2.7.1`) و شمارش فعلی جدول ۱۰۲ مسیر ثبت شد.
