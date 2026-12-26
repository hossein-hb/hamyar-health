# ۱۱. جریان‌های اجرایی مهم

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام کلاس‌ها، متدها، مسیر `endpoint`ها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند. نمودارهای `Mermaid` ذاتاً چپ‌به‌راست‌اند و متن فارسی پیرامون آن‌ها آمده است.

## الف) وضعیت فعلی (As-Is) — جریان ورود و وب‌هوک

**ورود به جلسهٔ مجازی (`GET /appointments/{id}/session`)**: `SessionController.session` هدر `no-store` را ست می‌کند و `SessionService.session` را صدا می‌زند. سرویس نوبت را با `findByIdForParty` می‌خواند، وضعیت `PENDING`/`CONFIRMED` را چک می‌کند، برای `IN_PERSON` پاسخ بدون لینک برمی‌گرداند، پنجرهٔ `[startAt - 15m, endAt]` را با `Clock` بررسی می‌کند (`SessionWindowException`) و سپس `startIfScheduled` وضعیت `SCHEDULED` را به `IN_PROGRESS` می‌برد (مستقل از `JaaS`). اگر `JaasProperties.isEnabled()` نباشد، دادهٔ ذخیره‌شدهٔ جلسه با `joinUrl=null` و `meeting=null` و پاسخ `200` برمی‌گردد. اگر `JaaS` فعال باشد، `withMeeting` نام اتاق را با `JaasRoomService.roomFor` تضمین می‌کند (`MeetingUrlGenerator` اتاق `hamyar-<32hex>` می‌سازد و در `availability_slots.meeting_url` می‌نویسد)، `JaasTokenIssuer.issue` توکن `RS256` را با `moderator` فقط برای پزشک صادر می‌کند و `SessionMeetingResponse` با فیلد `room` را برمی‌گرداند.

```mermaid
sequenceDiagram
    autonumber
    participant C as بیمار یا پزشک
    participant CT as SessionController
    participant SS as SessionService
    participant RS as JaasRoomService
    participant TI as JaasTokenIssuer
    participant DB as PostgreSQL
    C->>CT: GET /appointments/{id}/session
    CT->>SS: session(userId, id)
    SS->>DB: AppointmentRepository.findByIdForParty
    SS->>SS: بررسی وضعیت و پنجرهٔ [startAt-15m, endAt]
    SS->>DB: VirtualSessionRepository.findByAppointmentId (startIfScheduled)
    alt JaaS غیرفعال
        SS-->>CT: SessionInfoResponse(joinUrl=null, meeting=null)
    else JaaS فعال
        SS->>RS: roomFor(appointment) [ساخت/بازخوانی اتاق]
        RS->>DB: AvailabilitySlotRepository.save در صورت چرخش اتاق
        SS->>TI: issue(room, callerId, name, now, endAt, moderator)
        TI-->>SS: SignedJaasToken
        SS-->>CT: SessionInfoResponse(joinUrl, meeting)
    end
    CT-->>C: 200 + Cache-Control: no-store
```

**وب‌هوک `JaaS` (`POST /webhooks/jaas`)**: `JaasWebhookController.receive` بدنهٔ خام را تا ۱۰۰KB می‌خواند، `JaasSignatureVerifier.verify` امضای `X-Jaas-Signature` (`t`، `v1`، `HMAC-SHA256`، تلورانس ۳۰۰s) را بررسی می‌کند، `JaasWebhookIntakeService.store` رویداد را با `idempotency_key` یکتا در `jaas_webhook_events` ذخیره می‌کند (`23505` = تکراری → `200`). `JaasWebhookProcessingScheduler` هر ۳۰ ثانیه رویدادهای `PENDING` را بر اساس `event_ts` می‌خواند، `JaasWebhookClaimService` با `UPDATE` شرطی و `claim_token` قفل می‌کند، `JaasWebhookEventProcessor` در تراکنش `REQUIRES_NEW` با `FOR UPDATE` هندلر را اجرا می‌کند (`JaasRoomBindingHandler` برای `ROOM_CREATED`/`ROOM_DESTROYED`، `JaasParticipantConnectionHandler` برای `PARTICIPANT_JOINED`/`PARTICIPANT_LEFT`) و خطا با `back-off` نمایی تا ۵ تلاش تکرار یا `FAILED` می‌شود.

**لینک جایگزین مشترک Google Meet (`GET`/`PUT /appointments/{id}/session/fallback-link`) — جریان دستی Phase 2:**

