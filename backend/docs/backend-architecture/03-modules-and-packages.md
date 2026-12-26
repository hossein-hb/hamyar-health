# ۳. ماژول‌ها و پکیج‌ها

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام پکیج‌ها، کلاس‌ها، مسیر `endpoint`ها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند. نمودار `Mermaid` ذاتاً چپ‌به‌راست است.

## الف) وضعیت فعلی (As-Is)

- درخت فعلی مخزن بیش از ۱۰ ماژول کسب‌وکار قدیمی دارد: پکیج‌های هم‌سطح موجود `admin`، `appointment`، `assessment`، `assistant`، `audit`، `auth`، `common`، `doctor`، `location`، `notification`، `payment`، `reminder`، `ticket`، `user`، `video` و `wallet` هستند (۱۶ پکیج).
- ماژول `video` (`backend/src/main/java/ir/ArkByte/hamyar/video/`) شامل:

| پکیج | محتوا |
|---|---|
| `video/api` | `JaasWebhookController` (`POST /webhooks/jaas`) |
| `video/config` | `JaasConfig`، `JaasProperties` (پیشوند `hamyar.jaas`)؛ `FallbackLinkConfig`، `FallbackLinkProperties` (پیشوند `hamyar.fallback-link`) |
| `video/domain` | `JaasWebhookEvent`، `JaasWebhookEventStatus` (`PENDING`، `PROCESSING`، `PROCESSED`، `FAILED`، `IGNORED`)، `JaasParticipantConnection` |
| `video/repository` | `JaasWebhookEventRepository`، `JaasParticipantConnectionRepository` |
| `video/service` | `JaasTokenIssuer`، `JaasRoomService`، `JaasSignatureVerifier`، `JaasRoomBindingResolver`/`JaasRoomBindingHandler`، `JaasParticipantConnectionService`/`Handler`، `JaasParticipantIdentityResolver`، `JaasWebhookIntakeService`/`EventWriter`/`ClaimService`/`EventProcessor`/`ProcessingScheduler`/`ProcessingStateService`، `JaasAttendanceService`، `JaasConnectionDurationService` و کلاس‌های دادهٔ آن‌ها؛ `FallbackLinkService`، `GoogleMeetUrlValidator` |

