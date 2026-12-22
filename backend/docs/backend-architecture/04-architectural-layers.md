# ۴. توضیح لایه‌به‌لایه

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام کلاس‌ها، متدها، مسیر `endpoint`ها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند. نمودار `Mermaid` ذاتاً چپ‌به‌راست است.

## الف) وضعیت فعلی (As-Is)

- لایه‌بندی غالب همچنان `api` → `service` → `repository` → `domain` با `mapper` است. شمارش‌های بخش‌های قدیمی (۲۴ موجودیت، ۸۷ DTO و ۹ mapper) با مخزن فعلی نمی‌خواند: اکنون **۴۴ کلاس `@Entity`** و **۲۸ کنترلر** وجود دارد.
- در برش ویدیو، لایهٔ `api` شامل `appointment/api/SessionController` (`GET /{id}/session`، `PUT /{id}/session/link`، `GET /{id}/attendance-report`) و `video/api/JaasWebhookController` (`POST /webhooks/jaas`) است. لایهٔ `service` شامل `SessionService`، `AttendanceReportService` و کلاس‌های `Jaas*` در ماژول `video` است.
- `SessionService.session` در یک تراکنش `startIfScheduled` را اجرا می‌کند؛ وقتی `JaaS` فعال است `JaasRoomService.roomFor` را صدا می‌زند و `JaasTokenIssuer.issue` را با `moderator = doctor.id.equals(userId)` فراخوانی می‌کند؛ وقتی `JaaS` غیرفعال است دادهٔ ذخیره‌شده را با `joinUrl=null` و `meeting=null` و پاسخ `200` برمی‌گرداند. `SessionService.updateLink` با `JaaS` فعال عمداً `422 BIZ-010` برمی‌گرداند و با `JaaS` غیرفعال لینک را ذخیره می‌کند و پاسخ بدون `joinUrl`/`meeting` می‌دهد.
- لایهٔ DTO ویدیو: `SessionInfoResponse` (با `joinUrl` و `meeting`)، `SessionMeetingResponse` (`domain`، `appId`، `room`، `token`، `expiresAt`)، `SessionLinkRequest`، `AttendanceReportResponse` و DTOهای حضور. هیچ DTOای برای `provider`، `providerStatus` یا `failover` وجود ندارد. فیلد `API` برای اتاق `meeting.room` است و `roomName` در `API` وجود ندارد.
- **در کد فعلی وجود ندارد:** پورت انتزاعی ارائه‌دهنده در لایهٔ سرویس، آداپتورهای `SELF_HOSTED_JITSI`/`FALLBACK_LINK`، و منطق انتخاب/`failover` در لایهٔ سرویس.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- یک پورت `VideoProvider` در لایهٔ سرویس `video` با `createRoom`، `join`، `getStatus` و `healthCheck` تعریف می‌شود؛ آداپتورهای `SelfHostedJitsiProvider`، `JaasProvider` و `FallbackLinkProvider` پشت آن قرار می‌گیرند.
- `ProviderSelectionService` در لایهٔ سرویس با اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` تصمیم می‌گیرد؛ کنترلر همچنان فقط `SessionService` را صدا می‌زند و هیچ منطق انتخاب یا `fallback` در کنترلر/فرانت‌اند نیست.
- `SessionService` فقط به پورت و `ProviderSelectionService` وابسته می‌شود؛ توکن `HS256` سلف‌هاست و لینک جایگزین مشترک هر یک در آداپتور خود ساخته می‌شوند.
- DTOها به‌صورت افزایشی فیلدهای اختیاری مانند `provider` و `providerStatus` می‌گیرند؛ ساختار فعلی `SessionInfoResponse` و `SessionMeetingResponse` حفظ می‌شود.
- انتخاب هم‌زمانی‌امن و idempotent است: الگوی `@Lock(PESSIMISTIC_WRITE)` موجود در `VirtualSessionRepository.findByIdForUpdate` و ثبت تصمیم روی `VirtualSession` به کار می‌رود.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| `SessionService` به کلاس‌های `JaaS` گره خورده | استخراج پورت و انتقال منطق به آداپتورها |
| نبود `ProviderSelectionService` در لایهٔ سرویس | افزودن سرویس انتخاب متمرکز با قفل و ثبت تصمیم |
| نبود DTO/`enum` چند‌ارائه‌دهنده | افزودن `Provider`/`ProviderStatus` و فیلدهای افزایشی DTO |

---

هر ماژول کسب‌وکار همان شش برش را تکرار می‌کند. این فصل توضیح می‌دهد هر برش در *این* کد چه می‌کند، با
کلاس‌ها، annotationها و قراردادهای مشخصی که با آن‌ها روبه‌رو می‌شوید.

---

## ۴.۱ لایهٔ کنترلر (`<module>/api`)

**چه می‌کند.** HTTP را به فراخوانی سرویس و بازگشت تبدیل می‌کند. کاری دیگر نمی‌کند.

### درخواست‌ها چگونه دریافت می‌شوند

- ۱۷ کلاس با `@RestController`، هر یک با `@RequestMapping` در سطح کلاس.
- هندلرها این‌ها را bind می‌کنند:
  - **بدنهٔ JSON** با `@Valid @RequestBody` → یک record از `api/dto`.
  - **اشیای کوئری** با `@Valid @ModelAttribute` (`DoctorSearchParams`، `DoctorNearbyParams`،
    `SlotQueryParams`، `ReminderFilterParams`) — این‌ها خودشان annotationهای Bean Validation دارند،
    و همین دلیل پشتیبانی `GlobalExceptionHandler` از `BindException` است.
  - **پارامترهای ساده** با `@RequestParam(required = false)` و
    `@DateTimeFormat(iso = ISO.DATE_TIME)` برای `Instant`، یا `@PathVariable`.
  - **صفحه‌بندی** با `@PageableDefault(size = 20, sort = "…")`؛ `Pageable` حل‌شده ابتدا از
    `SortWhitelistArgumentResolver` می‌گذرد (`WebConfig.addArgumentResolvers` آن را در ایندکس ۰
    قرار می‌دهد).
  - **فراخوان** با `@AuthenticationPrincipal HamyarPrincipal principal`.
  - **بدنهٔ اختیاری** با `@RequestBody(required = false)` (cancel، logout، refresh، تأیید
    پیشنهاد).
- نمونهٔ شکل کامل: `DoctorController.ownAppointments` یک principal، سه پارامتر کوئری اختیاری و یک
  pageable را ترکیب می‌کند.

### اعتبارسنجی چگونه کار می‌کند

فقط Bean Validation — هیچ اعتبارسنجی دستی در کنترلرها نیست. دو سازوکار:

1. محدودیت‌های فیلد روی اجزای record در DTO (`@NotBlank`، `@Email`، `@Size`، `@Pattern`، `@Future`،
   `@Past`، `@NotNull`، `@Min`، `@Max`، `@DecimalMin`، `@DecimalMax`).
2. **قواعد بین‌فیلدی** به‌صورت متدهای `@AssertTrue` روی record، با `@JsonIgnore` تا به‌عنوان property
   سریال نشوند. نمونه‌های واقعی:
   - `RegisterRequest.isSelfServiceRole()` — فقط `PATIENT` می‌تواند خودثبت‌نام کند.
   - `BookAppointmentRequest.isShareSummaryConsistent()` — اشتراک‌گذاری به `assessmentId` نیاز دارد.
   - `CreateSlotRequest.isTimeRangeValid()`، `isAddressPresent()`،
     `isMeetingUrlAbsentForInPerson()`.

نقض‌ها به `422 VAL-010` با آرایهٔ `fieldErrors` تبدیل می‌شوند (نگاه کنید به
[13-error-handling-and-validation.md](13-error-handling-and-validation.md)).

### پاسخ‌ها چگونه تولید می‌شوند

- هندلرها مستقیماً recordهای DTO را برمی‌گردانند (Jackson آن‌ها را سریال می‌کند). `ResponseEntity` فقط
  وقتی استفاده می‌شود که وضعیت یا هدری غیرپیش‌فرض باشد:
  - `AppointmentController.book` و `BookingProposalController.confirm` یک
    `ResponseEntity.created(location)` با هدر `Location` از طریق `ServletUriComponentsBuilder`
    می‌سازند.
  - `AvailabilitySlotController.nextAvailable` مقدار `ResponseEntity.ok(...)` یا `204 No Content`
    برمی‌گرداند.
  - چهار هندلر `AuthController` (`register`، `login`، `refresh`، `logout`) یک `ResponseEntity` با
    هدرهای `Set-Cookie` برمی‌گردانند؛ helper خصوصی `withCookies(...)` این هدرها را اضافه می‌کند.
- `@ResponseStatus` مقدار `201` را تنظیم می‌کند (`registerDoctor`، `create`، `bulkCreate`، ایجاد نظر،
  ایجاد پیش‌نویس، تأیید پیشنهاد، ایجاد ارزیابی، ایجاد تخصص) و `204` را (`changePassword`،
  `deleteAccount`، حذف اسلات، حذف یادآوری، رد پیش‌نویس، رد پیشنهاد، mark-all-read، حذف نظر، حذف
  ارزیابی).
- توکن‌ها **در بدنه نیستند**: `AuthController.session(...)` کوکی‌ها را از `authCookies.issue(tokens)`
  می‌گیرد، آن‌ها را به‌صورت `Set-Cookie` می‌گذارد و سپس `AuthSessionResponse` را برمی‌گرداند — رکوردی که
  فقط `user`، `tokenType` و `expiresIn` دارد.

### مجوز دسترسی در این لایه

- `@PreAuthorize("hasRole('DOCTOR')")` یازده بار، `PATIENT` دو بار، `ADMIN` یک بار (سطح کلاس) ظاهر
  می‌شود.
- قاعدهٔ جای‌گذاری: سطح کلاس وقتی **همهٔ** هندلرها به نقش نیاز دارند (`AdminController`)، سطح متد وقتی
  کنترلر مسیرهای عمومی و محافظت‌شده را میکس می‌کند (`DoctorController`، `AvailabilitySlotController`،
  `ReviewController`، `AppointmentController`، `SessionController`، `BookingProposalController`).
- مالکیت هرگز اینجا بررسی نمی‌شود — به کوئری ریپازیتوری رانده می‌شود.

### استثناها چگونه مدیریت می‌شوند

کنترلرها هیچ `try/catch` ندارند. سرویس‌ها زیرکلاس‌های type‌دار `ApiException` پرتاب می‌کنند؛ تنها
`@RestControllerAdvice` (`common/exception/GlobalExceptionHandler`) آن‌ها را تبدیل می‌کند. افزون بر آن،
`auth/api/LogoutCookieAdvice` — یک `ResponseBodyAdvice<Object>` بسیار کوچک — وقتی بدنهٔ پاسخ یک
`ErrorResponse` باشد و request attribute خروج تنظیم شده باشد، هدرهای `Set-Cookie` پاک‌سازی را اضافه
می‌کند. این advice بدنه، وضعیت یا کد خطا را تغییر نمی‌دهد و منطق مدیریت خطا را تکرار نمی‌کند.

### مستندسازی OpenAPI

هر هندلر `@Operation(operationId, summary, description)` به‌همراه `@ApiResponses` دارد؛ عملیات‌های
محافظت‌شده `@SecurityRequirement(name = "bearerAuth")` اضافه می‌کنند (سطح کلاس یا متد). پاسخ‌های
عمومی و تکراری (۴۰۱/۴۰۳/۵xx و اسکیمای خطا) به‌صورت مرکزی توسط `common/config/ApiErrorResponsesCustomizer`
تزریق می‌شوند، پس کنترلرها فقط چیزهای مخصوص endpoint خود را مستند می‌کنند.

> متن این annotationها به انگلیسی است، چون داخل سورس Java قرار دارند و دامنهٔ این کار تغییر کد Java را
> مجاز نمی‌داند. هم‌خوانی محتوای آن‌ها با کد در فصل ۵ و ۱۳ بررسی شده است.

---

## ۴.۲ لایهٔ سرویس (`<module>/service`)

**چه می‌کند.** همهٔ قواعد کسب‌وکار، همهٔ مرزهای تراکنش، همهٔ بررسی‌های مالکیت و هماهنگی mapping.

### مسئولیت‌های منطق کسب‌وکار

| نوع قاعده | مثال | کلاس.متد |
|---|---|---|
| مالکیت | «یادآوری حساب دیگر ۴۰۴ است» | `ReminderService.owned` |
| ماشین حالت | فقط `CONFIRMED` قابل تکمیل است | `ReminderService.requireConfirmed` |
| پنجره‌های زمانی | لینک ورود از `startAt − 15 min` تا `endAt` | `SessionService.session` |
| سازگاری بین‌موجودیتی | اسلات باید مال پزشک و باز/آینده/فروخته‌نشده باشد | `AppointmentService.requireSlotDoctor`، `requireBookable` |
| مقادیر مشتق | یادآوری نوبت در `startAt − leadTime` | `ReminderService.syncAppointmentReminder` |
| حریم خصوصی | کد ملی هرگز map نمی‌شود؛ اشتراک ارزیابی به هر دو شرط نیاز دارد | `UserMapper`، `SharedSummaryService` |
| نرمال‌سازی | ایمیل با حروف کوچک، ارقام فارسی → ASCII | `AuthService.normalizeEmail/normalizeDigits` |
| تصادفی‌سازی / هش | توکن تمدید، هش SHA-256 | `AuthService.newRefreshToken/hash` |

### مدیریت تراکنش

- تقریباً هر سرویس در سطح کلاس `@Transactional(readOnly = true)` دارد و روی هر متد تغییردهنده
  `@Transactional`. سرویس‌هایی که این کار را می‌کنند: `UserService`، `DoctorService`،
  `AvailabilitySlotService`، `SpecialtyService`، `AppointmentService`، `SessionService`،
  `BookingProposalService`، `ReviewService`، `SharedSummaryService`، `ReminderService`،
  `NotificationService`، `AssessmentService`، `AdminService`، `LocationService`.
- استثناها: `AuthService` و `OtpService` annotation سطح کلاس **ندارند** — `AuthService` فقط متدهای
  نویسنده را علامت می‌زند (`register`، `registerDoctor`، `resetPassword`، `login`، `refresh`، `logout`)،
  چون مراحل فقط-OTP نباید تراکنش باز کنند. `AuditService` از
  `@Transactional(propagation = REQUIRED)` استفاده می‌کند تا به تراکنش فراخوان بپیوندد (دستور
  `set_config(..., true)` که صادر می‌کند محلیِ تراکنش است).
- مرزهای تراکنش از use case پیروی می‌کنند نه از موجودیت‌ها: رزرو در **یک** تراکنش `appointments`،
  `virtual_sessions`، `reminders`، `notifications` را می‌نویسد.
- `spring.jpa.open-in-view=false`، پس هر چیزی که mapper لازم دارد باید پیش‌تر با `@EntityGraph` روی متد
  ریپازیتوری fetch شده باشد.
- زمان‌بند (`ReminderDispatchScheduler`) **تراکنشی نیست**: برای هر ردیف دو سرویس تراکنشی را صدا می‌زند تا
  شکست یکی، کل دسته را rollback نکند.

### ارتباط بین سرویس‌ها

تزریق مستقیم constructor؛ بدون اینترفیس، بدون رویداد. یال‌های قابل توجه:

| فراخوان | فراخوانده | چرا |
|---|---|---|
| `AppointmentService` | `ReminderService` | ساخت/بازتنظیم/لغو یادآوری نوبت |
| `AppointmentService` | `SessionService` | باز/بسته کردن جلسهٔ مجازی |
| `AppointmentService` | `NotificationService` | رزرو/جابه‌جایی/لغو/تکمیل |
| `AppointmentService` | `AuditService` | اعلام عامل به تریگرهای audit |
| `BookingProposalService` | `AppointmentService.book` | تأیید، از همان تراکنش رزرو استفاده می‌کند |
| `AssessmentService` | `BookingProposalService.createFromAssessment` | گام ارجاع ۴.۱.۵ |
| `UserService` | `ReminderService.realignAppointmentReminders` | تغییر تنظیم زمان پیش‌آگاهی |
| `AuthService` | `OtpService`، `JwtAccessTokenIssuer`، `AccessTokenStore`؛ و کنترلر → `AuthCookieService` | توکن‌ها و کدها |
| `OtpService` | `NotificationService.sendOtp` | تنها مسیر به ایمیل |
| `AdminService` | `NotificationService` | اطلاع به پزشک هنگام تأیید/رد |
| `AvailabilitySlotService` | `AppointmentRepository` (ریپازیتوری بین‌ماژولی) | آزاد/ارجاع‌دار بودن اسلات |

### قواعد کسب‌وکار و اعتبارسنجی

اعتبارسنجی بر اساس ماهیت تقسیم می‌شود:

- **شکل** (نوع، بازه، قالب) → annotationهای DTO، پیش از اجرای سرویس رد می‌شوند.
- **معنا** (این اسلات مال این پزشک است؟ این انتقال مجاز است؟) → سرویس، با پرتاب
  `BusinessRuleViolationException` (`422 BIZ-010`)، `ConflictException` (`409 BIZ-00x`)،
  `ForbiddenOperationException` (`403 AUTH-011`)، `ResourceNotFoundException` (`404 RES-001`).
- **آخرین سد** → محدودیت‌ها و تریگرهای دیتابیس؛ `DataIntegrityViolationException` در advice به
  `409 BIZ-001` تبدیل می‌شود.

---

## ۴.۳ لایهٔ ریپازیتوری (`<module>/repository`)

**چه می‌کند.** فقط دسترسی به ماندگاری. ۲۳ اینترفیس Spring Data JPA، همه با
`extends JpaRepository<Entity, IdType>`.

### استفاده از Spring Data JPA

چهار سبک هم‌زیستی دارند:

1. **متدهای کوئری مشتق (derived)** — `findByEmail`، `existsByEmail`، `existsByNationalId`،
   `findByUserId`، `findByIdAndUserId`، `findByProvinceIdOrderByNameAsc`،
   `findByAppointmentId`، `findByUserIdOrderByCreatedAtDesc`، `existsBySlotIdAndStatusIn`،
   `existsByLicenseNumber`، …
2. **متن JPQL در `@Query`** (به‌صورت text block جاوا، با پارامترهای نام‌دار) برای هر چیز بدون فیلتر
   اختیاری: `DoctorRepository.findNearbyVerified`، `findDistrictsOfVerifiedDoctors`؛
   `AvailabilitySlotRepository.findNextOpen`، `existsOpenOverlapping`، `findOverlapping`؛
   `AppointmentRepository.findByIdForParty`، `existsPatientOverlap`، `findUpcomingForPatient`؛
   `ReminderRepository.findRelevantForDay`، `findDueForNotification`، `findStaleForNotification`؛
   `DoctorReviewRepository.findApprovedByDoctor`، `summarizeApproved`؛ `NotificationRepository.findFeed`.
3. **derived + `@EntityGraph`** برای کنترل fetch بدون JPQL.
4. **Specification روی `JpaSpecificationExecutor`** برای فیلترهای اختیاری: `AppointmentSpecifications`
   (`ownedBy`، `heldByDoctor`)، `ReminderSpecifications.ownedBy`،
   `AvailabilitySlotSpecifications` (`open`، `ownedBy`)، `DoctorSpecifications.verified` و
   `DoctorReviewSpecifications.withApproval`. ریپازیتوری‌ها هم‌زمان `JpaSpecificationExecutor` را
   extend می‌کنند و `findAll(spec, …)` را با همان `@EntityGraph` قبلی override می‌کنند تا گراف fetch
   عوض نشود.

**هیچ** Querydsl و **SQL بومی داخل ریپازیتوری‌ها** وجود ندارد. تنها کوئری
بومی کد در `AuditService.recordActor` است (`select set_config('hamyar.user_id', :actor, true)`).

### کوئری‌های سفارشی و منظورشان

- «فیلتر اختیاری» با Specification ساخته می‌شود: هر شرط فقط وقتی به کوئری اضافه می‌شود که مقدار
  داشته باشد. الگوی قدیمی `(:param is null or column = :param)` حذف شد، چون PostgreSQL نوع پارامتر
  null را تشخیص نمی‌دهد (`could not determine data type of parameter $n`) و هر درخواست بدون آن فیلتر
  با ۵۰۰ شکست می‌خورد؛ H2 این خطا را نشان نمی‌داد، پس تست‌های H2 آن را پنهان می‌کردند.
- شرط مالکیت (کاربر/پزشک جاری) همیشه در Specification اضافه می‌شود، مستقل از فیلترهای اختیاری.
- ثابت‌های enum در JPQL به‌صورت کامل (fully qualified) نوشته می‌شوند (مثلاً
  `ir.ArkByte.hamyar.doctor.domain.DoctorVerificationStatus.VERIFIED`) چون پارامتر enum در JPQL بین
  providerها دست‌وپاگیر است.
- جست‌وجوی نزدیک‌ترین یک دستور است: bounding box (`between`) + `exists` روی اسلات‌های باز و آیندهٔ
  `IN_PERSON`/`BOTH` + عبارت haversine (`6371 * 2 * asin(sqrt(...))`) برای شعاع و `order by`.

### قفل و همزمانی

| سازوکار | محل | اثر |
|---|---|---|
| قفل نوشتن بدبینانه | `AvailabilitySlotRepository.findByIdForUpdate` (`@Lock(PESSIMISTIC_WRITE)`) | رزرو/جابه‌جایی روی ردیف اسلات را سریال می‌کند |
| قفل خوش‌بینانه | `@Version` روی `Doctor`، `AvailabilitySlot`، `Appointment` | ویرایش هم‌زمان `ObjectOptimisticLockingFailureException` می‌دهد → `409 BIZ-004` |
| به‌روزرسانی انبوه | `RefreshTokenRepository.revokeAllActiveByUserId`، `NotificationRepository.markAllReadByUserId` (`@Modifying(clearAutomatically = true)`) | یک دستور، و context ماندگاری پاک می‌شود |
| محدودیت‌های دیتابیس | `uq_appt_active_slot`، دو بازهٔ `EXCLUDE USING gist`، FKهای ترکیبی | سد نهایی در برابر رزرو دوباره |

### رابطه با موجودیت‌ها

ریپازیتوری‌ها هیچ‌گاه در مجموعه‌ها پیمایش نمی‌کنند (چون وجود ندارند). associationها را با
`@EntityGraph(attributePaths = {...})` fetch می‌کنند، مثلاً نوبت‌ها همیشه `patient, doctor, doctor.user,
doctor.specialty, slot` را fetch می‌کنند؛ پزشکان `user, specialty, address, address.city,
address.city.province`.

### Projection

یک projection اینترفیسی: `DoctorReviewRepository.RatingSummary` با `getAverage()` / `getReviewCount()`
که `summarizeApproved` (یک aggregate JPQL) برمی‌گرداند. بقیه موجودیت برمی‌گردانند.

---

## ۴.۴ لایهٔ دامنه / موجودیت (`<module>/domain`)

**چه می‌کند.** مدل رابطه‌ای را map می‌کند و واژگان enum محصول را حمل می‌کند. ۲۴ کلاس `@Entity` روی ۲۴
جدول (`EntityModelTest` دقیقاً همین را assert می‌کند).

### مسئولیت و شکل موجودیت‌ها

- همهٔ موجودیت‌ها از `@Id @GeneratedValue(strategy = IDENTITY)` و Lombok `@Getter @Setter` با یک
  constructor بدون آرگومان `protected` به‌همراه یک constructor عمومی برای فیلدهای الزامی استفاده
  می‌کنند.
- **همهٔ associationها یک‌طرفه `@ManyToOne`/`@OneToOne` با `FetchType.LAZY` هستند.** تأیید شده: **هیچ
  `@OneToMany`، هیچ `@ManyToMany` و هیچ `@ElementCollection`** در کد نیست. خواندن aggregateها با
  کوئری‌های صریح انجام می‌شود، نه با پیمایش مجموعه.
- **دقیقاً یک cascade**: `Doctor.address` (`CascadeType.ALL, orphanRemoval = true`)، چون آدرس به
  پروفایل پزشک تعلق دارد.
- `equals`/`hashCode`: برابری بر پایهٔ id با `hashCode` ثابت در سطح کلاس (اصطلاح ایمن Hibernate برای
  موجودیت‌های با id تولیدشده)؛ `toString` عمداً فقط id/status را چاپ می‌کند تا دادهٔ شخصی (کد ملی، متن
  علائم، ایمیل) هرگز از طریق موجودیت به لاگ نرسد.
- Auditing: `@CreationTimestamp`/`@UpdateTimestamp` (Hibernate) فیلدهای `createdAt`/`updatedAt` را پر
  می‌کنند؛ `passwordChangedAt`، `confirmedAt`، `completedAt`، `cancelledAt`، `issuedAt`،
  `notificationSentAt` صراحتاً از `Clock` تزریق‌شده تنظیم می‌شوند.
- annotationهای Jakarta Validation روی موجودیت‌ها هم هستند (`@NotBlank`، `@Pattern`، `@DecimalMin`،
  `@Positive`) — همان قواعد DDL را مستند می‌کنند و ذخیره‌های برنامه‌نویسی‌شده را محافظت می‌کنند.

### روابط موجودیت‌ها (نمای کلی؛ نمودار ER کامل در فصل ۷)

```
User 1—0..1 Doctor            Doctor *—1 Specialty
User 1—0..1 UserPreference    Doctor 1—0..1 Address *—1 City *—1 Province
User 1—* RefreshToken         Doctor 1—* AvailabilitySlot
User 1—* Reminder             AvailabilitySlot 1—* Appointment (via slot_id + copied times)
User 1—* Notification         Appointment 1—0..1 VirtualSession
User 1—* AiAssessment         Appointment 1—* DoctorReview
User 1—* BookingProposal      Appointment 1—0..1 Prescription 1—* PrescriptionItem
User *—1 Role                 Appointment 1—* MedicalDocument 1—* DocumentAccessLog
```

### شمارشی‌ها (enumها)

| enum | مقادیر | نحوهٔ ذخیره |
|---|---|---|
| `RoleName` | `PATIENT`، `DOCTOR`، `ADMIN` | `roles.name` (رشته)، claim توکن `role` |
| `FontSize` | `SMALL`، `MEDIUM`، `LARGE` | `user_preferences.font_size` |
| `DoctorVerificationStatus` | `PENDING`، `VERIFIED`، `REJECTED` | `doctors.verification_status` |
| `SlotSessionType` | `IN_PERSON`، `VIRTUAL`، `BOTH` | `availability_slots.session_type_code` |
| `ConsultationType` | `IN_PERSON`، `VIRTUAL` | `appointments.session_type_code` |
| `AppointmentStatus` | `PENDING`، `CONFIRMED`، `CANCELLED`، `COMPLETED` | `appointments.status` |
| `BookingProposalStatus` | `DRAFT`، `CONFIRMED`، `REJECTED`، `EXPIRED` | `booking_proposals.status` |
| `VirtualSessionStatus` | `SCHEDULED`، `IN_PROGRESS`، `COMPLETED`، `CANCELLED` | `virtual_sessions.status` |
| `Provider` (هدف PRD) | `SELF_HOSTED_JITSI`، `JAAS`، `FALLBACK_LINK` | **پیاده‌سازی نشده** |
| `ProviderStatus` (هدف PRD) | `AVAILABLE`، `DEGRADED`، `UNAVAILABLE`، `UNKNOWN` | **پیاده‌سازی نشده** |
| `ReminderStatus` | `CONFIRMED`، `COMPLETED`، `CANCELLED`، `DISMISSED` | `reminders.status` |
| `ReminderType` | `APPOINTMENT` | `reminders.type` |
| `NotificationType` | `REMINDER_DUE`، `APPOINTMENT_BOOKED`، `APPOINTMENT_RESCHEDULED`، `APPOINTMENT_CANCELLED`، `APPOINTMENT_COMPLETED`، `DOCTOR_VERIFIED`، `DOCTOR_REJECTED`، `TEST`، `OTP` | `notifications.type` |
| `NotificationEntityType` | `REMINDER`، `APPOINTMENT`، `DOCTOR` | `notifications.entity_type` |
| `AssessmentEngine` | `LLM`، `RULE_BASED` | `ai_assessments.engine` |
| `AuditAction` | `INSERT`، `UPDATE`، `DELETE` | `audit_logs.action` |
| `PrescriptionStatus` | `DRAFT`، `ISSUED`، `CANCELLED` | `prescriptions.status` |
| `DocumentAccessAction` | `VIEW`، `DOWNLOAD` | `document_access_logs.action` |
| `AttendanceMethod` (DTO) | `VIDEO`، `IN_PERSON` | ذخیره نمی‌شود |
| `NextStepSuggestion` (DTO) | `BOOK_APPOINTMENT`، `EMERGENCY_CARE`، `NONE` | ذخیره نمی‌شود |
| `WeekDay` (DTO) | `MON`…`SUN` | فقط درخواست (`BulkCreateSlotsRequest`) |

همهٔ enumهای ماندگار `@Enumerated(EnumType.STRING)` دارند؛ محدودیت‌های CHECK در DDL دقیقاً همان مقادیر
را فهرست می‌کنند.

### محدودیت‌های کسب‌وکاری که مدل حمل می‌کند

- `Reminder.markNotificationSent` / `clearNotificationSent` — تنها متدهای موجودیت؛ «یک ارسال برای هر
  وقوع» را کدگذاری می‌کنند.
- `Address.keyOf/normalize/toSingleLine` — `district_key` مشتق و ترکیب نمایشی.
- ثابت‌های `UserPreference` (`DEFAULT_/MIN_/MAX_REMINDER_LEAD_TIME_MINUTES`) منبع واحد کرانه‌های زمان
  پیش‌آگاهی هستند که هم اعتبارسنجی و هم `UserService` از آن‌ها استفاده می‌کنند.
- `Role` و `AuditLog` با `@Immutable` هستند.

---

## ۴.۵ لایهٔ DTO (`<module>/api/dto`)

**چه می‌کند.** قرارداد روی سیم (wire contract). ۸۷ نوع، تقریباً همه `record`، در پکیج `api.dto` ماژول
خودشان.

- **نوع درخواست و پاسخ جدا هستند.** `RegisterRequest` در برابر `AuthSessionResponse`؛
  `BookAppointmentRequest` در برابر `BookAppointmentResponse`؛ `UpdateSlotRequest` در برابر
  `DoctorSlotResponse`/`SlotResponse`.
- **نمای متفاوت از یک موجودیت، DTO متفاوت است**: `AppointmentResponse` به‌صورت نمای بیمار یا نمای
  پزشک برگردانده می‌شود (نمای پزشک شامل `PatientSummaryResponse` است)؛ اسلات عمومی (`SlotResponse`) آدرس
  جلسه را پنهان می‌کند، اسلات شخصی (`DoctorSlotResponse`) آن را به‌همراه شناسهٔ رزرو نشان می‌دهد.
- **enumها فقط وقتی DTO هستند که مقدار خالص سیم باشند** (`WeekDay`، `AttendanceMethod`،
  `NextStepSuggestion`).
- **اعتبارسنجی اینجاست**، نه در سرویس‌ها؛ قواعد بین‌فیلدی از `@AssertTrue` + `@JsonIgnore` استفاده
  می‌کنند.
- **OpenAPI**: `@Schema` روی نوع و روی اجزا با description/example/format/`requiredMode`. سه enum DTO
  بالا و `AuthTokensResponse` استثناهای آگاهانه‌اند.
- **موجودیت‌ها هرگز نشت نمی‌کنند.** جایی که پاسخ به هش رمز، کد ملی، کلید ذخیره‌سازی یا آدرس جلسه نیاز
  داشت، DTO به‌سادگی چنین فیلدی ندارد.

---

## ۴.۶ لایهٔ Mapper (`<module>/mapper`)

**چه می‌کند.** موجودیت → DTO و DTO/درخواست → موجودیت. ۹ mapper، همه کلاس‌های `@Component` دست‌نویس و
بدون state (`AuthMapper`، `UserMapper`، `DoctorMapper`، `AppointmentMapper`، `ReminderMapper`،
`NotificationMapper`، `AssessmentMapper`، `AdminMapper` و `PageMapper` در `common`).

قراردادهایی که هر mapper رعایت می‌کند:

- **constructorهای موقعیتی**، بدون reflection، بدون MapStruct:
  `new AppointmentResponse(id, status, …)`.
- **مقادیر محاسبه‌شده پارامتر هستند**، نه خوانده‌شده از محیط: `AppointmentMapper.toSessionInfo`
  پارامترهای `includeJoinUrl` و `joinUrl` را می‌گیرد؛ `toPreview` بلوک حضور، پرچم اشتراک‌گذاری و زمان
  پیش‌آگاهی را می‌گیرد. **هیچ mapper ساعت را نمی‌خواند.**
- **mapping تودرتو واگذار می‌شود**: `AppointmentMapper` از `DoctorMapper.toSummary/toSpecialty` استفاده
  می‌کند.
- **قرارداد Javadoc «requires fetched»** فهرست associationهایی است که فراخوان باید load کرده باشد،
  مثلاً `AppointmentMapper` به `appointment.doctor.user`، `doctor.specialty`، `patient`، `slot`،
  `assessment`، `cancelledBy`، `rescheduledFrom`، `proposal.specialty` نیاز دارد.
- **متدهای به‌روزرسانی موجودیت می‌گیرند**: `applyProfile`، `applyPreferences`، `applySlotUpdate`،
  `applyProposalUpdate`، `applyCancellation`، `applyShareSummary`، `applySessionLink`،
  `applyDraftUpdate`، `applyProfileUpdate`.
- **حریم خصوصی در mapper اعمال می‌شود**: `UserMapper` هیچ‌جا کد ملی، هش رمز یا شمارندهٔ قفل ندارد.

`PageMapper.toPageResponse(Page<E>, Function<E,R>)` یک helper ایستا (نه bean) است که `Page` اسپرینگ دیتا
را به `PageResponse` تبدیل می‌کند.

---

## ۴.۷ لایهٔ استثنا و `common`

### استثناهای سفارشی

`ApiException` (abstract، حامل `HttpStatus` + `String code`) با این زیرکلاس‌ها:

| استثنا | وضعیت | کد | نمونهٔ پرتاب‌کننده |
|---|---|---|---|
| `InvalidCredentialsException` | ۴۰۱ | `AUTH-001` | ورود، تغییر رمز |
| `InvalidTokenException` | ۴۰۱ | `AUTH-002` | تأیید OTP، تمدید، خروج، fallback کوکی |
| `AccountLockedException` | ۴۰۱ | `AUTH-003` | ورود پس از ۵ شکست |
| `AccountDisabledException` | ۴۰۱ | `AUTH-004` | ورود/تمدید برای حساب غیرفعال یا پزشک تأییدنشده |
| `ForbiddenOperationException` | ۴۰۳ | `AUTH-011` | پزشک تأییدنشده در انتشار اسلات، خلاصهٔ به‌اشتراک‌گذاشته‌نشده |
| `SessionWindowException` | ۴۰۳ | `AUTH-012` | لینک ورود بیرون از پنجره (حامل `availableFrom`) |
| `ResourceNotFoundException` | ۴۰۴ | `RES-001` | هر «پیدا نشد یا مال تو نیست» |
| `ConflictException` | ۴۰۹ | `BIZ-001`/`002`/`003`/`004` | تکراری، اسلات گرفته، هم‌پوشانی، حالت نامعتبر |
| `BusinessRuleViolationException` | ۴۲۲ | `BIZ-010` | زمان گذشته، نوع ناسازگار، ارزیابی متعلق به دیگران |
| `InvalidSortPropertyException` | ۴۰۰ | `VAL-001` | لیست سفید مرتب‌سازی |
| `IntegrationUnavailableException` | ۵۰۳ | `SRV-002` | stub تبدیل گفتار به متن |
| `NotificationDeliveryException` | ۵۰۳ | `SRV-003` | شکست ایمیل OTP |

`ErrorCodes` ثابت‌های رشته‌ای را نگه می‌دارد؛ `ErrorResponse`/`FieldErrorResponse` DTOها هستند.

### مدیریت سراسری استثنا

یک `@RestControllerAdvice` با **۱۵** متد `@ExceptionHandler` — جدول کامل در
[13-error-handling-and-validation.md](13-error-handling-and-validation.md). در کنار آن،
`LogoutCookieAdvice` یک `ResponseBodyAdvice` است که فقط برای درخواست خروج و فقط هدر `Set-Cookie` اضافه
می‌کند (بدون تکرار منطق خطا).

### ساختار پاسخ استاندارد API

- موفق: خود DTO (بدون envelope)، یا `PageResponse<T>` برای فهرست‌ها.
- شکست: `ErrorResponse{timestamp,status,code,message,fieldErrors}` — بدون stack trace، بدون نام کلاس
  استثنا (`server.error.include-message=never`، `include-stacktrace=never`).

### ابزارهای مشترک

| ابزار | کاربرد |
|---|---|
| `common/web/HamyarPrincipal` | `(id, role)` فراخوان؛ helper `hasRole` |
| `common/web/PageResponse` | پوشش صفحه |
| `common/web/SortWhitelistArgumentResolver` | رد propertyهای ناشناختهٔ `sort` (`400`) |
| `common/mapper/PageMapper` | `Page` → `PageResponse` |
| `common/util/Digits` | ارقام فارسی/عربی → ASCII (کد پستی، کد ملی، تلفن) |
| `common/config/TimeConfig` | beanهای `Clock` (UTC) و `ZoneId` (`Asia/Tehran`) |
| `common/config/SchedulingConfig` | `@EnableScheduling` |
| `common/config/PasswordConfig` | bean `BCryptPasswordEncoder` |
| `common/config/OpenApiConfig` | Info، اسکیمای `bearerAuth`، server |
| `common/config/ApiErrorResponsesCustomizer` | پاسخ‌های خطای مشترک روی هر عملیات |

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (لایه‌های فعلی ویدیو و وابستگی مستقیم به `JaaS`)، ب (پورت/آداپتور و DTOهای افزایشی) و ج (شکاف) اضافه شد.
- `Provider` و `ProviderStatus` به‌عنوان `enum`های هدف و «پیاده‌سازی نشده» به جدول شمارشی‌ها افزوده شدند.
- شمارش‌های کهنهٔ موجودیت/DTO/کنترلر در بخش الف اصلاح شد.