1. پزشک همان نوبت نشانی Google Meet را با `PUT` و بدنهٔ `{ "url": "..." }` ثبت می‌کند؛ فقط نقش `DOCTOR` با مالکیت پزشک (`findByIdAndDoctorUserIdForUpdate`).
2. سرویس نوبت را قفل می‌کند، سپس وضعیت و زمان را بررسی می‌کند: نوبت باید `PENDING` یا `CONFIRMED` و زمان پیش از `appointment.endAt` باشد؛ نوبت حضوری یا زمان در/پس از `endAt` با `422 BIZ-010` رد می‌شود و نشست مجازی ساخته نمی‌شود.
3. ردیف نشست مجازی سپس با `findByAppointmentIdForUpdate` قفل می‌شود (ترتیب قفل: نوبت سپس نشست). `GoogleMeetUrlValidator` نشانی را پیش از ذخیره اعتبارسنجی می‌کند (فقط `https://meet.google.com/xxx-xxxx-xxx`، حداکثر ۵۰۰ کاراکتر؛ خطا `422 VAL-010` روی فیلد `url`).
4. قانون first-write-wins: اگر لینک معتبر فعلی وجود دارد، همان URL پاسخ یکسان (`idempotent`) می‌دهد و URL معتبر متفاوت `409 BIZ-004` است؛ اگر لینک منقضی باشد، جایگزینی فقط پیش از `appointment.endAt` مجاز است.
5. بک‌اند لینک و انقضا (`appointment.endAt + hamyar.fallback-link.expiration-margin`، پیش‌فرض ۱۰ دقیقه) را روی `VirtualSession` ذخیره می‌کند؛ `@DynamicUpdate` ستون‌های نامرتبط نشست را حفظ می‌کند.
6. `GET` برای پزشک یا بیمار همان نوبت با `findByIdForParty` در دسترس است و همان `FallbackLinkResponse{appointmentId, url, expiresAt}` را برمی‌گرداند؛ وضعیت‌های `PENDING`/`CONFIRMED`/`COMPLETED` تا زمانی که لینک منقضی نشده است، از جمله پس از پایان نوبت، مجازند؛ نوبت حضوری یا لینک منقضی `422 BIZ-010`، وضعیت نامجاز `409 BIZ-004` و نبود نوبت/نشست/لینک/مالکیت `404 RES-001` است. هیچ اتصال Google Calendar یا Google Meet API وجود ندارد.

**در کد فعلی وجود ندارد:** جریان انتخاب ارائه‌دهنده، `failover`، `reconnect` و `healthCheck`. لینک جایگزین مشترک فقط به‌صورت جریان دستی بالا وجود دارد و آداپتور ارائه‌دهنده یا بخشی از انتخاب خودکار/`failover` نیست.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

**جریان انتخاب ارائه‌دهنده (هدف):** در ورود/درخواست جلسه، `ProviderSelectionService` با قفل ردیف جلسه وضعیت سلامت ارائه‌دهنده‌ها را می‌خواند (کش کوتاه `ProviderStatus`) و با اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` یکی را انتخاب و روی `VirtualSession` ثبت می‌کند. اگر جلسه قبلاً ارائه‌دهندهٔ ثبت‌شده دارد، همان برگردانده می‌شود (idempotent) و بازیابی ارائه‌دهندهٔ بالاتر جلسهٔ فعال را تغییر نمی‌دهد.

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت (فرانت‌اند)
    participant CT as SessionController
    participant SS as SessionService
    participant PS as ProviderSelectionService
    participant PV as VideoProvider
    participant DB as PostgreSQL
    C->>CT: درخواست جلسه/ورود (بدون انتخاب ارائه‌دهنده)
    CT->>SS: join/session(userId, id)
    SS->>PS: select(session) [قفل ردیف]
    PS->>DB: خواندن VirtualSession.provider ثبت‌شده
    alt ارائه‌دهنده قبلاً ثبت شده
        PS-->>SS: همان provider (idempotent)
    else انتخاب اولیه/بازگشت صریح
        PS->>PV: getStatus/healthCheck برای هر ارائه‌دهنده
        PV-->>PS: ProviderStatus
        PS->>PS: اولویت SELF_HOSTED_JITSI > JAAS > FALLBACK_LINK
        PS->>DB: ثبت provider، provider_status، fallback_reason
    end
    SS->>PV: join(session, user)
    PV-->>SS: JoinCredentials(url, token, expiresAt)
    SS-->>CT: پاسخ با دادهٔ ورود
    CT-->>C: 200
```

**جریان `failover` (هدف):** هنگام ناموجود شدن ارائه‌دهندهٔ انتخاب‌شده در یک جلسهٔ فعال، سرویس `failover` را آغاز می‌کند، `failover_count` را افزایش می‌دهد، `fallback_reason`/`provider_status` را ثبت می‌کند و پاسخ/اعلان `reconnect` می‌دهد. **انتقال شفاف جریان رسانهٔ زنده پشتیبانی نمی‌شود؛ هر دو شرکت‌کننده باید جلسه را ترک کنند و با دادهٔ ورود جدید دوباره وارد شوند.** `reconnect` صریح ارائه‌دهنده را دوباره ارزیابی می‌کند، اما بازیابی یک ارائه‌دهندهٔ بالاتر به‌خودی‌خود جلسهٔ فعال را جابه‌جا نمی‌کند.

**لینک جایگزین مشترک در حالت هدف (جدا از جریان دستی فعلی):** وقتی هر دو ارائه‌دهندهٔ سالم موجود نباشند، `FALLBACK_LINK` می‌تواند به‌صورت خودکار توسط `ProviderSelectionService` از طریق آداپتور آیندهٔ `FallbackLinkProvider` انتخاب شود؛ هر دو طرف همان `URL` را پس از کنترل `findByIdForParty` و داخل پنجره دریافت می‌کنند و `URL` تاریخ انقضا دارد. این انتخاب خودکار پیاده‌سازی نشده است؛ جریان دستی فعلی Phase 2 حفظ می‌شود و جای آن را نمی‌گیرد.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| جریان ورود به `JaaS` گره خورده | افزودن گام انتخاب و آداپتور پورت |
| نبود جریان `failover`/`reconnect` | پیاده‌سازی آغاز/پایان `failover`، افزایش `failover_count` و خروج/ورود دوباره |
| نبود اتصال لینک جایگزین به انتخاب خودکار/آداپتور (جریان دستی Phase 2 موجود است) | افزودن آداپتور آیندهٔ `FallbackLinkProvider` و اتصال آن به `ProviderSelectionService` بدون تغییر جریان دستی فعلی |
| نبود `healthCheck` | افزودن بررسی سلامت و کش کوتاه `ProviderStatus` |