- `appointment/service/SessionService` و `doctor/service/MeetingUrlGenerator` به کلاس‌های `JaaS` مستقیماً وابسته‌اند. `appointment/api/SessionController` نیز `GET /appointments/{id}/attendance-report` را ارائه می‌دهد که در جدول قدیمی این فصل نیامده است.
- Phase 2 در `appointment/api` کلاس `FallbackLinkController` و DTOهای `FallbackLinkRequest`/`FallbackLinkResponse` را برای `GET`/`PUT /appointments/{id}/session/fallback-link` اضافه کرده است. این کنترلر به `video/service/FallbackLinkService` وابسته است و `FallbackLinkService` از `appointment/repository` و دامنهٔ `appointment` استفاده می‌کند؛ جریان دستی Google Meet از `JaaS` مستقل است، اتصال Google API ندارد و آداپتور ارائه‌دهنده یا انتخاب خودکار نیست.
- **در کد فعلی وجود ندارد:** پورت مشترک ارائه‌دهنده، `enum`های `Provider`/`ProviderStatus`، سرویس انتخاب/سلامت، `failover` و هر کلاس مربوط به `Jitsi` سلف‌هاست در بک‌اند. آداپتور `FALLBACK_LINK` و ماژول مستقل آن نیز وجود ندارد؛ فقط جریان دستی لینک جایگزین مشترک در `video`/`appointment` پیاده‌سازی شده است.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- ماژول `video` به یک لایهٔ انتزاع ارائه‌دهنده مجهز می‌شود: یک پورت با `createRoom`، `join`، `getStatus` و `healthCheck` و سه پیاده‌سازی برای `SELF_HOSTED_JITSI`، `JAAS` و `FALLBACK_LINK`.
- `ProviderSelectionService` با اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` انتخاب می‌کند؛ انتخاب فقط در بک‌اند، هم‌زمانی‌امن و در حد امکان idempotent است و روی `VirtualSession` ذخیره می‌شود.
- کلاس‌های `JaaS` موجود (توکن، اتاق، وب‌هوک، حضور) به آداپتور `JaasProvider` پشت پورت تبدیل می‌شوند و `SessionService` دیگر به `Jaas*` وابسته نیست.
- ارائه‌دهندهٔ `SELF_HOSTED_JITSI` پشتهٔ `infra/jitsi` (چهار سرویس `web`، `prosody`، `jicofo`، `jvb`) را با `JWT` auth و `health check` پوشش می‌دهد.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| ماژول `video` هنوز پورت/آداپتور ارائه‌دهنده ندارد و کلاس‌های آن `JaaS`-محورند (به‌علاوهٔ جریان دستی لینک جایگزین) | افزودن پورت و آداپتورهای ارائه‌دهنده؛ آداپتور آیندهٔ `FALLBACK_LINK` جدا از جریان دستی Phase 2 |
| نبود `ProviderSelectionService` | سرویس انتخاب متمرکز با قفل و ثبت تصمیم |
| نبود `enum`های داده و فیلدهای فرادادهٔ ارائه‌دهنده | تعریف `Provider` و `ProviderStatus` و افزودن فیلدهای `VirtualSession` در مهاجرت پیشنهادی آیندهٔ `V46` (ساخته‌نشده) |
| جدول‌ها/ماژول‌های قدیمی ناقص | ماژول‌های `assistant`، `payment`، `wallet`، `ticket` و `video` از این پس باید در نقشهٔ ماژول‌ها دیده شوند |

---

اپلیکیشن **۱۰ ماژول کسب‌وکار به‌همراه یک ماژول مشترک** (`common`) دارد — در مجموع ۱۱ پکیج هم‌سطح. هر بخش زیر مسئولیت ماژول،
پکیج‌ها، کلاس‌های مهم، موجودیت‌هایی که مالک آن‌هاست، APIهایی که ارائه می‌دهد و ماژول‌هایی که به آن‌ها
وابسته است را بیان می‌کند.

مالکیت جدول‌های دیتابیس اسمی است (یک اسکیما، یک datasource)، اما همان چیزی است که کد بر اساس آن
سازمان یافته و مدل ذهنی درست برای تغییرات است.

---

## ۳.۱ `auth` — ثبت‌نام، نشست و کدهای یک‌بارمصرف

**مسئولیت.** ثبت‌نام سه‌مرحله‌ای (بیمار و پزشک)، بازیابی رمز سه‌مرحله‌ای، ورود با قفل حساب، صدور و چرخش
توکن دسترسی/تمدید، خروج، و ماشین حالت OTP که در Redis نگه داشته می‌شود.

| پکیج | محتوا |
|---|---|
| `auth/api` | `AuthController` (۱۰ هندلر، `/auth`)، `LogoutCookieAdvice` |
| `auth/api/dto` | `RegisterRequest`، `DoctorRegisterRequest`، `LoginRequest`، `RefreshTokenRequest`، `LogoutRequest`، `ResetPasswordRequest`، `SendOtpRequest`، `VerifyOtpRequest`، `OtpTokenResponse`، `AuthTokensResponse`، `AuthSessionResponse`، `MessageResponse` |
| `auth/otp` | `OtpService`، `OtpScope` (دو جریان و همهٔ TTLها) |
| `auth/service` | `AuthService`، `JwtAccessTokenIssuer`، `AccessTokenStore`، `AuthCookieService` |
| `auth/mapper` | `AuthMapper` (جفت `NewAccount`، ساخت پروفایل پزشک، پاسخ توکن) |

**موجودیت‌ها:** موجودیت اختصاصی ندارد. در `users`، `user_preferences`، `doctors`، `refresh_tokens`
می‌نویسد.

**APIها:** `POST /auth/register/send-code`، `/auth/register/verify-code`، `/auth/register`،
`/auth/doctor/register`، `/auth/password/send-code`، `/auth/password/verify-code`،
`/auth/password/reset`، `/auth/login`، `/auth/refresh`، `/auth/logout`.

**وابسته به:** `user` (ریپازیتوری‌ها، موجودیت‌ها)، `doctor` (`DoctorRepository`،
`SpecialtyRepository`، `Doctor`)، `location` (`AddressService`)، `notification` (از طریق
`OtpService` → `NotificationService.sendOtp`)، `audit` (`AuditService.recordActor`)، `common`
(password encoder، استثناها، clock).

**جزئیات پیاده‌سازی قابل توجه:**

- `AuthService` تنها کلاسی است که توکن صادر می‌کند؛ توکن تمدید ۳۲ بایت تصادفی، base64url و **فقط** به
  صورت hex با SHA-256 در `refresh_tokens` ذخیره می‌شود.
- کوکی‌ها سیاست خود را از `AuthCookieService` می‌گیرند (`issue`/`cleared`)، که فقط `ResponseCookie`
  می‌سازد؛ نوشتن هدرها کار کنترلر است. این جداسازی نتیجهٔ بازآرایی‌ای است که `HttpServletResponse` را
  از کنترلر حذف کرد.
- `LogoutCookieAdvice` یک `ResponseBodyAdvice` کوچک است که هدرهای `Set-Cookie` پاک‌سازی را به بدنهٔ
  `ErrorResponse` مسیر خروج اضافه می‌کند؛ بنابراین پاسخ ۴۰۱ خروج هم مرورگر را بیرون می‌کند، بدون اینکه
  منطق `GlobalExceptionHandler` تکرار شود.

---

## ۳.۲ `user` — حساب شخصی، تنظیمات، خروجی حریم خصوصی

**مسئولیت.** دادهٔ شخصی کاربر واردشده: خواندن/ویرایش پروفایل، تغییر رمز، حذف حساب (حذف سخت در برابر
غیرفعال‌سازی)، تنظیمات رابط/دسترس‌پذیری و خروجی دادهٔ شخصی.

| پکیج | محتوا |
|---|---|
| `user/api` | `UserController` (۷ هندلر، `/users/me`) |
| `user/api/dto` | `UserProfileResponse`، `UserSummaryResponse`، `UpdateProfileRequest`، `ChangePasswordRequest`، `UserPreferencesResponse`، `UpdatePreferencesRequest`، `UserDataExportResponse` |
| `user/domain` | `User`، `Role`، `RoleName`، `RefreshToken`، `UserPreference`، `FontSize` |
| `user/repository` | `UserRepository`، `RoleRepository`، `RefreshTokenRepository`، `UserPreferenceRepository` |
| `user/service` | `UserService` |
| `user/mapper` | `UserMapper` |

**موجودیت‌ها:** `users`، `roles`، `refresh_tokens`، `user_preferences`.

**APIها:** `GET/PUT /users/me`، `PUT /users/me/password`، `DELETE /users/me`،
`GET/PUT /users/me/preferences`، `GET /users/me/data-export`.

**وابسته به:** `reminder` (`ReminderService.realignAppointmentReminders`، `ReminderRepository`،
`ReminderMapper`)، `appointment` (ریپازیتوری‌ها + mapper)، `assessment` (ریپازیتوری + mapper +
پیام‌ها)، `notification` (`NotificationService.export`)، `doctor` (`DoctorRepository`)، `audit`،
`common`.

**جزئیات پیاده‌سازی قابل توجه:** حذف به‌طور پیش‌فرض *soft delete* نیست. `deleteAccount` ردیف `users` را
وقتی ردپای پزشکی وجود ندارد (نه پروفایل پزشک و نه نوبت به‌عنوان بیمار) سخت حذف می‌کند و cascadeهای FK
تنظیمات، یادآوری‌ها، ارزیابی‌ها، پیشنهادها، توکن‌های تمدید و اعلان‌ها را پاک می‌کنند. در غیر این صورت
`is_active = false` می‌گذارد و فقط یادآوری‌ها و ارزیابی‌ها را پاک می‌کند.

---

## ۳.۳ `doctor` — کشف، پروفایل و دسترس‌پذیری

**مسئولیت.** کشف عمومی پزشک (جست‌وجو با فیلتر، نزدیک‌ترین بر اساس فاصله، پروفایل عمومی)، پروفایل خود
پزشک، و اسلات‌های دسترس‌پذیری (تک، تکرارشونده، ویرایش، حذف، فهرست عمومی، نزدیک‌ترین آزاد)، به‌همراه
فهرست مرجع تخصص‌ها.

| پکیج | محتوا |
|---|---|
| `doctor/api` | `DoctorController` (`/doctors`)، `AvailabilitySlotController` (`/doctors`)، `SpecialtyController` (`/specialties`) |
| `doctor/api/dto` | `DoctorSearchParams`، `DoctorNearbyParams`، `DoctorProfileResponse`، `DoctorOwnProfileResponse`، `DoctorSummaryResponse`، `UpdateDoctorProfileRequest`، `CreateSlotRequest`، `BulkCreateSlotsRequest`، `BulkCreateSlotsResponse`، `UpdateSlotRequest`، `SlotQueryParams`، `SlotResponse`، `DoctorSlotResponse`، `SpecialtyResponse`، `AddressRequest`، `AddressResponse`، `WeekDay` |
| `doctor/domain` | `Doctor`، `DoctorVerificationStatus`، `Specialty`، `SessionType`، `SlotSessionType`، `AvailabilitySlot` |
| `doctor/repository` | `DoctorRepository`، `AvailabilitySlotRepository`، `SpecialtyRepository`، `SessionTypeRepository` |
| `doctor/service` | `DoctorService`، `AvailabilitySlotService`، `SpecialtyService`، `MeetingUrlGenerator`، `SlotTypes` |
| `doctor/mapper` | `DoctorMapper` |

**موجودیت‌ها:** `doctors`، `specialties`، `availability_slots`، `session_types`.

**APIها:** `GET /specialties`؛ `GET /doctors`، `GET /doctors/nearby`، `GET /doctors/{id}`،
`GET/PUT /doctors/me/profile`، `GET /doctors/me/appointments`؛ `POST /doctors/me/slots`،
`POST /doctors/me/slots/bulk`، `GET /doctors/me/slots`، `PUT/DELETE /doctors/me/slots/{slotId}`،
`GET /doctors/{id}/slots`، `GET /doctors/{id}/next-available`.

**وابسته به:** `appointment` (`AppointmentRepository` برای اشغال اسلات، `DoctorReviewRepository` برای
امتیاز، `AppointmentService` برای برنامهٔ پزشک)، `video` (`JaasProperties` در `MeetingUrlGenerator`)،
`location` (`AddressService`، `Address`)، `common`.

**جزئیات پیاده‌سازی قابل توجه:**

- هر خواندن عمومی به `DoctorVerificationStatus.VERIFIED` وابسته است؛ پزشک تأییدنشده از پزشک ناموجود
  قابل تشخیص نیست (`404 RES-001`).
- کوئری نزدیک‌ترین، یک دستور JPQL با bounding box به‌همراه عبارت haversine است — بدون PostGIS. فاصله
  فقط برای فیلد پاسخ در Java دوباره محاسبه می‌شود.
- فقط پزشک `VERIFIED` می‌تواند اسلات منتشر کند (`403 AUTH-011` از
  `AvailabilitySlotService.requireVerifiedDoctor`).

---

## ۳.۴ `appointment` — نوبت‌ها، جلسات، پیشنهادها، نظرات

**مسئولیت.** کل چرخهٔ عمر نوبت، حضور در جلسهٔ مجازی، جریان پیشنهاد رزرو با صدا/متن، نظرات بازبینی‌شده و
خلاصهٔ ارزیابی به‌اشتراک‌گذاشته برای پزشک.

| پکیج | محتوا |
|---|---|
| `appointment/api` | `AppointmentController`، `SessionController`، `FallbackLinkController`، `BookingProposalController`، `ReviewController`، `SharedSummaryController` |
| `appointment/api/dto` | ۳۴ DTO در درخت کاری (۳۲ DTO در خط پایهٔ ردیابی‌شده و دو DTO ردیابی‌نشدهٔ `FallbackLinkRequest`/`FallbackLinkResponse`): پیش‌نمایش/رزرو/فهرست/جزئیات/جابه‌جایی/لغو، `SessionInfoResponse`، `SessionLinkRequest`، `FallbackLinkRequest`، `FallbackLinkResponse`، `BookingProposalResponse`، `UpdateBookingProposalRequest`، `ConfirmBookingProposalRequest`، `VoiceBookingRequest`، `VoiceBookingResponse`، `CreateReviewRequest`، `ReviewResponse`، `SharedSummaryResponse`، `ShareSummaryRequest`، `AttendanceResponse`، `AttendanceMethod`، `SlotTimeResponse`، `PersonRefResponse`، `PatientSummaryResponse`، … |
| `appointment/domain` | `Appointment`، `AppointmentStatus`، `ConsultationType`، `BookingProposal`، `BookingProposalStatus`، `DoctorReview`، `VirtualSession`، `VirtualSessionStatus`، `MedicalDocument`، `DocumentAccessLog`، `DocumentAccessAction`، `Prescription`، `PrescriptionItem`، `PrescriptionStatus` |
| `appointment/repository` | `AppointmentRepository`، `BookingProposalRepository`، `DoctorReviewRepository`، `VirtualSessionRepository`، `MedicalDocumentRepository`، `DocumentAccessLogRepository`، `PrescriptionRepository`، `PrescriptionItemRepository` |
| `appointment/service` | `AppointmentService`، `SessionService`، `BookingProposalService`، `VoiceIntentParser`، `ReviewService`، `SharedSummaryService` |
| `appointment/mapper` | `AppointmentMapper` (بزرگ‌ترین mapper: detail/summary/preview/session/proposal/review/session-link) |

**موجودیت‌ها:** `appointments`، `booking_proposals`، `doctor_reviews`، `virtual_sessions`،
`medical_documents`، `document_access_logs`، `prescriptions`، `prescription_items`.

**APIها:** `POST /appointments/preview`، `POST /appointments`، `GET /appointments`،
`GET /appointments/{id}`، `PATCH /appointments/{id}/reschedule|cancel|complete`،
`PUT /appointments/{id}/share-summary`، `GET /appointments/{id}/session`،
`PUT /appointments/{id}/session/link`، `GET`/`PUT /appointments/{id}/session/fallback-link`، شش مسیر `/voice-assistant/appointments…`،
`POST /appointments/{id}/review`، `GET /doctors/{id}/reviews`، `DELETE /reviews/{id}`،
`GET /doctors/me/appointments/{id}/patient-summary`.

**وابسته به:** `doctor` (اسلات‌ها، پزشکان، تخصص‌ها، `SlotTypes`، `MeetingUrlGenerator`)، `reminder`
(`ReminderService`)، `notification` (`NotificationService`)، `assessment` (`AiAssessmentRepository`،
`AiAssessment`)، `user` (بیماران)، `video` (`FallbackLinkService` در `FallbackLinkController`)، `audit`، `common`.

**جزئیات پیاده‌سازی قابل توجه:** یادآوری نوبت *همیشه* مشتق می‌شود (`startAt - patientLeadTime`) و هرگز
توسط کلاینت فرستاده نمی‌شود؛ به همین دلیل `BookAppointmentRequest` فهرست offset ندارد و
`UserService.updatePreferences` زمان یادآوری‌های آینده را بازتنظیم می‌کند.

---

## ۳.۵ `reminder` — یادآوری‌های نوبت، برنامه، ارسال

**مسئولیت.** یادآوری خودکار هر نوبت، نمای «امروز» و «برنامه»، چرخهٔ عمر یادآوری (تکمیل/خاموش‌کردن
اعلان/تعیین زمان اختصاصی)، همگام‌سازی با نوبت و زمان‌بند ارسال.

| پکیج | محتوا |
|---|---|
| `reminder/api` | `ReminderController` (`/reminders`)، `ScheduleController` (`/schedule`) |
| `reminder/api/dto` | `ReminderResponse`، `ReminderOccurrenceResponse`، `ReminderFilterParams`، `UpdateReminderLeadTimeRequest`، `ScheduleResponse` |
| `reminder/domain` | `Reminder`، `ReminderStatus`، `ReminderType` |
| `reminder/repository` | `ReminderRepository` |
| `reminder/service` | `ReminderService`، `ReminderDispatchScheduler` |
| `reminder/mapper` | `ReminderMapper` |

**موجودیت‌ها:** `reminders`.

**APIها:** `GET /reminders`، `GET /reminders/today`، `GET /reminders/{id}`،
`PATCH /reminders/{id}/complete|dismiss|lead-time`، `GET /schedule`.

**وابسته به:** `user` (مالک، تنظیمات زمان پیش‌آگاهی)، `appointment` (ریپازیتوری + mapper برای برنامه و
همگام‌سازی یادآوری)، `notification` (`NotificationService.notifyReminder`)، `common` (clock، zone،
استثناها).

**جزئیات پیاده‌سازی قابل توجه:**

- یادآور فقط از مسیر نوبت ساخته/تغییر/لغو می‌شود: `syncAppointmentReminder` (ثبت و تغییر زمان نوبت)،
  `cancelAppointmentReminders` (لغو و تکمیل نوبت) و `realignAppointmentReminders` (تغییر تنظیم کلی
  زمان پیش‌آگاهی). هیچ مسیر دیگری ردیف `reminders` را نمی‌سازد.
- `appointment_id` اجباری و `source` حذف شده است: هر ردیف دقیقاً به یک نوبت تعلق دارد و نوع آن
  `APPOINTMENT` است؛ فیلد پیش‌نیازی در نوبت یا پزشک وجود ندارد، پس `PREPARATION` هم حذف شد.
- زمان یادآور = `startAt − leadTime`، که `leadTime` مقدار اختصاصی همان ردیف (`leadTimeMinutes`) یا
  تنظیم کلی کاربر است. `DISMISSED`/`COMPLETED` هرگز خودکار دوباره فعال نمی‌شوند؛ فقط `CANCELLED` سیستمی
  با تغییر بعدی نوبت دوباره ساخته می‌شود.
- زمان‌بند فقط یادآورهای داخل بازهٔ مجاز تاخیر (`hamyar.reminder.dispatch-max-delay-minutes`، پیش‌فرض ۳۰
  دقیقه) را ارسال می‌کند و ردیف‌های قدیمی‌تر، شروع‌شده یا لغوشده را `CANCELLED` می‌کند تا پس از ریست سرور
  پیام کهنه نرود.

---

## ۳.۶ `notification` — فید درون‌برنامه‌ای و ایمیل

**مسئولیت.** تنها کانال خروجی محصول: نوشتن ردیف‌های اعلان درون‌برنامه‌ای و ارسال هر ایمیل از یک پورت؛
همچنین مالک پیکربندی SMTP و قالب‌هاست.

| پکیج | محتوا |
|---|---|
| `notification/api` | `NotificationController` (`/notifications`) |
| `notification/api/dto` | `NotificationResponse` |
| `notification/domain` | `Notification`، `NotificationType`، `NotificationEntityType` |
| `notification/email` | `EmailNotificationSender` (پورت)، `SmtpEmailNotificationSender`، `LoggingEmailNotificationSender`، `MailConfig`، `EmailTemplates`، `EmailMessage`، `EmailSendResult` |
| `notification/repository` | `NotificationRepository` |
| `notification/service` | `NotificationService` |
| `notification/mapper` | `NotificationMapper` |

**موجودیت‌ها:** `notifications`.

**APIها:** `GET /notifications`، `PATCH /notifications/{id}/read`، `POST /notifications/read-all`.

**وابسته به:** `user` (`User`، `UserRepository`)، `common` (`NotificationDeliveryException`،
`PageMapper`). این ماژول **تنها** ماژولی است که مجاز به استفاده از `EmailNotificationSender` است.

---

## ۳.۷ `assessment` — تحلیل علائم و ارجاع

**مسئولیت.** ارزیابی آموزشی علائم از متن (و صدا، وقتی تبدیل گفتار وجود داشته باشد)، تاریخچه، امتیاز
بازخورد، حذف، و تبدیل یک پیشنهاد تخصص به پیشنهاد رزرو.

| پکیج | محتوا |
|---|---|
| `assessment/api` | `AssessmentController` (`/assessments`) |
| `assessment/api/dto` | `AssessmentRequest`، `AssessmentResponse`، `AssessmentFeedbackRequest`، `SuggestedSpecialtyResponse`، `VoiceAssessmentResponse`، `NextStepSuggestion` |
| `assessment/domain` | `AiAssessment`، `AssessmentEngine` |
| `assessment/repository` | `AiAssessmentRepository` |
| `assessment/service` | `AssessmentService`، `SymptomAnalyzer` (پورت)، `RuleBasedSymptomAnalyzer`، `AssessmentMessages` |
| `assessment/mapper` | `AssessmentMapper` |

**موجودیت‌ها:** `ai_assessments`.

**APIها:** `POST /assessments`، `POST /assessments/voice`، `GET /assessments`،
`GET /assessments/{id}`، `POST /assessments/{id}/book`، `POST /assessments/{id}/feedback`،
`DELETE /assessments/{id}`.

**وابسته به:** `doctor` (`SpecialtyRepository`، `Specialty`)، `appointment`
(`BookingProposalService.createFromAssessment`)، `user`، `audit`، `common` (پورت تبدیل گفتار به متن).

**جزئیات پیاده‌سازی قابل توجه:** پرچم اضطراری توسط فهرست کلیدواژه‌های
`RuleBasedSymptomAnalyzer.EMERGENCY_SIGNS` و مستقل از تطابق تخصص محاسبه می‌شود، پس نشانهٔ هشدار همیشه
برنده است. `AssessmentService.book` ارزیابی‌های اضطراری را با `422 BIZ-010` رد می‌کند.

---

## ۳.۸ `admin` — تأیید، بازبینی، دادهٔ مرجع

**مسئولیت.** کنسول مخصوص مدیر: صف تأیید پزشک و تصمیم‌ها، فعال/غیرفعال کردن حساب، ایجاد/تغییر نام تخصص،
بازبینی نظرات، و مجموعهٔ سناریوهای ایستای ارزیابی.

| پکیج | محتوا |
|---|---|
| `admin/api` | `AdminController` (`/admin`، `@PreAuthorize("hasRole('ADMIN')")` در سطح کلاس) |
| `admin/api/dto` | `AdminDoctorSummaryResponse`، `AdminRejectDoctorRequest`، `AdminReviewSummaryResponse`، `AdminSpecialtyRequest`، `AdminUpdateUserStatusRequest`، `AssessmentScenarioResponse` |
| `admin/service` | `AdminService` |
| `admin/mapper` | `AdminMapper` |

**موجودیت‌ها:** موجودیت اختصاصی ندارد؛ `doctors`، `users`، `specialties`، `doctor_reviews` را تغییر
می‌دهد.

**APIها:** `GET /admin/doctors`، `PATCH /admin/doctors/{id}/verify`،
`PATCH /admin/doctors/{id}/reject`، `PATCH /admin/users/{id}/status`، `POST /admin/specialties`،
`PUT /admin/specialties/{id}`، `GET /admin/reviews`، `PATCH /admin/reviews/{id}/approve`،
`GET /admin/assessment-scenarios`.

**وابسته به:** `doctor` (ریپازیتوری‌ها + mapper)، `appointment` (`DoctorReviewRepository`)، `user`،
`notification`، `audit`، `common`.

---

## ۳.۹ `location` — مرجع جغرافیایی و آدرس ساخت‌یافته

**مسئولیت.** فهرست عمومی استان/شهر/منطقه برای فیلترهای پزشک، و نگاشت آدرس ساخت‌یافتهٔ ارسالی به یک ردیف
`Address`.

| پکیج | محتوا |
|---|---|
| `location/api` | `LocationController` (`/locations`) |
| `location/api/dto` | `ProvinceResponse`، `CityResponse`، `DistrictResponse` |
| `location/domain` | `Province`، `City`، `Address` |
| `location/repository` | `ProvinceRepository`، `CityRepository` |
| `location/service` | `LocationService`، `AddressService` |

**موجودیت‌ها:** `provinces`، `cities`، `addresses`.

**APIها:** `GET /locations/provinces`، `GET /locations/provinces/{id}/cities`،
`GET /locations/cities/{id}/districts`.

**وابسته به:** `doctor` (`DoctorRepository.findDistrictsOfVerifiedDoctors`، `Doctor`)، `common`
(`Digits`).

**جزئیات پیاده‌سازی قابل توجه:** فهرست مناطق از **آدرس پزشکان تأییدشده** مشتق می‌شود، پس انتخابگر هرگز
منطقه‌ای بدون نتیجه پیشنهاد نمی‌دهد. `Address.keyOf` حروف فارسی/عربی را نرمال می‌کند و همهٔ فاصله‌ها را
حذف می‌کند تا `district_key` با `=` قابل مقایسه باشد.

---

## ۳.۱۰ `audit` — انتشار شناسهٔ عامل

**مسئولیت.** هیچ چیز توسط Java درج نمی‌شود: چهار تریگر دیتابیس `audit_logs` را می‌نویسند. این ماژول فقط
به تریگرها می‌گوید **چه کسی** عمل کرده است، با تنظیم متغیر محلی تراکنش `hamyar.user_id` که
`fn_audit_row()` آن را می‌خواند.

| پکیج | محتوا |
|---|---|
| `audit/domain` | `AuditLog` (`@Immutable`)، `AuditAction` |
| `audit/repository` | `AuditLogRepository` (سطح خواندنی؛ بدون متد سفارشی) |
| `audit/service` | `AuditService` (`recordActor(Long)`، تشخیص PostgreSQL یک‌بار در هر JVM کش می‌شود) |

**موجودیت‌ها:** `audit_logs`.

**APIها:** ندارد.

**وابسته به:** فقط `common` (به‌همراه Jakarta persistence). توسط `AuthService`، `UserService`،
`AppointmentService`، `ReviewService`، `AssessmentService` و `AdminService` فراخوانی می‌شود.

---

## ۳.۱۱ `common` — دغدغه‌های عرضی

| پکیج | محتوا | چرا مشترک است |
|---|---|---|
| `common/config` | `OpenApiConfig`، `ApiErrorResponsesCustomizer`، `PasswordConfig`، `SchedulingConfig`، `TimeConfig`، `WebConfig` | beanهایی که ماژول‌های زیادی استفاده می‌کنند؛ `Clock` و `ZoneId` همه‌جا تزریق می‌شوند |
| `common/exception` | `ApiException` + زیرکلاس‌ها، `ErrorCodes`، `ErrorResponse`، `FieldErrorResponse`، `GlobalExceptionHandler` | یک قرارداد خطا برای کل API |
| `common/integration` | `SpeechToTextClient`، `NotConfiguredSpeechToTextClient` | توسط `appointment` (نوبت‌دهی صوتی) و `assessment` استفاده می‌شود |
| `common/mapper` | `PageMapper` | تبدیل ایستای `Page` → `PageResponse` |
| `common/security` | `SecurityConfig`، `JwtAuthenticationFilter`، `JwtSecretGuard`، `ActiveUserDirectory` | تنها سیم‌کشی امنیتی |
| `common/util` | `Digits` | تبدیل ارقام فارسی/عربی به ASCII |
| `common/web` | `HamyarPrincipal`، `PageResponse`، `SortWhitelistArgumentResolver` | نوع principal و قرارداد صفحه/مرتب‌سازی |

**وابسته به:** `auth` (صادرکننده و ذخیره‌گاه توکن، نام کوکی‌ها) و `user` (`UserRepository` در
`ActiveUserDirectory`). این تنها جایی است که `common` به سمت ماژول‌های قابلیت اشاره می‌کند — نکتهٔ
کوپلینگ را در [12-module-dependencies.md](12-module-dependencies.md) ببینید.

---

## ۳.۱۲ نمودار وابستگی ماژول‌ها

```mermaid
flowchart TD
    auth --> user
    auth --> doctor
    auth --> location
    auth --> notification
    auth --> audit
    user --> reminder
    user --> appointment
    user --> assessment
    user --> notification
    user --> doctor
    doctor --> appointment
    doctor --> location
    appointment --> doctor
    appointment --> reminder
    appointment --> notification
    appointment --> assessment
    appointment --> audit
    reminder --> appointment
    reminder --> notification
    reminder --> user
    assessment --> doctor
    assessment --> appointment
    assessment --> audit
    admin --> doctor
    admin --> appointment
    admin --> notification
    admin --> audit
    notification --> user
    location --> doctor
    audit --> common
    common --> auth
    common --> user
