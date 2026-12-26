# ۱۷. معماری چند‌ارائه‌دهندهٔ ویدیویی (Multi-Provider Video Architecture)

> **راهنمای جهت‌دهی:** همهٔ توضیحات این سند فارسی است و اصطلاحات فنی، نام کلاس‌ها، مسیر `endpoint`ها، نام فیلدها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند. نمودارهای `Mermaid` و `ASCII` ذاتاً چپ‌به‌راست‌اند و متن فارسی پیرامون آن‌ها آمده است.

> **یادداشت منبع PRD:** فایل `PRD` در `backend/docs/PRD.md` قرار دارد. بخش «هدف» این سند بر پایهٔ الزامات آن است: لایهٔ انتزاع ارائه‌دهنده، ترتیب اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK`، فیلدهای پیشنهادی داده، پشتهٔ چهارکانتینری `Jitsi`، جدول رفتار `failover`، الزامات امنیتی و رویدادهای لاگ.

---

## الف) وضعیت فعلی (As-Is) — بر پایهٔ بازبینی کد

### ۱. ارائه‌دهندهٔ واحد

در کد فعلی **یکپارچه‌سازی اصلی ویدیو `JaaS` (Jitsi as a Service) است** و هیچ لایهٔ انتزاع یا انتخاب ارائه‌دهنده وجود ندارد. Phase 2 یک **جریان دستی جداگانهٔ لینک جایگزین مشترک Google Meet** اضافه کرده است که آداپتور ارائه‌دهنده، انتخاب خودکار یا `failover` نیست:

- `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` (Javadoc و متد `session`): «JaaS is the only meeting provider» (این جمله برای جریان جلسهٔ `JaaS` بدون تغییر باقی مانده است).
- `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java`: پیکربندی `JaaS` با پیشوند `hamyar.jaas` و فیلد `enabled`؛ در Phase 2، `FallbackLinkProperties`/`FallbackLinkConfig` پیکربندی مستقل `hamyar.fallback-link.expiration-margin` را اضافه کرده‌اند.
- `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java`: `GET /appointments/{id}/session` و `PUT /appointments/{id}/session/link`؛ با `JaaS` غیرفعال، `GET /session` پاسخ `200` با دادهٔ ذخیره‌شده و `joinUrl=null`/`meeting=null` می‌دهد و `PUT /session/link` لینک را ذخیره می‌کند؛ با `JaaS` فعال، `GET` دادهٔ ورود و `PUT` پاسخ `422 BIZ-010` می‌دهد.
- `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/FallbackLinkController.java` و `video/service/FallbackLinkService.java`/`GoogleMeetUrlValidator.java`: مسیرهای Phase 2 `GET`/`PUT /appointments/{id}/session/fallback-link` برای ثبت دستی Google Meet توسط پزشک، ذخیرهٔ ماندگار، انقضا و بازیابی مشترک برای پزشک و بیمار؛ مستقل از `JaaS` و بدون Google Calendar/Google Meet API.
- هیچ اینترفیس مشترکی با متدهای `createRoom`، `join`، `getStatus` و `healthCheck` وجود ندارد. کلاس‌های `JaaS` در `video/` شامل `JaasRoomService`، `JaasTokenIssuer`، `JaasSignatureVerifier`، `JaasWebhook*`، `JaasAttendanceService` و `JaasParticipantConnectionService` هستند؛ کلاس‌های لینک جایگزین مسیر دستی جداگانه‌اند و پشت پورت ارائه‌دهنده نیستند.

### ۲. انتخاب ارائه‌دهنده و `failover`

- انتخاب ارائه‌دهنده **در کد فعلی وجود ندارد**. نه `ProviderSelectionService` هست، نه `enum` برای `Provider` یا `ProviderStatus`، نه منطق `failover`، نه مسیر بازگشت (`reconnect`) و نه شمارندهٔ `failover_count`.
- زیرساخت `Self-hosted Jitsi` در `infra/jitsi/docker-compose.yaml` و `infra/jitsi/README.md` آماده شده اما **از سمت بک‌اند به آن اتصالی وجود ندارد**؛ در `application.properties` هیچ متغیر `HAMYAR_JITSI_*` تعریف نشده و سرویسی برای صدور توکن `HS256` یا تماس با آن نوشته نشده است.
- **جریان دستی لینک جایگزین مشترک (`FALLBACK_LINK`) وجود دارد، اما آداپتور ارائه‌دهنده یا انتخاب خودکار نیست.** `FallbackLinkController` در `appointment/api` با `FallbackLinkService` و `GoogleMeetUrlValidator` در `video/service` کار می‌کند. پزشک همان نوبت نشانی Google Meet را با `PUT` ثبت می‌کند (فقط `ROLE_DOCTOR` و مالکیت پزشک؛ فقط نوبت‌های `PENDING`/`CONFIRMED` و پیش از `appointment.endAt`)؛ `GET` برای پزشک یا بیمار همان نوبت (`findByIdForParty`) تا انقضا در دسترس است. لینک با `appointment.endAt + hamyar.fallback-link.expiration-margin` (پیش‌فرض ۱۰ دقیقه) منقضی می‌شود؛ first-write-wins است (همان URL idempotent، URL متفاوت معتبر `409 BIZ-004`)؛ قفل نوبت سپس نشست و `@DynamicUpdate` دارد. متد `SessionService.updateLink` با `JaaS` فعال عمداً `422 BIZ-010` برمی‌گرداند و با `JaaS` غیرفعال لینک را ذخیره می‌کند؛ این رفتار `JaaS` بدون تغییر مانده است. هیچ اتصال Google Calendar/Google Meet API، تولید خودکار لینک، `ProviderSelectionService` یا `failover` خودکار وجود ندارد.

### ۳. مدل دادهٔ جلسهٔ مجازی

- `VirtualSession` (`backend/src/main/java/ir/ArkByte/hamyar/appointment/domain/VirtualSession.java`) فیلدهای `id`، `appointment` (یک‌به‌یک با `appointment_id` یکتا)، `startedAt`، `endedAt`، `recordingUrl` (همیشه `null`)، `status`، `createdAt` و `updatedAt` را دارد؛ در Phase 2 دو فیلد nullable `fallbackLinkUrl` (`fallback_link_url VARCHAR(500)`) و `fallbackLinkExpiresAt` (`fallback_link_expires_at TIMESTAMPTZ`) و `@DynamicUpdate` نیز اضافه شده‌اند و `VirtualSessionRepository.findByAppointmentIdForUpdate` قفل نشست را فراهم می‌کند. مهاجرت `V45__virtual_session_fallback_link.sql` فقط این دو ستون و محدودیت‌های `CHECK` جفت‌بودن NULL و شکل نشانی را دارد؛ در Git ردیابی‌نشده، commit‌نشده و روی پایگاه‌دادهٔ عملیاتی/تولید اعمال‌نشده است و اجرای آن در محیط جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1` شواهد تاریخی است. فایل `V43__jaas_doctor_call_start.sql` خارج از محدودهٔ Phase 1 و بخشی از خط پایهٔ `main` نیست و اعمال نشده است.
- اتاق جلسه روی جدول دیگری است: `availability_slots.meeting_url` (ساخته‌شده با `MeetingUrlGenerator` به شکل `hamyar-<32 hex>` و آدرس `https://<domain>/<appId>/<room>`).
- فیلدهای پیشنهادی PRD یعنی `provider`، `room_name`، `meeting_url` (روی خود جلسه)، `provider_status`، `fallback_reason`، `failover_count` **در کد فعلی وجود ندارند**. `started_at` و `ended_at` وجود دارند.
- دو جدول وابسته به `JaaS` وجود دارد: `jaas_webhook_events` (مهاجرت‌های `V19`…`V21`) و `jaas_participant_connections` (`V22`، `V23`).