---

هر جریان زیر از کلاس‌ها و متدهای واقعی ردیابی شده است. جایی که یک گام «در همان تراکنش» رخ می‌دهد، داخل
یک متد سرویس دارای `@Transactional` است.

---

## ۱۱.۱ رزرو نوبت (`POST /appointments`)

**کلاس‌ها:** `AppointmentController.book` → `AppointmentService.book` → `AvailabilitySlotRepository`،
`AppointmentRepository`، `AiAssessmentRepository`، `AppointmentMapper`، `SessionService`،
`ReminderService`، `NotificationService`، `AuditService`.

```mermaid
sequenceDiagram
    autonumber
    participant C as بیمار
    participant CT as AppointmentController
    participant AS as AppointmentService
    participant SR as AvailabilitySlotRepository
    participant AR as AppointmentRepository
    participant DB as PostgreSQL
    participant AU as AuditService

    C->>CT: POST /appointments {doctorId, slotId, sessionType?, assessmentId?, share?}
    CT->>AS: book(userId, request)   [@Transactional]
    AS->>DB: UserRepository.findById(userId)
    AS->>SR: findByIdForUpdate(slotId)  [SELECT ... FOR UPDATE]
    SR-->>AS: AvailabilitySlot (قفل‌شده)
    AS->>AS: requireSlotDoctor (مال doctorId؟ VERIFIED؟ پذیرش نوبت؟)
    AS->>AS: resolveType (BOTH نیاز به انتخاب صریح، اسلات نوع‌دار ناسازگاری را رد می‌کند)
    AS->>AS: requireBookable (باز؟ آینده؟ بدون نوبت فعال؟)
    AS->>AR: existsPatientOverlap(patient, ACTIVE, start, end)
    AS->>DB: AiAssessmentRepository.findByIdAndUserId (اگر assessmentId)
    AS->>AS: AppointmentMapper.toNewAppointmentFromSlot (وضعیت PENDING_PAYMENT، کپی زمان‌های اسلات)
    AS->>AS: snapshotPrice(price) + paymentExpiresAt = now + payment-timeout-minutes
    AS->>AR: save(appointment)
    AS->>AU: recordActor(userId) -> set_config('hamyar.user_id', ...)
    DB-->>AS: تریگر audit، audit_logs را می‌نویسد
    AS-->>CT: BookAppointmentResponse(status=PENDING_PAYMENT, paymentExpiresAt, reminderIds=[])
    CT-->>C: 201 Location: /appointments/{id}
```

چه چیزی می‌تواند خطا بدهد و کجا:

| وضعیت | تشخیص‌دهنده | نتیجه |
|---|---|---|
| شناسهٔ اسلات ناشناس | `findByIdForUpdate` خالی | `404 RES-001` |
| اسلات متعلق به پزشک دیگر | `requireSlotDoctor` | `422 BIZ-010` |
| پزشک تأییدنشده / نپذیرندهٔ نوبت | `requireSlotDoctor` | `403 AUTH-011` / `422 BIZ-010` |
| اسلات `BOTH` بدون انتخاب | `resolveType` | `422 BIZ-010` |
| اسلات بسته یا گذشته | `requireBookable` | `422 BIZ-010` |
| اسلات قبلاً رزرو شده | `existsBySlotIdAndStatusIn` | `409 BIZ-002` |
| بیمار رزرو هم‌پوشان دارد | `existsPatientOverlap` | `409 BIZ-003` |
| ارزیابی متعلق به دیگری | `requireOwnAssessment` | `422 BIZ-010` |
| دو بیمار برای یک اسلات مسابقه می‌دهند | قفل ردیف آن‌ها را سریال می‌کند؛ بازنده `BIZ-002` می‌بیند؛ محدودیت‌های exclusion دیتابیس سد نهایی هستند | `409` |

اثرهای جانبی در همان تراکنش: یک ردیف `appointments` در وضعیت `PENDING_PAYMENT` با snapshot قیمت و
`payment_expires_at`، و ردیف‌های audit که تریگرها می‌نویسند. جلسهٔ مجازی، یادآوری و اعلان
`APPOINTMENT_BOOKED` در این مرحله ساخته نمی‌شوند؛ آن‌ها در `AppointmentService.finalizeConfirmation`
پس از تأیید پرداخت (پرداخت از کیف پول یا callback موفق درگاه در همان تراکنش) اجرا می‌شوند. اسلات تا پایان
مهلت پرداخت برای این نوبت نگه داشته می‌شود و رزرو دوم روی همان اسلات `409 BIZ-002` می‌گیرد.

---

## ۱۱.۱.۱ تأیید پس از پرداخت و callback دیررس