```

`appointment ↔ doctor`، `appointment ↔ reminder`، `assessment ↔ appointment`، `user ↔ reminder` و
`appointment ↔ video` **چرخهٔ سطح ماژول** هستند، اما چرخه بین *کلاس‌ها* هستند، نه بین beanهای Spring: هیچ چرخهٔ
constructor-injection وجود ندارد (در غیر این صورت برنامه از بالا آمدن امتناع می‌کرد). یال‌های واقعی
سطح کلاس در
[12-module-dependencies.md](12-module-dependencies.md) فهرست شده‌اند.

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (ماژول `video` و محتویات واقعی آن و ماژول‌های افزوده‌شده)، ب (پورت/آداپتور و `ProviderSelectionService`) و ج (شکاف) اضافه شد.
- جدول ماژول `video` با کلاس‌های واقعی `JaaS` تکمیل شد و وابستگی `doctor → video` ثبت شد.
- چرخهٔ ماژولی `appointment ↔ video` در نمودار/توضیح اضافه شد.
- **به‌روزرسانی Phase 2:** `FallbackLinkController`، DTOها و مسیرهای `GET`/`PUT /appointments/{id}/session/fallback-link`، کلاس‌های `video` برای لینک جایگزین و وابستگی `appointment → video`/`video → appointment` ثبت شد؛ تصریح شد که این جریان دستی آداپتور یا انتخاب خودکار نیست و `V46` ساخته نشده است.