### ۴. یکپارچه‌سازی `JaaS` فعلی

- **اتاق:** `MeetingUrlGenerator.generate/newRoom/url/roomOf` (`backend/src/main/java/ir/ArkByte/hamyar/doctor/service/MeetingUrlGenerator.java`) و `JaasRoomService.roomFor` (`.../video/service/JaasRoomService.java`). بک‌اند **تماس خلق اتاق با `JaaS` نمی‌زند**؛ اتاق با نام تولیدشده در اولین ورود ساخته می‌شود و در `availability_slots.meeting_url` ذخیره می‌شود.
- **توکن:** `JaasTokenIssuer.issue` (`.../video/service/JaasTokenIssuer.java`) توکن `RS256` با هدر `kid`، `iss=chat`، `aud=jitsi`، `sub=<AppId>`، `room`، `context.user` (شناسهٔ کاربر، نام، `moderator="true"` فقط برای پزشک) و `features` خاموش می‌سازد. عمر از `jwtTtlSeconds` (پیش‌فرض ۳۶۰۰) گرفته می‌شود و حداکثر تا ۱۰ دقیقه پس از پایان نوبت محدود است (`POST_END_SLACK_SECONDS=600`).
- **وب‌هوک:** `POST /webhooks/jaas` در `JaasWebhookController`؛ بدنهٔ خام حداکثر ۱۰۰KB، بررسی امضای `X-Jaas-Signature` با `JaasSignatureVerifier` (`HMAC-SHA256` روی `t + "." + rawBody`، فقط طرح `v1`، تلورانس ۳۰۰ ثانیه، مقایسهٔ زمان‌ثابت). ذخیره در `jaas_webhook_events` با یکتایی `idempotency_key` (تکرارپذیری اتمیک در `JaasWebhookIntakeService.store`).
- **پردازش:** `JaasWebhookClaimService` (قفل با `claim_token` و اجارهٔ ۳۰۰ ثانیه، حداکثر ۵ تلاش، `back-off` نمایی)، `JaasWebhookEventProcessor` (تراکنش `REQUIRES_NEW` با `FOR UPDATE`)، `JaasWebhookProcessingScheduler` (نظرسنجی هر ۳۰ ثانیه، دستهٔ ۵۰، مرتب‌سازی با `event_ts`). پردازش رویدادهای خارج از ترتیب را تحمل می‌کند: `JaasParticipantConnectionService` پیوستن/خروج را بر اساس زمان رویداد ادغام می‌کند.
- **حضور:** `JaasAttendanceService` و `AttendanceReportService` با `GET /appointments/{id}/attendance-report`.