- **پرداخت از کیف پول** (`PaymentService.payAppointmentFromWallet`): قفل ردیف نوبت با
  `findByIdAndPatientIdForUpdate` → بررسی مالکیت → اگر `PENDING_PAYMENT` و مهلت باز است ادامه، وگرنه
  `expireIfDue` (ذخیرهٔ `EXPIRED` با `noRollbackFor = ConflictException`) سپس `409 BIZ-004` با پیام
  «مهلت پرداخت این نوبت تمام شده است»؛ `EXPIRED` همان پیام، `CANCELLED`/`COMPLETED` پیام اختصاصی
  `409 BIZ-004`؛ `CONFIRMED` قدیمی بدون تغییر وضعیت و بدون finalize مجدد مجاز است → بررسی وجود هر تلاش
  پرداخت قبلی (`409 BIZ-004`، بدون کسر دوباره) → کسر idempotent کیف پول → `approve` پرداخت → `allocate`
  (دفاتر پزشک و پلتفرم) → برای `PENDING_PAYMENT`: `confirmAfterPayment` (پاک‌شدن `paymentExpiresAt`) و
  `finalizeConfirmation` (جلسهٔ مجازی، یادآوری، اعلان `APPOINTMENT_BOOKED` برای بیمار و پزشک). کمبود موجودی
  `422 BIZ-010` می‌دهد و کل تراکنش rollback می‌شود؛ نوبت `PENDING_PAYMENT` و مهلتش دست‌نخورده می‌ماند.
- **درگاه Mock** (`initiateAppointment` / `processCallback`): `initiateAppointment` فقط `PENDING_PAYMENT`
  با مهلت باز یا `CONFIRMED` قدیمی را می‌پذیرد؛ مهلت گذشته ابتدا `EXPIRED` و سپس `409 BIZ-004`؛
  `EXPIRED`/`CANCELLED`/`COMPLETED` هم `409 BIZ-004`. در `processCallback` قفل نوبت پیش از قفل پرداخت
  گرفته می‌شود؛ callback موفق برای `PENDING_PAYMENT` مهلت‌دار: `approve` + `allocate` +
  `confirmAfterPayment` + `finalizeConfirmation` در یک تراکنش. اگر مهلت گذشته باشد نوبت اول `EXPIRED`
  می‌شود و سپس `refundLateCollection` کل مبلغ را در صف بازپرداخت شبیه‌سازی‌شده می‌گذارد؛ برای نوبت
  `EXPIRED` یا `CANCELLED` هم همان مسیر بدون allocation/تأیید/اعلان اجرا می‌شود. callback تکراری
  (پرداخت `APPROVED`/`PARTIALLY_REFUNDED`/`REFUNDED`) فقط تأیید idempotent برمی‌گرداند. `approve` اداری
  همچنان `409 BIZ-004` است.
- **پرداخت PENDING درگاه هنگام لغو یا انقضا**: لغو `PENDING_PAYMENT` بدون رکورد مالی است و انقضا فقط
  نوبت را `EXPIRED` می‌کند؛ چون `initiateAppointment` روی `EXPIRED`/`CANCELLED` رد می‌شود و
  `payAppointmentFromWallet` هم هر تلاش قبلی پرداخت را رد می‌کند، پرداخت رقیب ساخته نمی‌شود. Scheduler
  انقضا در فاز سوم پرداخت‌های `PENDING` درگاه را برای نوبت‌های `EXPIRED` یا `CANCELLED` با
  `PaymentService.expirePending` (قفل ردیف پرداخت و گذار idempotent به `EXPIRED`) منقضی می‌کند. اگر بعداً
  callback موفق برسد، چون `PaymentStatus.EXPIRED` هم در `processCallback` حالت قابل‌دریافت است،
  `refundLateCollection` کل مبلغ را در صف بازپرداخت شبیه‌سازی‌شده می‌گذارد و allocation/تأیید/اعلان
  نمی‌سازد.
- **حذف اسلات**: `AppointmentRepository.deleteExpiredForSlot` فقط نوبت‌های `EXPIRED` بدون هیچ رکورد
  وابسته (پرداخت با هر وضعیت، allocation، دفتر پزشک/پلتفرم، cancellation، refund از طریق payment،
  reminder، جلسهٔ مجازی، تیکت، پیشنهاد، نظر، مدرک، نسخه، اعلان یا نوبت جابه‌جاشده) را حذف می‌کند.
  `AvailabilitySlotService.delete` ابتدا ردیف اسلات را `findByIdForUpdate` قفل می‌کند؛ اگر نوبت منقضی
  دارای رکورد وابسته باشد اسلات حذف نمی‌شود و `409 BIZ-004` با پیام «این بازه دارای نوبت منقضی با سابقه
  مالی یا رکورد وابسته است و قابل حذف نیست» برمی‌گردد. دلیل انتخاب: امن‌تر از حذف نرم است، تاریخچهٔ مالی
  را حفظ می‌کند و با الگوی ۴۰۹ فعلی اسلات سازگار است.

---

## ۱۱.۱.۲ Scheduler انقضای مهلت پرداخت و اعلان یک‌باره

**کلاس‌ها:** `AppointmentPaymentExpiryScheduler` → `AppointmentPaymentExpiryService` →
`AppointmentPaymentExpiryProcessor`، `AppointmentRepository`، `PaymentRepository`،
`PaymentService.expirePending`، `NotificationService.notifyAppointment`.

