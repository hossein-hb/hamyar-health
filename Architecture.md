# معماری سامانهٔ ویدیویی چندارائه‌دهنده‌ای همیار سلامت (Hamyar Health)

> **راهنمای جهت‌دهی:** همهٔ توضیحات این سند فارسی و راست‌به‌چپ است و اصطلاحات فنی، مسیر فایل‌ها، نام کلاس‌ها، `endpoint`ها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند. نمودارهای `Mermaid` ذاتاً چپ‌به‌راست‌اند و توضیح فارسی هر نمودار پیش و پس از آن آمده است. این سند یک نمای کلی و کوتاه است؛ طراحی کامل هدف، جدول `failover`، فیلدهای داده و شکاف‌ها در [`backend/docs/backend-architecture/17-video-provider-architecture.md`](backend/docs/backend-architecture/17-video-provider-architecture.md) آمده است.

> **وضعیت سند:** بخش «هدف» بر پایهٔ الزامات `PRD` نوشته شده است. فایل `PRD` در `backend/docs/PRD.md` قرار دارد. هر ادعای بخش «وضعیت فعلی» از بازبینی مستقیم کد مخزن گرفته شده است.

---

## ۱. خلاصهٔ کلی

سامانهٔ هدف، تماس ویدیویی نوبت‌های `VIRTUAL` را با **سه ارائه‌دهنده** و به‌صورت **متمرکز در بک‌اند** انتخاب می‌کند:

| اولویت | نام فنی ارائه‌دهنده | نقش | وضعیت در کد فعلی |
|---|---|---|---|
| ۱ | `SELF_HOSTED_JITSI` | `Jitsi Meet` نصب‌شده روی زیرساخت خودی با پشتهٔ چهارکانتینری | **پیاده‌سازی نشده**؛ فقط زیرساخت `infra/jitsi` آماده است |
| ۲ | `JAAS` | `Jitsi as a Service` با توکن `RS256` | **موجود**؛ تنها ارائه‌دهندهٔ فعلی |
| ۳ | `FALLBACK_LINK` | لینک جایگزین مشترک برای هر دو طرف نوبت | **پیاده‌سازی نشده** |

قواعد کلیدی معماری هدف:

- انتخاب ارائه‌دهنده فقط در بک‌اند و با ترتیب `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` انجام می‌شود؛ فرانت‌اند هرگز ارائه‌دهنده انتخاب نمی‌کند.
- انتخاب باید هم‌زمانی‌امن (concurrency-safe) و در حد امکان `idempotent` باشد و نتیجهٔ آن روی جلسه ذخیره شود.
- سلامت ارائه‌دهنده‌ها پایش می‌شود و در صورت خرابی، `failover` با **بازگشت کنترل‌شده** (`reconnect`) انجام می‌شود.
- **انتقال شفاف جریان رسانهٔ زنده بین ارائه‌دهنده‌ها وجود ندارد**؛ در `failover` هر دو طرف باید جلسه را ترک کنند و با دادهٔ ورود جدید دوباره وارد شوند.
- **بازگشت خودکار به ارائه‌دهندهٔ بالاتر** پس از بازیابی آن وجود ندارد؛ تعویض فقط برای جلسهٔ بعدی یا با درخواست صریح `reconnect` انجام می‌شود.
- قراردادهای `API` فعلی نباید تغییر شکستنی داشته باشند.

---

## ۲. وضعیت فعلی (As-Is)

در کد فعلی **تنها ارائه‌دهندهٔ ویدیو `JAAS` است** و هیچ لایهٔ انتزاع ارائه‌دهنده، سرویس انتخاب، پایش سلامت، `failover` یا لینک جایگزین وجود ندارد.