### ۵. امنیت و مشاهده‌پذیری فعلی

- احراز هویت با `JWT` دسترسی (`HS256`) و کوکی `HttpOnly`؛ مالکیت با `AppointmentRepository.findByIdForParty`؛ پنجرهٔ ۱۵ دقیقه‌ای پیش و پایان نوبت در `SessionService.session`؛ پاسخ‌ها با `Cache-Control: no-store` (`SessionController.forbidCaching`).
- لینک جایگزین مشترک Phase 2: `GET` با `findByIdForParty` فقط برای پزشک یا بیمار همان نوبت؛ `PUT` فقط `ROLE_DOCTOR` با `@PreAuthorize("hasRole('DOCTOR')")` و مالکیت پزشک (`findByIdAndDoctorUserIdForUpdate`)؛ `PUT` بیمار `403 AUTH-011`؛ پاسخ‌ها `Cache-Control: no-store` و `Pragma: no-cache`؛ `GoogleMeetUrlValidator` فقط `https://meet.google.com/xxx-xxxx-xxx` (حداکثر ۵۰۰ کاراکتر) را می‌پذیرد و نشانی ارسالی را در خطا یا لاگ بازتاب نمی‌دهد؛ `no-store` و کنترل مجوز بک‌اند مستقل از کنترل نقش فرانت‌اند هستند.
- کلیدهای `JAAS_PRIVATE_KEY`، `JAAS_API_KEY_ID` و `JAAS_WEBHOOK_SECRET` فقط از محیط خوانده می‌شوند و در `SessionMeetingResponse` فقط `domain`، `appId`، `room`، `token` و `expiresAt` به کلاینت می‌رود. فیلد `API` برای اتاق `meeting.room` است و `roomName` در `API` وجود ندارد.
- لاگ‌ها با `SLF4J` هستند (مثلاً «jaas webhook accepted: type=…»، «jaas webhook duplicate ignored»). **هیچ رویداد ساختاریافته برای انتخاب ارائه‌دهنده، `failover` یا `reconnect` وجود ندارد** و `Actuator`/متریک هم نصب نیست.