- **پیکربندی:** `hamyar.appointment.payment-expiry.enabled` (پیش‌فرض `true`)،
  `scan-interval-ms` (پیش‌فرض `30000`) و `batch-size` (پیش‌فرض `50`) از طریق
  `AppointmentPaymentExpiryProperties`. مقدار غیرمثبت interval یا batch هنگام راه‌اندازی خطا می‌دهد.
  `AppointmentPaymentExpiryScheduler` با `@ConditionalOnProperty` فقط وقتی ساخته می‌شود که `enabled`
  برابر `true` باشد (یا تعیین نشده باشد)؛ بنابراین `enabled=false` کل job را حذف می‌کند.
- **فاز ۱ — انقضا:** `AppointmentPaymentExpiryService.runOnce()` با `Clock` تزریق‌شده،
  `findDuePendingPaymentIds(now, PageRequest.of(0, batch-size))` را با ترتیب `payment_expires_at, id`
  می‌خواند. هر شناسه در فراخوانی جداگانهٔ `AppointmentPaymentExpiryProcessor.expireDue` با
  `@Transactional(REQUIRES_NEW)` پردازش می‌شود: ابتدا ردیف نوبت با `SELECT ... FOR UPDATE SKIP LOCKED`
  قفل می‌شود (پس ردیف قفل‌شده توسط پرداخت هم‌زمان در این دور رد و در دور بعد بررسی می‌شود)، سپس وضعیت و
  مهلت دوباره بررسی می‌شود و فقط اگر هنوز `PENDING_PAYMENT` و `payment_expires_at <= now` باشد با
  `Appointment.expire()` به `EXPIRED` می‌رود. ترتیب قفل نوبت‌اول با `PaymentService` سازگار است و
  deadlock ایجاد نمی‌کند.
- **فاز ۲ — اعلان:** `findExpiredPendingNotificationIds(PageRequest.of(0, batch-size))` نوبت‌های
  `EXPIRED` با `payment_expires_at IS NOT NULL` و `payment_expiry_notified_at IS NULL` را می‌خواند؛
  شامل نوبت‌های منقضی‌شده با Scheduler و منقضی‌شده با انقضای lazy. هر شناسه در تراکنش جداگانهٔ
  `notifyExpired` قفل `FOR UPDATE SKIP LOCKED` می‌گیرد، دوباره شرط‌ها را بررسی می‌کند، برای بیمار
  `notifyAppointment(patient, APPOINTMENT_PAYMENT_EXPIRED, "مهلت پرداخت نوبت تمام شد", body, appointmentId, startAt)`
  را صدا می‌زند و `payment_expiry_notified_at = now` را در همان تراکنش ذخیره می‌کند. `entityType`
  برابر `APPOINTMENT` و `entityId` شناسهٔ نوبت است؛ به پزشک اعلانی نمی‌رود و متن شامل قیمت نیست.
  اگر ساخت اعلان خطا بدهد، تراکنش همان نوبت rollback می‌شود (اعلان و marker با هم) و دور بعد دوباره
  تلاش می‌کند؛ خطای یک نوبت بقیه را متوقف نمی‌کند و لاگ فقط شناسه و نوع خطا دارد.
- **فاز ۳ — پرداخت درگاه:** `findPendingGatewayPaymentIdsForClosedAppointments` پرداخت‌های `PENDING`
  درگاه با هدف `APPOINTMENT` برای نوبت‌های `EXPIRED`/`CANCELLED` را با `batch-size` می‌خواند و برای هر
  کدام `PaymentService.expirePending` را در تراکنش خودش صدا می‌زند؛ lock پرداخت، گذار idempotent و
  خطای یک ردیف ایزوله است. callback دیررس همان مسیر کامل refund بالا را طی می‌کند.
- **ایمنی چندنمونه‌ای و idempotency:** قفل ردیف + بررسی دوبارهٔ وضعیت/مهلت/marker در هر تراکنش باعث
  می‌شود دو instance هم‌زمان هر نوبت را فقط یک‌بار منقضی کنند و دقیقاً یک اعلان بسازند؛ دورهای بعدی یا
  خالی یا بدون تغییر هستند. خطاها در سطح هر ردیف مدیریت می‌شوند و دور بعدی را متوقف نمی‌کنند. لاگ
  خلاصهٔ `info` فقط وقتی چاپ می‌شود که حداقل یک انقضا/اعلان/پرداخت انجام شده باشد.
- **داده‌های قدیمی:** migration `V41` برای ردیف‌های `EXPIRED` موجود `payment_expiry_notified_at` را
  برابر `COALESCE(updated_at, now())` می‌گذارد تا نوبت‌های منقضی‌شدهٔ قدیمی پس از ارتقا ناگهان اعلان
  نگیرند؛ سایر ستون‌های آن‌ها تغییر نمی‌کند. ایندکس جزئی
  `ix_appt_payment_expiry_notify` فقط ردیف‌های نیازمند اعلان را پوشش می‌دهد.

---

## ۱۱.۲ جابه‌جایی نوبت (`PATCH /appointments/{id}/reschedule`)

**کلاس‌ها:** `AppointmentController.reschedule` → `AppointmentService.reschedule`.