| مؤلفه | مسیر در مخزن | نقش فعلی |
|---|---|---|
| کنترلر جلسه | `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java` | `GET /appointments/{id}/session`، `PUT /appointments/{id}/session/link` و `GET /appointments/{id}/attendance-report` |
| سرویس جلسه | `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` | پنجرهٔ ۱۵ دقیقه‌ای ورود، صدور دادهٔ ورود `JaaS`، تغییر وضعیت جلسه؛ در `Javadoc` صریحاً «JaaS is the only meeting provider» |
| پیکربندی ویدیو | `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java` و `backend/src/main/resources/application.properties` | فقط پیشوند `hamyar.jaas.*`؛ هیچ پیکربندی `HAMYAR_JITSI_*` یا `Provider` دیگری وجود ندارد |
| صدور توکن | `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasTokenIssuer.java` | توکن `RS256` با `iss=chat`، `aud=jitsi`، `sub=<AppId>`، `room` و `context.user`؛ فقط پزشک `moderator="true"` دارد |
| مدیریت اتاق | `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasRoomService.java` و `backend/src/main/java/ir/ArkByte/hamyar/doctor/service/MeetingUrlGenerator.java` | اتاق `hamyar-<32 hex>` روی `availability_slots.meeting_url`؛ بک‌اند تماس خلق اتاق با `JaaS` نمی‌زند |
| وب‌هوک | `backend/src/main/java/ir/ArkByte/hamyar/video/api/JaasWebhookController.java` | `POST /webhooks/jaas`؛ بدنهٔ خام حداکثر ۱۰۰KB، بررسی امضای `X-Jaas-Signature` پیش از تجزیه |
| امضا و پردازش رویداد | `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasSignatureVerifier.java`، `JaasWebhookIntakeService.java`، `JaasWebhookClaimService.java`، `JaasWebhookEventProcessor.java`، `JaasWebhookProcessingScheduler.java` | `HMAC-SHA256`، تلورانس ۳۰۰ ثانیه، ذخیرهٔ `idempotent` رویداد، پردازش دسته‌ای با قفل و تلاش محدود |
| حضور و گزارش | `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasAttendanceService.java` و `JaasParticipantConnectionService.java` | ساخت گزارش حضور از رویدادهای ذخیره‌شدهٔ `JaaS` |
| مدل جلسه | `backend/src/main/java/ir/ArkByte/hamyar/appointment/domain/VirtualSession.java` | فیلدهای `id`، `appointment`، `startedAt`، `endedAt`، `recordingUrl`، `status`، `createdAt`، `updatedAt`. فایل `V43__jaas_doctor_call_start.sql` خارج از محدودهٔ Phase 1 و بخشی از خط پایهٔ `main` نیست |
| زیرساخت `Jitsi` خودی | `infra/jitsi/docker-compose.yaml` و `infra/jitsi/README.md` | پشتهٔ چهارکانتینری `web`، `prosody`، `jicofo` و `jvb` آماده است؛ **اجرا نشده** و از `compose.yaml` ریشه جداست |

نکات تأییدشده در وضعیت فعلی:

- **هیچ** اینترفیس مشترک با متدهای `createRoom`، `join`، `getStatus` و `healthCheck` وجود ندارد.
- **هیچ** `ProviderSelectionService`، `enum` برای `Provider` یا `ProviderStatus`، منطق `failover` یا شمارندهٔ `failover_count` وجود ندارد.
- متد `SessionService.updateLink` با `JaaS` فعال عمداً `422 BIZ-010` برمی‌گرداند و با `JaaS` غیرفعال لینک را ذخیره می‌کند و پاسخ با `joinUrl=null` و `meeting=null` می‌دهد؛ بنابراین **لینک جایگزین مشترک وجود ندارد**.
- `SessionService.session` با `JaaS` غیرفعال پس از ارتقای وضعیت جلسه، دادهٔ ذخیره‌شدهٔ جلسه را با `joinUrl=null` و `meeting=null` و پاسخ `200` برمی‌گرداند؛ فیلد `API` برای اتاق `meeting.room` است.
- فیلدهای پیشنهادی هدف یعنی `provider`، `room_name`، `meeting_url` (روی خود جلسه)، `provider_status`، `fallback_reason` و `failover_count` در `VirtualSession` وجود ندارند.
- در `backend/src/main/resources/application.properties` فقط تنظیمات `hamyar.jaas.*` وجود دارد و `compose.yaml` ریشه فقط متغیرهای `JAAS_*` را به بک‌اند می‌دهد؛ هیچ اتصالی به `infra/jitsi` برقرار نشده است.
- در سمت کد هیچ رویداد ساختاریافته‌ای برای انتخاب ارائه‌دهنده، `failover` یا `reconnect` وجود ندارد.

---

## ۳. وضعیت هدف (To-Be)

بخش زیر **هدف** است و در کد فعلی پیاده‌سازی نشده است.

### ۳.۱. لایهٔ انتزاع ارائه‌دهنده

یک پورت مشترک در ماژول `video` (پیشنهاد: `VideoProvider`) با متدهای زیر تعریف می‌شود:

| متد | وظیفه |
|---|---|
| `createRoom` | ساخت یا تضمین اتاق؛ باید `idempotent` باشد |
| `join` | صدور دادهٔ ورود مختص همان ارائه‌دهنده برای پزشک یا بیمار همان نوبت |
| `getStatus` | برگرداندن `ProviderStatus` با مقادیر `AVAILABLE`، `DEGRADED`، `UNAVAILABLE`، `UNKNOWN` |
| `healthCheck` | بررسی سلامت ارائه‌دهنده و برگرداندن وضعیت |

سه آداپتور هدف:

| آداپتور | ارائه‌دهنده | توضیح |
|---|---|---|
| `SelfHostedJitsiProvider` | `SELF_HOSTED_JITSI` | توکن `HS256` با راز مشترک `Jitsi`، مطابق قرارداد `infra/jitsi/.env.example` |
| `JaasProvider` | `JAAS` | استفاده از `JaasTokenIssuer` و `JaasRoomService` موجود پشت پورت مشترک |
| `FallbackLinkProvider` | `FALLBACK_LINK` | لینک ثابت و مشترک برای هر دو طرف با تاریخ انقضا |

### ۳.۲. انتخاب و پایش سلامت

- `ProviderSelectionService` با ترتیب اجباری `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK` و قواعد هم‌زمانی‌امن و `idempotent`.
- انتخاب فقط در بک‌اند انجام می‌شود و نتیجهٔ آن روی `VirtualSession` ثبت می‌شود؛ `API` فقط نتیجه را به کلاینت می‌دهد.
- `healthCheck` برای `SELF_HOSTED_JITSI` هر چهار سرویس `web`، `prosody`، `jicofo` و `jvb` را می‌سنجد و برای `JAAS` اتصال، احراز هویت و خطاهای ساخت اتاق را بررسی می‌کند. نتیجه با `TTL` کوتاه کش می‌شود.
- جدول کامل رفتار `failover` در [`17-video-provider-architecture.md`](backend/docs/backend-architecture/17-video-provider-architecture.md) آمده است.

### ۳.۳. فیلدهای هدف `VirtualSession`

فیلدهای `provider`، `room_name`، `meeting_url`، `provider_status`، `fallback_reason` و `failover_count` باید در یک مهاجرت جدید (پیشنهاد: `V45__multi_provider_video.sql`) اضافه شوند؛ `started_at` و `ended_at` از قبل وجود دارند. مقداردهی ردیف‌های قدیمی و اعمال محدودیت‌های `CHECK` بخشی از همان مهاجرت است.

### ۳.۴. امنیت، مشاهده‌پذیری و قرارداد `API`

- رازهای امضای `JWT` (چه `JAAS` و چه `Self-hosted Jitsi`) فقط سمت سرور می‌مانند و هرگز در پاسخ یا لاگ ظاهر نمی‌شوند.
- فقط پزشک و بیمار تعیین‌شدهٔ همان نوبت به جلسه دسترسی دارند و نقش از رکورد نوبت گرفته می‌شود، نه از درخواست.
- رویدادهای لاگ ساختاریافته برای انتخاب ارائه‌دهنده، ساخت اتاق، ورود/خروج، پردازش وب‌هوک، شروع/پایان `failover` و `reconnect` بدون `JWT`، توکن یا راز ثبت می‌شوند.
- `endpoint`های جدید (وضعیت ارائه‌دهنده، پایان صریح جلسه، `reconnect`) به‌صورت افزایشی اضافه می‌شوند و قراردادهای فعلی تغییر شکستنی ندارند.

---

## ۴. نمودار معماری

### ۴.۱. وضعیت فعلی (As-Is)

نمودار زیر مسیر فعلی `JaaS`-محور را نشان می‌دهد. سمت چپ مرورگر و فرانت‌اند قرار دارد و سمت راست بک‌اند و سرویس `JaaS`؛ هیچ گزینهٔ دیگری برای انتخاب ارائه‌دهنده یا لینک جایگزین در این نمودار نیست.

```mermaid
flowchart LR
    Browser["Browser / SPA"] --> SessionApi["SessionController"]
    SessionApi --> SessionSvc["SessionService"]
    SessionSvc --> RoomSvc["JaasRoomService"]
    RoomSvc --> SlotDb[("availability_slots.meeting_url")]
    SessionSvc --> TokenIssuer["JaasTokenIssuer RS256"]
    SessionApi -->|"meeting + token"| Browser
    Browser -->|"join via SDK"| Jaas["JaaS 8x8.vc"]

    Jaas -->|"POST /webhooks/jaas"| WebhookApi["JaasWebhookController"]
    WebhookApi --> SigVerifier["JaasSignatureVerifier HMAC-SHA256"]
    WebhookApi --> Intake["JaasWebhookIntakeService"]
    Intake --> InboxDb[("jaas_webhook_events")]
    Scheduler["JaasWebhookProcessingScheduler"] --> Processor["JaasWebhookEventProcessor"]
    Processor --> InboxDb
    Processor --> Attendance["JaasAttendanceService"]
    Attendance --> ConnDb[("jaas_participant_connections")]
```

در این وضعیت `SessionService` مستقیماً به `JaasProperties`، `JaasTokenIssuer` و `JaasRoomService` وابسته است. اگر `JaaS` فعال نباشد، پاسخ `200` با دادهٔ ذخیره‌شده و `joinUrl`/`meeting` تهی است.