---

## ب) وضعیت هدف (To-Be) — بر اساس PRD

### ۱. لایهٔ انتزاع ارائه‌دهنده (`Provider Abstraction Layer`)

یک پورت مشترک در ماژول `video` تعریف می‌شود (پیشنهاد نام: `VideoProvider`):

| متد | ورودی | خروجی | وظیفه |
|---|---|---|---|
| `createRoom` | `Appointment` / `VirtualSession` | `RoomHandle(roomName, meetingUrl)` | ساخت یا تضمین اتاق؛ باید idempotent باشد |
| `join` | `VirtualSession`، `User` (نقش در نوبت) | `JoinCredentials(url, token?, expiresAt?, provider)` | صدور دادهٔ ورود مخصوص همان ارائه‌دهنده |
| `getStatus` | — | `ProviderStatus` (`AVAILABLE`، `DEGRADED`، `UNAVAILABLE`، `UNKNOWN`) | وضعیت سلامت/آمادگی ارائه‌دهنده |
| `healthCheck` | — | `ProviderStatus` یا نتیجهٔ سلامت با جزئیات | بررسی فعال یا کش‌شدهٔ سلامت |

پیاده‌سازی‌های هدف:

- `SelfHostedJitsiProvider` (`SELF_HOSTED_JITSI`): توکن `HS256` با راز مشترک `Jitsi` (`JWT_APP_ID` / `JWT_APP_SECRET` / `iss` / `aud` مطابق `infra/jitsi/.env.example`).
- `JaasProvider` (`JAAS`): همان `JaasTokenIssuer` و `JaasRoomService` فعلی، پشت پورت.
- `FallbackLinkProvider` (`FALLBACK_LINK`): آداپتور **آینده** برای انتخاب خودکار و لینک ثابت و مشترک با انقضا. این آداپتور با جریان دستی فعلی Phase 2 (`FallbackLinkController`/`FallbackLinkService`) یکی نیست و آن را جایگزین نمی‌کند.

### ۲. سرویس انتخاب ارائه‌دهنده (`Provider Selection Service`)

ترتیب اولویت اجباری است:

```
SELF_HOSTED_JITSI  >  JAAS  >  FALLBACK_LINK
```

قواعد الزامی:

1. انتخاب **فقط در بک‌اند** انجام می‌شود؛ فرانت‌اند هرگز ارائه‌دهنده انتخاب نمی‌کند و هرگز `fallback` نمی‌کند. قرارداد API فقط نتیجهٔ انتخاب (`provider`، `meeting`/`joinUrl`) را برمی‌گرداند.
2. انتخاب باید **هم‌زمانی‌امن (concurrency-safe)** و در حد امکان **idempotent** باشد: قفل روی ردیف `virtual_sessions` یا `appointments` (مثل الگوی `findByIdForUpdate` موجود در `VirtualSessionRepository`)، تصمیم ذخیره‌شده روی جلسه، و در صورت تکرار درخواست همان `provider` و `room_name` برگردد.
3. نتیجهٔ انتخاب روی `VirtualSession` ثبت می‌شود تا درخواست‌های بعدی و وب‌هوک‌ها همان تصمیم را ببینند.
4. انتخاب در هر ورود/درخواست جلسه تنها وقتی دوباره ارزیابی می‌شود که جلسه هنوز یک ارائه‌دهندهٔ فعال انتخاب‌شده نداشته باشد یا درخواست `reconnect` صریح باشد. **بازیابی یک ارائه‌دهندهٔ بالاتر، جلسهٔ فعال را به‌صورت خودکار جابه‌جا نمی‌کند.**