1. `findByIdForParty` → فراخوان باید بیمار یا پزشک باشد (در غیر این صورت ۴۰۴).
2. ابتدا `expireIfDue(previous, now)`: اگر نگه‌داشتن `PENDING_PAYMENT` سررسیدشده باشد به `EXPIRED` تبدیل و ذخیره می‌شود و سپس `409 BIZ-004` با پیام «مهلت پرداخت این نوبت تمام شده است» برمی‌گردد؛ نوبت `EXPIRED` هم همین خطا را می‌گیرد.
3. `requireReschedulable`: نوبت `PENDING_PAYMENT` باز رد می‌شود (`409 BIZ-004`: لغو و رزرو دوباره)؛ در غیر این صورت
   وضعیت باید `PENDING`/`CONFIRMED` **و** `startAt` در آینده باشد (`409 BIZ-004`).
4. قفل اسلات جدید با `findByIdForUpdate`؛ باید متعلق به **همان پزشک** باشد (`422 BIZ-010`).
5. نوع جلسه: مقدار درخواست، وگرنه مقدار نوبت قبلی؛ `resolveType` آن را اعتبارسنجی می‌کند.
6. `expireDueForSlot` و `expireDueForPatient` برای پنجرهٔ جدید، سپس `requireBookable` (زمان‌دار) + `existsPatientOverlap` روی پنجرهٔ جدید.
7. ردیف **قدیمی** در جای خود لغو می‌شود: `AppointmentMapper.applyCancellation(previous,
   CancelAppointmentRequest("RESCHEDULED"), actor, now)` → وضعیت `CANCELLED`، `cancelledAt`،
   `cancelledBy`، `cancellationReason = "RESCHEDULED"`.
8. `reminderService.cancelAppointmentReminders(previous)` (یادآوری‌ها لغو می‌شوند، هرگز حذف نمی‌شوند) و
   `sessionService.end(previous, CANCELLED)`.
9. یک نوبت **جدید** `CONFIRMED` با `rescheduledFromId = previous.id` ساخته می‌شود که پیوند ارزیابی و پرچم
   اشتراک‌گذاری را به ارث می‌برد (`toRescheduledAppointment`).
10. یادآوری جدید، جلسهٔ مجازی جدید اگر مجازی باشد، سپس `notifyBoth(APPOINTMENT_RESCHEDULED)`،
    `auditService.recordActor`، و پاسخ همان نوبت **جدید** در نمای فراخوان است.

هیچ کوئری «تاریخچهٔ جابه‌جایی» وجود ندارد؛ تاریخچه همان زنجیرهٔ `rescheduled_from_id` است.

---

## ۱۱.۳ لغو و تکمیل

**لغو** (`AppointmentService.cancel`): بررسی طرف بودن → وضعیت فعال و `startAt` در آینده، وگرنه `409 BIZ-004`.
برای `PENDING_PAYMENT`: اگر مهلت گذاشته باشد ابتدا `expireIfDue` آن را `EXPIRED` و ذخیره می‌کند سپس `409 BIZ-004`
با پیام «مهلت پرداخت این نوبت تمام شده است» برمی‌گردد؛ اگر مهلت باز باشد `cancelFromPendingPayment(now, actor, reason)`
آن را `CANCELLED` می‌کند و `cancelledAt`/`cancelledBy`/`cancellationReason` را ثبت می‌کند، بدون هیچ رکورد مالی
(`CancellationFinancialService` صدا زده نمی‌شود)، بدون یادآوری/جلسه و بدون اعلان `APPOINTMENT_CANCELLED`؛ فقط audit.
همین رفتار برای `cancelByAdmin` و `cancelWithEmergencyExemption` هم اعمال می‌شود. برای `PENDING`/`CONFIRMED`:
لغو در جای خود با دلیل اختیاری → ثبت مالی لغو → لغو یادآوری‌ها → پایان جلسهٔ مجازی (`CANCELLED`) → اگر آدرس
جلسهٔ اسلات خودکار ساخته شده بود (`MeetingUrlGenerator.isGenerated`)، با یک اتاق تازه جایگزین می‌شود تا بیمارِ
دوباره‌رزروکننده لینک قدیمی را نگیرد → اطلاع به هر دو طرف → audit.

**تکمیل** (`AppointmentService.complete`): جست‌وجوی فقط-پزشک (`findByIdAndDoctorUserId`) → وضعیت باید
`CONFIRMED` باشد (`409`) → `startAt` باید در گذشته باشد (`422 BIZ-010`) → وضعیت `COMPLETED` → پایان جلسهٔ
مجازی به‌صورت `COMPLETED` → بیمار یک اعلان `APPOINTMENT_COMPLETED` با دعوت به ثبت نظر می‌گیرد → audit.

```mermaid
stateDiagram-v2
    [*] --> PENDING_PAYMENT: book (مهلت پرداخت)
    PENDING_PAYMENT --> CANCELLED: cancel (بدون جریمه و بدون رکورد مالی)
    PENDING_PAYMENT --> EXPIRED: انقضای lazy در خواندن/نوشتن (مهلت تمام‌شده)
    PENDING_PAYMENT --> CONFIRMED: پرداخت موفق کیف پول یا callback درگاه + finalizeConfirmation
    [*] --> CONFIRMED: reschedule (نوبت جایگزین) / ردیف قدیمی
    [*] --> PENDING
    PENDING --> CANCELLED: cancel
    CONFIRMED --> CANCELLED: cancel / reschedule (ردیف قدیمی)
    CONFIRMED --> COMPLETED: complete (پزشک، پس از شروع)
    CANCELLED --> [*]
    COMPLETED --> [*]
    EXPIRED --> [*]: کامل/جابه‌جایی/جلسه/پرداخت مجاز نیست (409 BIZ-004)
```