### ۴.۲. وضعیت هدف (To-Be)

نمودار زیر معماری هدف را نشان می‌دهد. `ProviderSelectionService` تنها نقطهٔ تصمیم است و سه آداپتور را با اولویت مشخص صدا می‌زند؛ `HealthMonitor` وضعیت ارائه‌دهنده‌ها را به سرویس انتخاب می‌دهد و `Webhook`ها هم از طریق همان لایه پردازش می‌شوند. همهٔ اجزای این نمودار به‌جز `JAAS` فعلی، **هدف و پیاده‌سازی‌نشده** هستند.

```mermaid
flowchart LR
    Browser["Browser / SPA"] --> SessionApi["SessionController"]
    SessionApi --> Selection["ProviderSelectionService"]
    Health["HealthMonitor / healthCheck"] --> Selection
    Selection -->|"priority 1"| SelfHosted["SelfHostedJitsiProvider"]
    Selection -->|"priority 2"| JaasProvider["JaasProvider"]
    Selection -->|"priority 3"| FallbackProvider["FallbackLinkProvider"]
    Selection --> SessionDb[("virtual_sessions: provider, room_name, meeting_url, provider_status, fallback_reason, failover_count")]
    SelfHosted --> Jitsi["Self-hosted Jitsi 4 containers: web, prosody, jicofo, jvb"]
    JaasProvider --> Jaas["JaaS 8x8.vc"]
    FallbackProvider --> FallbackLink["Shared Fallback Link with expiry"]
    Jitsi -->|"webhooks if configured"| WebhookApi["Provider webhook intake"]
    Jaas -->|"POST /webhooks/jaas"| WebhookApi
    WebhookApi --> Processor["Webhook processing"]
    Processor --> SessionDb
```

---

## ۵. پیوند به مستندات تفصیلی

فهرست کامل مستندات معماری بک‌اند:

- [README فهرست و خلاصهٔ مستندات](backend/docs/backend-architecture/README.md)
- [۰۱. نمای کلی سیستم](backend/docs/backend-architecture/01-system-overview.md)
- [۰۲. معماری کلی](backend/docs/backend-architecture/02-overall-architecture.md)
- [۰۳. ماژول‌ها و پکیج‌ها](backend/docs/backend-architecture/03-modules-and-packages.md)
- [۰۴. لایه‌های معماری](backend/docs/backend-architecture/04-architectural-layers.md)
- [۰۵. API و endpointها](backend/docs/backend-architecture/05-api-and-endpoints.md)
- [۰۶. احراز هویت و مجوزدهی](backend/docs/backend-architecture/06-authentication-and-authorization.md)
- [۰۷. معماری پایگاه‌داده](backend/docs/backend-architecture/07-database-architecture.md)
- [۰۸. Redis و کش](backend/docs/backend-architecture/08-redis-and-caching.md)
- [۰۹. ایمیل و اعلان‌ها](backend/docs/backend-architecture/09-email-and-notifications.md)
- [۱۰. پیکربندی و راه‌اندازی](backend/docs/backend-architecture/10-configuration-and-startup.md)
- [۱۱. جریان‌های اجرایی کسب‌وکار](backend/docs/backend-architecture/11-business-execution-flows.md)
- [۱۲. وابستگی‌های ماژول‌ها](backend/docs/backend-architecture/12-module-dependencies.md)
- [۱۳. مدیریت خطا و اعتبارسنجی](backend/docs/backend-architecture/13-error-handling-and-validation.md)
- [۱۴. معماری تست](backend/docs/backend-architecture/14-testing-architecture.md)
- [۱۵. ارزیابی معماری](backend/docs/backend-architecture/15-architectural-evaluation.md)
- [۱۶. نقشهٔ راه یادگیری توسعه‌دهنده](backend/docs/backend-architecture/16-developer-learning-roadmap.md)
- [۱۷. معماری چندارائه‌دهندهٔ ویدیویی (سند مرجع هدف)](backend/docs/backend-architecture/17-video-provider-architecture.md)

---

## تغییرات نسبت به نسخه قبلی

- **نسخه اولیه:** این سند جدید است و پیش‌تر در ریشهٔ پروژه وجود نداشت.
- خلاصهٔ معماری فعلی (فقط `JAAS`) و معماری هدف (سه ارائه‌دهنده با اولویت `SELF_HOSTED_JITSI` > `JAAS` > `FALLBACK_LINK`) با ارجاع به مسیر فایل‌ها ثبت شد.
- نمودارهای `Mermaid` وضعیت فعلی و هدف اضافه شد.
- پیوند به `17-video-provider-architecture.md` و هفده سند معماری بک‌اند قرار داده شد.
- نبود فایل متنی `PRD` در `workspace` و مبنای بخش هدف صریحاً ثبت شد.