### ۳. فیلدهای هدف روی `VirtualSession`

| فیلد PRD | وضعیت فعلی | نوع پیشنهادی |
|---|---|---|
| `provider` | ندارد (در کد فعلی وجود ندارد) | `enum Provider` با مقادیر `SELF_HOSTED_JITSI`، `JAAS`، `FALLBACK_LINK` |
| `room_name` | ندارد (فقط در `availability_slots.meeting_url` نام اتاق هست) | `VARCHAR(300)` |
| `meeting_url` | ندارد (روی اسلات است) | `VARCHAR(500)` |
| `provider_status` | ندارد | `enum ProviderStatus` با مقادیر `AVAILABLE`، `DEGRADED`، `UNAVAILABLE`، `UNKNOWN` |
| `fallback_reason` | ندارد | `VARCHAR(100)` |
| `failover_count` | ندارد | `INTEGER NOT NULL DEFAULT 0` |
| `started_at` | **وجود دارد** | دست‌نخورده |
| `ended_at` | **وجود دارد** | دست‌نخورده |

مهاجرت پیشنهادی: `V46__multi_provider_video.sql` (فقط پیشنهاد است و ساخته یا اجرا نشده است) که ستون‌های بالا و محدودیت‌های `CHECK` برای `provider` و `provider_status` را اضافه می‌کند. مقدار ستون‌های موجود برای ردیف‌های قدیمی باید صریحاً با `JAAS` یا `NULL` پر شود؛ مهاجرت باید روی دادهٔ موجود بدون خطا اجرا شود. `V45` اکنون به مهاجرت لینک جایگزین مشترک اختصاص دارد، بنابراین شمارهٔ بررسی‌شدهٔ بعدی برای این پیشنهاد `V46` است.

### ۴. `Self-hosted Jitsi` هدف

- پشتهٔ چهارکانتینری از قبل در `infra/jitsi/docker-compose.yaml` آماده است: `jitsi-web` (`web`)، `jitsi-prosody` (`prosody`)، `jitsi-jicofo` (`jicofo`)، `jitsi-jvb` (`jvb`) با برچسب‌های `service` مطابق آن.
- **تنها کانتینتری که به شبکهٔ عمومی نیاز دارد `jvb` است** با `UDP 10000` برای رسانه؛ `web` روی `127.0.0.1:8000/8443` پشت پروکسی لبه است و `jicofo` (`8888`) و `jvb` (`8080`) فقط روی `loopback` هستند.
- `docker-compose` با پروژهٔ جدا (`name: hamyar-jitsi`)، فایل جدا و شبکهٔ جدا از `compose.yaml` ریشه (`name: hamyar-hibernate`) اجرا می‌شود. استقرار production باید جداگانه و با پیکربندی مستقل (`PUBLIC_URL`، دامنه، گواهی، متغیرهای محیطی) انجام شود.
- احراز هویت `JWT` (`ENABLE_AUTH=1`، `AUTH_TYPE=jwt`، `JWT_ALLOW_EMPTY=0`) است؛ راز مشترک فقط در محیط بک‌اند و پشتهٔ `Jitsi` نگه داشته می‌شود.
- سمت بک‌اند باید ارائه‌دهندهٔ `SELF_HOSTED_JITSI`، تنظیمات آن و بررسی سلامت را پیاده کند؛ در کد فعلی این بخش **پیاده‌سازی نشده است**.

### ۵. سلامت، `failover` و بازگشت

بررسی سلامت هدف:

- `Self-hosted Jitsi`: سلامت `web` (پاسخ `/` یا `/config.js`)، `prosody`، `jicofo` و `jvb` (ثبت بریج/پاسخ سلامت).
- `JaaS`: اتصال‌پذیری، خطاهای احراز هویت (توکن/کلید) و خطاهای ساخت اتاق یا وب‌هوک.
- وضعیت‌ها: `AVAILABLE`، `DEGRADED`، `UNAVAILABLE`، `UNKNOWN`؛ نتیجهٔ بررسی با TTL کوتاه کش می‌شود تا هر درخواست منتظر بررسی شبکه نماند.