نکته: `PENDING` در enum و پیش‌فرض DDL وجود دارد، اما `AppointmentService.book` پس از
`AppointmentMapper.toNewAppointmentFromSlot` وضعیت را صریحاً روی `PENDING_PAYMENT` با `paymentExpiresAt`
می‌گذارد؛ نوبت‌های قدیمی/جابه‌جایی‌شده همچنان `CONFIRMED` هستند.

---

## ۱۱.۴ ارسال یادآوری‌ها (job زمان‌بندی‌شده → ایمیل)

**کلاس‌ها:** `ReminderDispatchScheduler.dispatchDueReminders` → `ReminderRepository.findDueForNotification`
→ `NotificationService.notifyReminder` → `ReminderService.markNotificationSent`.

```mermaid
sequenceDiagram
    autonumber
    participant T as زمان‌بند Spring
    participant D as ReminderDispatchScheduler
    participant RR as ReminderRepository
    participant DB as PostgreSQL
    participant NS as NotificationService
    participant SMTP as سرور SMTP
    participant RS as ReminderService

    T->>D: هر ۶۰ ثانیه (پس از تأخیر اولیهٔ ۶۰ ثانیه)
    D->>RR: findDueForNotification(now, PageRequest(0,100))
    RR->>DB: SELECT ... WHERE status=CONFIRMED AND remind_at <= now<br/>AND notification_sent_at IS NULL (ایندکس جزئی)
    RR-->>D: حداکثر ۱۰۰ یادآوری (کاربر با @EntityGraph fetch می‌شود)
    loop هر یادآوری
        D->>NS: notifyReminder(user, id, title, remindAt)
        NS->>DB: INSERT notifications (type REMINDER_DUE)
        NS->>SMTP: ایمیل یادآوری (best effort)
        D->>RS: markNotificationSent(id)
        RS->>DB: UPDATE reminders SET notification_sent_at = now
        Note over D: هر RuntimeException گرفته و لاگ می‌شود؛<br/>ردیف برای poll بعدی ارسال‌نشده می‌ماند
    end
```

چرا «به‌قدر کافی idempotent» است: poll روی `notification_sent_at IS NULL` فیلتر می‌کند و نشانگر پس از
اعلان نوشته می‌شود. قفل توزیع‌شده وجود ندارد، پس دو نمونهٔ اپلیکیشن هر دو همان دسته را برمی‌دارند و دو بار
می‌فرستند؛ طراحی تک‌نمونه‌ای را فرض می‌کند.

`Reminder.notificationSentAt` هر بار که وقوع جابه‌جا می‌شود (ویرایش، تعویق، جابه‌جایی نوبت) پاک می‌شود، پس
یادآوری جابه‌جاشده دوباره اعلان می‌دهد.

---

## ۱۱.۵ از متن علائم تا نوبت رزروشده

سه endpoint، دو جدول و یک سرویس مشترک.

```mermaid
sequenceDiagram
    autonumber
    participant C as بیمار
    participant AC as AssessmentController
    participant AS as AssessmentService
    participant RA as RuleBasedSymptomAnalyzer
    participant DB as PostgreSQL
    participant BC as BookingProposalController
    participant BS as BookingProposalService
    participant AP as AppointmentService

    C->>AC: POST /assessments {text}
    AC->>AS: create(userId, request)
    AS->>RA: analyze(text)
    RA-->>AS: Analysis(specialtyName, emergency)
    AS->>DB: SpecialtyRepository.findByNameIgnoreCase
    AS->>DB: INSERT ai_assessments (engine RULE_BASED, is_emergency)
    AS-->>C: 201 AssessmentResponse(+emergencyMessage, disclaimer, nextStep)

    C->>AC: POST /assessments/{id}/book?sessionType=VIRTUAL
    AC->>AS: book(userId, id, sessionType)
    AS->>AS: requireOwn + رد در حالت اضطراری (422 BIZ-010)
    AS->>BS: createFromAssessment(userId, assessment, sessionType)
    BS->>DB: INSERT booking_proposals (DRAFT, specialty, assessment)
    BS->>BS: prefill: DoctorSpecifications.verified(specialty) + اولین اسلات باز آزاد
    BS-->>C: 201 BookingProposalResponse

    C->>BC: PUT /voice-assistant/appointments/{id} (اصلاح)
    C->>BC: POST /voice-assistant/appointments/{id}/confirm
    BC->>BS: confirm(userId, id, request)
    BS->>BS: requireDraft، وجود اسلات/پزشک، هنوز آزاد بودن اسلات
    BS->>AP: book(userId, BookAppointmentRequest(...))
    AP-->>BS: BookAppointmentResponse(status=PENDING_PAYMENT, paymentExpiresAt, reminderIds=[])
    BS->>DB: proposal.status = CONFIRMED، appointment_id مقدار می‌گیرد (بدون ساخت جلسه/یادآوری/اعلان)
    BS-->>C: 201 Location: /appointments/{id}
```

`prefill` بهترین تلاش است: اگر هیچ پزشک تأییدشدهٔ آن تخصص اسلات آزاد نداشته باشد، پیشنهاد فقط تخصص را
نگه می‌دارد و کلاینت آن را اصلاح می‌کند (همین دلیل است که پیشنهاد همیشه ماندگار می‌شود).

---

## ۱۱.۶ تأیید پزشک و نخستین ورود

```mermaid
sequenceDiagram
    autonumber
    participant D as پزشک
    participant AC as AuthController
    participant AS as AuthService
    participant DB as PostgreSQL
    participant A as مدیر
    participant AD as AdminController
    participant ADS as AdminService
    participant NS as NotificationService

    D->>AC: POST /auth/register/send-code + verify-code
    D->>AC: POST /auth/doctor/register
    AC->>AS: registerDoctor(...)
    AS->>DB: INSERT users (نقش DOCTOR)، user_preferences، INSERT doctors (PENDING)، addresses
    AS-->>D: 201 MessageResponse (بدون نشست)

    A->>AD: GET /admin/doctors?status=PENDING
    AD->>ADS: doctors(status, pageable)
    ADS-->>A: صف

    A->>AD: PATCH /admin/doctors/{id}/verify
    AD->>ADS: verify(adminId, doctorId)
    ADS->>DB: verification_status=VERIFIED، verified_at=now، rejection_reason=null
    ADS->>NS: notify(doctor, DOCTOR_VERIFIED)
    ADS-->>A: 200 AdminDoctorSummaryResponse

    D->>AC: POST /auth/login
    AC->>AS: login(...)
    AS->>DB: رمز درست، سپس پروفایل پزشک VERIFIED؟ بله
    AS-->>D: 200 + کوکی‌ها
```

رد متقارن است (`PATCH /admin/doctors/{id}/reject` با دلیل الزامی، اعلان `DOCTOR_REJECTED`)، و پزشک
رد‌شده تا تأیید نمی‌تواند وارد شود؛ پزشک `VERIFIED` از این endpoint قابل رد نیست (`409 BIZ-004`).

---

## ۱۱.۷ برنامهٔ روز (`GET /schedule`) و نمای امروز

`ReminderService.schedule(userId, date)`:

1. `day = date != null ? date : LocalDate.ofInstant(clock.instant(), zone)`؛ `dayStart`/`dayEnd` مرزهای
   تقویم محلی تبدیل‌شده به `Instant` هستند.
2. `ReminderRepository.findRelevantForDay(userId, dayStart, dayEnd)` — یادآوری‌های تأییدشده‌ای که
   `remindAt` آن‌ها داخل روز است، مرتب‌شده بر اساس زمان.
3. `AppointmentRepository.findAll(AppointmentSpecifications.ownedBy(userId, [PENDING, CONFIRMED,
   COMPLETED], dayStart, dayEnd), PageRequest.of(0, 100))`.
4. `ReminderMapper.toSchedule(day, occurrences, appointments)` مقدار
   `ScheduleResponse{date, reminders, appointments}` را می‌سازد.

`GET /reminders/today` همان کوئری یادآوری بدون بخش نوبت است، که با
`ReminderMapper.toOccurrence(reminder, remindAt, now)` map می‌شود و پرچم `overdue` را هم محاسبه می‌کند.

---

## ۱۱.۸ وجه مشترک همهٔ جریان‌های نوشتن

1. مالکیت/نقش **در کوئری** حل می‌شود (`findByIdAndUserId`، `findByIdForParty`، `findByIdAndDoctorUserId`،
   `findByIdAndPatientId`)، هرگز با مقایسهٔ id پس از load.
2. انتقال وضعیت پیش از تغییر بررسی می‌شود، با پیام مشخص `409 BIZ-004`.
3. قواعد زمان همیشه از `Clock` تزریق‌شده استفاده می‌کنند؛ مرزهای روز همیشه از `ZoneId` تزریق‌شده؛ هیچ
   `Instant.now()` یا `LocalDate.now()` در سرویس‌ها نیست.
4. موجودیت از طریق mapper تغییر می‌کند، صریحاً ذخیره می‌شود و داخل تراکنش به DTO برمی‌گردد (تا
   associationهای تنبل هنوز مقدار داشته باشند).
5. `AuditService.recordActor` پیش از نوشتن حساس فراخوانی می‌شود در: ثبت‌نام، بازیابی رمز، ورود، رزرو،
   جابه‌جایی، لغو، تکمیل، ایجاد نظر، ایجاد ارزیابی و هر تغییر توسط مدیر.
6. اعلان‌ها در همان تراکنش نوشته می‌شوند؛ شکست ایمیل هرگز آن را rollback نمی‌کند (به‌جز OTP).

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (جریان واقعی ورود و وب‌هوک `JaaS` همراه نمودار) و ب (جریان هدف انتخاب، `failover` و لینک جایگزین) و ج (شکاف) اضافه شد.
- تأکید شد که انتقال شفاف رسانهٔ زنده پشتیبانی نمی‌شود و بازیابی ارائه‌دهنده جلسهٔ فعال را خودکار تغییر نمی‌دهد.
- **به‌روزرسانی Phase 2:** جریان دستی ثبت، اعتبارسنجی، قفل نوبت سپس نشست، first-write-wins، ذخیرهٔ لینک و انقضا، بازیابی مشترک برای دو طرف و رد در/پس از `appointment.endAt` مستند شد؛ `failover`/انتخاب خودکار همچنان پیاده‌سازی نشده است.