جدول رفتار `failover` (PRD):

| وضعیت `SELF_HOSTED_JITSI` | وضعیت `JAAS` | ارائه‌دهندهٔ انتخابی | `fallback_reason` (پیشنهاد) |
|---|---|---|---|
| `AVAILABLE` | هر وضعیت | `SELF_HOSTED_JITSI` | `null` |
| `DEGRADED` یا `UNAVAILABLE` | `AVAILABLE` یا `DEGRADED` | `JAAS` | `SELF_HOSTED_UNHEALTHY` |
| `DEGRADED` یا `UNAVAILABLE` | `UNAVAILABLE` یا غیرفعال | `FALLBACK_LINK` | `NO_HEALTHY_PROVIDER` |
| هر وضعیت (`UNKNOWN` هم شامل) | `UNAVAILABLE` و `JaaS` غیرفعال | `FALLBACK_LINK` | `NO_HEALTHY_PROVIDER` |

قواعد صریح:

- **انتقال شفاف جریان رسانهٔ زنده بین ارائه‌دهنده‌ها پشتیبانی نمی‌شود.** در صورت `failover` هر دو شرکت‌کننده باید جلسه را ترک کنند و با دادهٔ ورود جدید دوباره وارد شوند.
- **بازیابی ارائه‌دهندهٔ بالاتر جلسهٔ فعال را به‌صورت خودکار جابه‌جا نمی‌کند**؛ تعویض فقط برای جلسهٔ بعدی یا درخواست صریح `reconnect` پس از خروج انجام می‌شود.
- جلسه‌ای که با `FALLBACK_LINK` شروع شده تا پایان همان جلسه روی لینک جایگزین می‌ماند مگر کاربر صریحاً `reconnect` کند.

### ۶. لینک جایگزین مشترک (`Shared Fallback Link`)

**وضعیت فعلی (Phase 2 — جریان دستی پیاده‌سازی‌شده):**

- هر دو طرف نوبت **همان یک `URL`** را از `GET /appointments/{id}/session/fallback-link` دریافت می‌کنند (`FallbackLinkResponse{appointmentId, url, expiresAt}`).
- پزشک همان نوبت نشانی Google Meet را **دستی** با `PUT` ثبت می‌کند؛ تولید خودکار لینک و Google Calendar/Meet API وجود ندارد.
- لینک در `appointment.endAt + hamyar.fallback-link.expiration-margin` (پیش‌فرض ۱۰ دقیقه) منقضی می‌شود؛ بازیابی تا انقضا، از جمله پس از پایان نوبت، ادامه دارد و پس از انقضا `422 BIZ-010` برمی‌گردد.
- ثبت یا جایگزینی فقط پیش از `appointment.endAt` و برای نوبت‌های `PENDING`/`CONFIRMED` مجاز است؛ در یا پس از `endAt` یا نوبت حضوری `422 BIZ-010` است.
- پیش از پاسخ، **مجوز دسترسی** بررسی می‌شود: `GET` برای پزشک یا بیمار همان نوبت (`findByIdForParty`) و `PUT` فقط برای پزشک مالک؛ وضعیت نامجاز `409 BIZ-004`، نبود نوبت/نشست/لینک/مالکیت `404 RES-001` و نبود توکن `401 AUTH-002` است.
- first-write-wins: لینک معتبر با همان URL idempotent است، URL معتبر متفاوت `409 BIZ-004` می‌گیرد و لینک منقضی فقط پیش از `endAt` جایگزین می‌شود؛ نوشتن ابتدا نوبت و سپس نشست را قفل می‌کند و `@DynamicUpdate` ستون‌های نامرتبط را حفظ می‌کند.

**الزامات آیندهٔ آداپتور/انتخاب خودکار (پیاده‌سازی‌شده نیست):**

- اتصال `FALLBACK_LINK` به `ProviderSelectionService` و آداپتور `FallbackLinkProvider` بدون شکستن مسیر دستی فعلی.
- ثبت فرادادهٔ ارائه‌دهنده (`provider`، `provider_status`، `fallback_reason`، `meeting_url`) در مهاجرت پیشنهادی آیندهٔ `V46` و لاگ‌های ساختاریافتهٔ انتخاب/`failover` بدون دادهٔ حساس.

### ۷. امنیت و مشاهده‌پذیری هدف

- رازهای امضای `JWT` (چه راز `JaaS` چه `HS256` سلف‌هاست) **فقط سمت سرور** می‌مانند. فرانت‌اند هرگز راز ارائه‌دهنده، کلید امضا یا اعتبارنامهٔ زیرساخت داخلی را دریافت نمی‌کند.
- اعتبارسنجی امضای وب‌هوک برای هر ارائه‌دهنده‌ای که وب‌هوک می‌فرستد الزامی است (برای `JaaS` همان `HMAC-SHA256` موجود؛ برای `Jitsi` سلف‌هاست در صورت استفاده از وب‌هوک باید سازوکار امضای مستند و تأییدشده داشته باشد).
- فقط پزشک و بیمار تعیین‌شدهٔ همان نوبت اجازهٔ ورود دارند؛ نقش از رکورد نوبت گرفته می‌شود، نه از درخواست.
- رویدادهای لاگ الزامی: انتخاب ارائه‌دهنده، ساخت اتاق، ورود/خروج، پردازش وب‌هوک، شروع و پایان `failover`، `reconnect`. لاگ‌ها باید شناسهٔ `session`/`appointment` را داشته باشند و **نباید `JWT`، توکن، راز یا بدنهٔ خام حاوی دادهٔ شخصی را افشا کنند**.

### ۸. قراردادهای API هدف

- `GET /appointments/{id}/session` (فعلی) حفظ می‌شود و می‌تواند فیلدهای افزایشی مثل `provider` و `providerStatus` را در پاسخ بیفزاید بدون شکستن قرارداد. `GET`/`PUT /appointments/{id}/session/fallback-link` (جریان دستی Phase 2) نیز مسیرهای فعلی و پایدارند.
- قابلیت‌های PRD که در کد فعلی نیستند: وضعیت ارائه‌دهنده (`provider status`)، پایان صریح جلسه (`end session`)، اتصال مجدد (`reconnect`) و رویداد `failover`.
- **هیچ تغییر شکستنی** در مسیرها، متدها، `DTO`ها یا کدهای خطای فعلی مجاز نیست؛ قابلیت‌های جدید به‌صورت فیلد اختیاری یا `endpoint` جدید اضافه می‌شوند.

---

## ج) شکاف و اقدامات لازم (Gap & Required Actions)

| # | شکاف | اقدام لازم |
|---|---|---|
| ۱ | نبود پورت مشترک ارائه‌دهنده | تعریف `VideoProvider` با متدهای `createRoom`/`join`/`getStatus`/`healthCheck` و پیاده‌سازی سه آداپتور |
| ۲ | انتخاب متمرکز و `failover` وجود ندارد | ساخت `ProviderSelectionService` با اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK`، قفل ردیف و ثبت تصمیم؛ ممنوعیت انتخاب در فرانت‌اند |
| ۳ | نبود فیلدهای فرادادهٔ ارائه‌دهنده روی `VirtualSession` | مهاجرت پیشنهادی آیندهٔ `V46__multi_provider_video.sql` (ساخته‌نشده) برای `provider`، `room_name`، `meeting_url`، `provider_status`، `fallback_reason`، `failover_count` + `enum`های `Provider` و `ProviderStatus`؛ `V45` فقط لینک جایگزین مشترک است |
| ۴ | نبود اتصال بک‌اند به `Jitsi` سلف‌هاست | افزودن پیکربندی `HAMYAR_JITSI_*`، آداپتور صدور توکن `HS256` و `healthCheck` برای چهار سرویس |
| ۵ | جریان دستی لینک جایگزین مشترک موجود است، اما آداپتور/انتخاب خودکار `FALLBACK_LINK` وجود ندارد | افزودن آداپتور آیندهٔ `FallbackLinkProvider` و اتصال آن به `ProviderSelectionService` بدون شکستن جریان دستی فعلی و قرارداد آن |
| ۶ | نبود لاگ رویدادی و متریک | افزودن لاگ‌های ساختاریافته بدون دادهٔ حساس برای انتخاب، ورود/خروج، وب‌هوک، `failover` و `reconnect` |
| ۷ | نبود `endpoint`های وضعیت/بازگشت/پایان صریح | افزودن `endpoint`های افزایشی و حفظ کامل قراردادهای فعلی |
| ۸ | وابستگی مستقیم `appointment` به کلاس‌های `JaaS` | وابسته کردن `SessionService` فقط به پورت و `ProviderSelectionService` |

**گام بعدی پیشنهادی:** Phase 1 (`JaaS`) و Phase 2 (جریان دستی لینک جایگزین مشترک) پیاده‌سازی شده‌اند. Phase 2 پس از `Stage 2.5.4` (بازبینی فقط‌خواندنی) و با تأیید مالک، رسمیاً با وضعیت `VERIFIED_WITH_LIMITATIONS` بسته شد؛ محدودیت‌های غیرمسدودکننده و کارهای بعدی جداگانه پیگیری می‌شوند و Phase 2 را باز نمی‌کنند. Phase 3 (`Self-hosted Jitsi`) و Phase 4 (لایهٔ انتزاع `Provider`، مهاجرت پیشنهادی `V46`، `ProviderSelectionService`، سلامت و `failover` خودکار) شروع نشده‌اند. شماره‌گذاری فازها مطابق `backend/docs/PRD.md` است.

---

## تغییرات نسبت به نسخه قبلی

- این سند جدید است و پیش‌تر وجود نداشت.
- خلاصهٔ متمرکز وضعیت فعلی ویدیو (فقط `JaaS`، بدون انتخاب ارائه‌دهنده، بدون لینک جایگزین، بدون اتصال بک‌اند به `Jitsi` سلف‌هاست) از روی کد بازبینی‌شده ثبت شد.
- معماری هدف چند‌ارائه‌دهنده، جدول `failover`، فیلدهای داده، الزامات امنیتی/مشاهده‌پذیری و شکاف‌ها مستند شد.
- در نسخهٔ پیشین نبود فایل PRD در `workspace` ثبت شده بود؛ فایل `PRD` اکنون در `backend/docs/PRD.md` موجود است.
- **به‌روزرسانی Phase 1:** قرارداد `GET /session` و `PUT /session/link` با `JaaS` فعال/غیرفعال، فیلد `meeting.room`، و خارج بودن `V43` از خط پایهٔ `main` مستند شد.
- **به‌روزرسانی Phase 2:** جریان دستی لینک جایگزین مشترک Google Meet، کلاس‌ها و مسیرهای `GET`/`PUT /appointments/{id}/session/fallback-link`، احراز هویت/مالکیت، قواعد ثبت/جایگزینی/انقضا، قفل نوبت سپس نشست، `@DynamicUpdate` و ستون‌های `V45` مستند شد؛ `V45` فقط مهاجرت لینک جایگزین است و `V46` فقط پیشنهاد آیندهٔ فرادادهٔ ارائه‌دهنده (ساخته‌نشده) است. تصریح شد که این جریان آداپتور ارائه‌دهنده، انتخاب خودکار یا `failover` نیست.
- **به‌روزرسانی Stage 2.6.2:** وضعیت Phase 2 به بسته‌شدن رسمی با `VERIFIED_WITH_LIMITATIONS` پس از `Stage 2.5.4` و تأیید مالک اصلاح شد؛ محدودیت‌های غیرمسدودکننده و کارهای بعدی جداگانه حفظ شدند و Phase 3 و Phase 4 همچنان شروع‌نشده‌اند.
