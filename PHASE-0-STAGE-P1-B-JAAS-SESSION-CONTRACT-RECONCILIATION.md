# Stage P1-B — JaaS Session Contract Reconciliation

---

> **Later status note (2026-12-29; added during Commit E):** This is a historical report written on 2026-12-22. Its working-tree state, findings and test results describe that earlier snapshot and were not rewritten. Current verified state:
>
> - Local commits on `main` are Commit A `3f64e8e` (self-hosted Jitsi components, disabled by default), Commit C `27c025f` (weekly weekday fix), Commit B `a692401` (guarded booking-room integration and V46) and Commit D `02c2967` (PostgreSQL test infrastructure). Nothing was pushed.
> - Phase 1 JaaS remains in place. Existing JaaS regression tests passed in the Commit B run. A live JaaS tenant and an end-to-end production call were not verified.
> - Phase 2 Shared Fallback Link remains implemented as a manual fallback, not automatic failover.
> - Phase 3 source-level work and automated tests are committed. `hamyar.jitsi.enabled=${HAMYAR_JITSI_ENABLED:false}` by default, so JaaS is the active runtime path. No frontend provider selection was added. Real two-browser calling, media quality, production deployment and external network access were not verified.
> - Phase 4 (centralized provider selection, automatic failover and controlled reconnection) is not implemented.
> - Migration risk: `V43__jaas_doctor_call_start.sql` is still untracked and out of order relative to committed V44 and V45. The full default Flyway chain is not considered safe while V43 is unresolved. V46 is committed and was tested with the chain excluding V43. The exact V44→V46 upgrade path still has no permanent automated regression test.
> - Verified runs: Commit A focused tests 102 passed; Commit C isolated test 1 passed and complete test class 10 passed; Commit B focused plus regression run 313 passed; Commit D combined run passed 120 tests (72 tests in the seven Commit D classes plus 48 regression tests). The full backend and frontend suites were not run in these commit stages.

**پروژه:** Hamyar Health — Multi-Provider Video Calling
**تاریخ:** 2026-12-22
**حالت:** فقط‌خواندنی. هیچ Source Code، Test Code، Configuration یا Migration تغییر نکرد. فقط همین سند ایجاد شد.
**پیش‌نیاز:** `PHASE-0-STAGE-D3-WORKING-TREE-CHANGESET-CLASSIFICATION.md` و محدودیت‌های تأییدشده‌ی Phase 1.

**برچسب‌ها:** `VERIFIED` = از کد/Git فعلی دیده شد؛ `PARTIALLY VERIFIED` = فقط شواهد کد؛ `OWNER DECISION REQUIRED` = نیاز به تأیید مالک؛ `RECOMMENDATION ONLY` = پیشنهاد، نه تصویب.

**قیدهای تأییدشده‌ای که این قرارداد بر آن‌ها بنا شده است:** (از فهرست «Approved decision constraints» در Stage D3)
1. Phase 1 فقط تثبیت JaaS است. Doctor Call Start، شاخه `feat/jaas-01-doctor-call-start` و `V43` خارج از محدوده‌اند.
2. خط پایه DB و کد `main` است؛ DB منبع حقیقت اطلاعات ذخیره‌شده‌ی جلسه است.
3. اطلاعات ذخیره‌شده‌ی جلسه باید حتی وقتی JaaS در دسترس نیست قابل دریافت باشد.
4. اطلاعات ذخیره‌شده نباید بدون مسیر اتصال معتبر، «قابل‌ورود» نمایش داده شود.
5. ارتقای چرخه‌ی حیات جلسه (`SCHEDULED` → `IN_PROGRESS`) مستقل از فعال بودن JaaS است.
6. Joinability از Session Lifecycle جداست.
7. `PUT /session/link` نباید صرفاً به خاطر غیرفعال بودن JaaS شکست بخورد.
8. فیلد `room` حفظ می‌شود؛ تغییر شکستن‌پذیر API مجاز نیست.
9. تست‌های Migration حفظ و بازبینی می‌شوند؛ تست‌های PostgreSQL فقط با DB یک‌بارمصرف.
10. `SessionServiceTest.readingInsideTheWindowStartsTheSession` حفظ و برای هر دو حالت JaaS فعال/غیرفعال تنظیم می‌شود.

---

## 1. وضعیت فعلی (خلاصه‌ی Diffها)

### 1.1 `SessionService.java` (working tree در برابر `main`)

- Diff: افزودن `IntegrationUnavailableException`؛ در `session()` بررسی `!jaasProperties.isEnabled()` **قبل از** `startIfScheduled` و پرتاب `503 SRV-002`؛ حذف مسیر بازگشت لینک ذخیره‌شده در حالت غیرفعال؛ در `updateLink()` حذف نوشتن لینک در حالت غیرفعال و پرتاب همیشگی `422 BIZ-010`؛ به‌روزرسانی Javadoc. `VERIFIED`
- ترتیب فعلی `session()`: یافتن نوبت برای طرفین → بررسی وضعیت `PENDING/CONFIRMED` → برگشت حضوری → پنجره‌ی ۱۵ دقیقه‌ای/پایان → **بررسی JaaS غیرفعال (503)** → `startIfScheduled` → `withMeeting`. `VERIFIED`
- `withMeeting`: خواندن/چرخش اتاق با `roomService.roomFor`، صدور توکن با نقش پزشک=moderator و بیمار=participant، خروجی `joinUrl = roomService.joinUrl(room)` و `meeting` با `roomName`. `VERIFIED`

### 1.2 `SessionController.java` و DTOها

- `SessionController`: فقط توضیحات OpenAPI؛ افزودن پاسخ `503 SRV-002` برای `GET /{id}/session`؛ توضیح «همیشه 422» برای `PUT /{id}/session/link`؛ تغییر واژه‌ی «room» به «room name». امضای مسیرها تغییر نکرد. `VERIFIED`
- `SessionInfoResponse`: فقط توضیح/Schema؛ فیلدهای record بدون تغییر: `sessionType`, `locationAddress`, `joinUrl`, `meeting`, `startAt`, `endAt`, `status`. فیلد joinability ندارد. `VERIFIED`
- `SessionMeetingResponse`: **تغییر شکستن‌پذیر** `String room` → `String roomName`؛ بدون alias/dual-field. `VERIFIED`
- `SessionLinkRequest`: بدون تغییر در working tree؛ `@NotBlank @Size(max=500) @Pattern("^https://.+")`. `VERIFIED`
- `JaasProperties` و `application.properties`: فقط Javadoc/کامنت تغییر کرده و رفتار `503` را توصیف می‌کند؛ مقدار پیش‌فرض `enabled=false` بدون تغییر. `VERIFIED`

### 1.3 تفاوت `main`

- `main`: `startIfScheduled` **قبل از** بررسی JaaS غیرفعال؛ در حالت غیرفعال همان `slot.meetingUrl` به‌عنوان `joinUrl` و `meeting=null` برمی‌گردد؛ `updateLink` در حالت غیرفعال لینک را در slot می‌نویسد و `joinUrl` ذخیره‌شده را برمی‌گرداند؛ `meeting.room` است. `VERIFIED`

---

## 2. مسیرهای Session Retrieval

تنها مسیر تولیدی بازیابی جلسه: `GET /appointments/{id}/session` در `SessionController` → `SessionService.session(userId, appointmentId)`. `VERIFIED` (جست‌وجوی مخزن؛ مصرف‌کننده‌ی Frontend: `appointmentService.getSessionInfo` در `AppointmentDetailPage`). `PUT /appointments/{id}/session/link` مسیر تغییر است، نه بازیابی. `POST /session/start` در working tree وجود ندارد.

| مرحله | شرط | رفتار `main` | رفتار working tree فعلی | قرارداد پیشنهادی |
|---|---|---|---|---|
| احراز هویت | بدون توکن | `401 AUTH-002` | `401 AUTH-002` | بدون تغییر |
| دسترسی/مالکیت | کاربر طرف نوبت نیست | `404 RES-001` (پنهان‌سازی وجود) | همان | بدون تغییر |
| وضعیت نوبت | نه `PENDING` و نه `CONFIRMED` | `409 BIZ-004` | همان | بدون تغییر |
| نوع حضوری | `IN_PERSON` | `200` با `locationAddress`، `joinUrl=null`، `meeting=null` | همان | بدون تغییر؛ ارتقای جلسه و JaaS اعمال نمی‌شود |
| پنجره‌ی زمانی | قبل از `startAt - 15m` | `403 AUTH-012` + `availableFrom` | همان | بدون تغییر |
| پنجره‌ی زمانی | بعد از `endAt` | `403 AUTH-012` | همان | بدون تغییر |
| چرخه‌ی حیات | مجازی، داخل پنجره، ردیف `SCHEDULED` | `IN_PROGRESS` + `startedAt=now`، حتی اگر JaaS غیرفعال | **انجام نمی‌شود** وقتی JaaS غیرفعال | **همیشه ارتقا** (JaaS فعال یا غیرفعال) |
| JaaS فعال | مجازی، داخل پنجره | `200`: `meeting` با `room`، توکن، انقضا + `joinUrl` | `200`: `meeting.roomName` + `joinUrl` | `200`: حفظ `meeting.room`، `joinUrl` معتبر، توکن تازه؛ بدون تغییر معنایی |
| JaaS غیرفعال | مجازی، داخل پنجره | `200`: `joinUrl=slot.meetingUrl`، `meeting=null` | `503 SRV-002`، بدون اطلاعات ذخیره‌شده | `200`: اطلاعات ذخیره‌شده‌ی جلسه؛ **`joinUrl=null` و `meeting=null`** |

**قرارداد پاسخ `GET` در حالت JaaS غیرفعال (پیشنهادی برای تأیید):**
- وضعیت HTTP: `200` (نه `503`).
- فیلدهای همیشه‌موجود: `sessionType="VIRTUAL"`, `startAt`, `endAt`, `status` (اطلاعات ذخیره‌شده/نوبت).
- `locationAddress`: طبق mapper فعلی (`null` برای مجازی).
- `joinUrl`: `null` — چون مسیر اتصال معتبری وجود ندارد.
- `meeting`: `null` — چون توکن/اتاق قابل‌ورود صادر نمی‌شود.
- `startIfScheduled` اجرا می‌شود و ردیف `virtual_sessions` طبق قواعد دامنه به `IN_PROGRESS` می‌رود.
- هیچ فیلد جدیدی اضافه نمی‌شود؛ افزودن فیلد additive مثل `joinable` فقط با تصمیم مالک. `OWNER DECISION REQUIRED` (شکل دقیق پاسخ غیرفعال).

---

## 3. تفاوت Lifecycle و Joinability

| مفهوم | تعریف | منبع | مستقل از JaaS؟ |
|---|---|---|---|
| Session Lifecycle | وضعیت ردیف `virtual_sessions`: `SCHEDULED`/`IN_PROGRESS`/`COMPLETED`/`CANCELLED` و زمان‌ها | DB | بله؛ ارتقا در اولین خواندن داخل پنجره برای نوبت مجازی فعال، مستقل از JaaS |
| Joinability | آیا مسیر اتصال معتبر و قابل‌استفاده الان وجود دارد | محاسبه‌ی سرویس از JaaS فعال + اتاق مدیریت‌شده + توکن/انقضا | بله؛ می‌تواند `false` باشد در حالی که Lifecycle `IN_PROGRESS` است |

**قاعده‌ی Joinability:** جلسه فقط وقتی «قابل‌ورود» است که `meeting != null` و `domain`, `appId`, `room`, `token`, `expiresAt` معتبر باشند و `expiresAt` در آینده باشد. وجود `joinUrl` به‌تنهایی دلیل joinability نیست. در حالت غیرفعال JaaS، `joinUrl` و `meeting` هر دو `null` هستند؛ در نتیجه پاسخ قابل‌ورود به نظر نمی‌رسد، ولی اطلاعات persisted (زمان/وضعیت/نوع) برگردانده می‌شود. `RECOMMENDATION ONLY`

نکته: مالک باید تأیید کند که آیا `joinUrl` در حالت غیرفعال باید حتماً `null` باشد یا یک فیلد صریح `joinable=false` لازم است. گزینه‌ی پیشنهادی، بدون تغییر DTO و شکستن API، همان `joinUrl=null, meeting=null` است.

---

## 4. اعتبار لینک ذخیره‌شده

لینک ذخیره‌شده در `availability_slots.meeting_url` است. `MeetingUrlGenerator` (کد `main`، بدون تغییر در working tree):

- اتاق مدیریت‌شده معتبر فقط اگر URL با `roomBaseUrl() + "/"` شروع شود و بخش آخر دقیقاً با `^hamyar-[0-9a-f]{32}$` بخواند. `roomBaseUrl = https://<publicDomain>/<appId>` (اگر appId خالی باشد فقط `https://<domain>`). `VERIFIED`
- لینک‌های `meet.jit.si` قدیمی، لینک دستی پزشک، اتاق متعلق به App ID دیگر، لینک خالی یا نامعتبر، «مدیریت‌شده» نیستند. `VERIFIED`
- وقتی JaaS فعال است، `JaasRoomService.roomFor` اتاق معتبر را دوباره استفاده می‌کند و در غیر این صورت اتاق تازه می‌سازد و روی slot ذخیره می‌کند. `VERIFIED`
- وقتی JaaS غیرفعال است، `openIfVirtual` ردیف جلسه را می‌سازد ولی `roomFor` را صدا نمی‌زند؛ لینک ذخیره‌شده دست‌نخورده می‌ماند. `VERIFIED`

**قرارداد:** لینک ذخیره‌شده فقط وقتی بخشی از مسیر اتصال است که JaaS فعال باشد و `roomFor` آن را به اتاق مدیریت‌شده‌ی همان App ID تبدیل/تأیید کند. در حالت غیرفعال یا قبل از تأیید، لینک ذخیره‌شده «قابل‌اتصال» محسوب نمی‌شود و در پاسخ افشا نمی‌شود. `RECOMMENDATION ONLY`

---

## 5. قرارداد `PUT /appointments/{id}/session/link`

ترتیب بررسی‌ها در کد فعلی (working tree و `main` یکسان تا قبل از سیاست JaaS):
1. `ROLE_DOCTOR` (controller `@PreAuthorize`): غیرپزشک → `403 AUTH-011`. `VERIFIED`
2. مالکیت پزشک با `findByIdAndDoctorUserId`: نبود/عدم مالکیت → `404 RES-001`. `VERIFIED`
3. نوع نوبت: `IN_PERSON` → `422 BIZ-010`. `VERIFIED`
4. وضعیت نوبت: نه `PENDING` و نه `CONFIRMED` → `409 BIZ-004`. `VERIFIED`
5. اعتبار بدنه (`@Valid SessionLinkRequest`): خالی/بیش از ۵۰۰ کاراکتر/غیر `https://` → `400` اعتبارسنجی. `VERIFIED`
6. سیاست JaaS:
   - **JaaS فعال:** اتاق توسط سرور مدیریت می‌شود؛ درخواست همیشه `422 BIZ-010` (قرارداد approved: سیاست JaaS فعال حفظ می‌شود). `RECOMMENDATION ONLY`
   - **JaaS غیرفعال (قرارداد پیشنهادی):** نوشتن لینک روی slot (`applySessionLink` + `slotRepository.save`) و بازگشت `200` با اطلاعات جلسه. پاسخ نباید لینک را «قابل‌ورود» جا بزند: `joinUrl=null`, `meeting=null` (همان قرارداد GET غیرفعال). `OWNER DECISION REQUIRED` (شکل پاسخ؛ گزینه‌ی جایگزین: بازگرداندن `joinUrl` ذخیره‌شده مطابق `main`).

**نکته‌ی باز:** `main` در حالت غیرفعال `joinUrl` ذخیره‌شده را در پاسخ برمی‌گرداند. این با قید «نمایش‌ندادن به‌عنوان قابل‌ورود» ناسازگار است. پیشنهاد: پاسخ `PUT` در حالت غیرفعال هم مثل `GET` باشد (`joinUrl=null`, `meeting=null`). تأیید مالک لازم است.
**Frontend:** `appointmentService.updateSessionLink` تعریف شده ولی هیچ فراخوانی در UI ندارد. `VERIFIED`

---

## 6. سازگاری Frontend با فیلد `room`

| مورد | `main` | working tree | قرارداد پیشنهادی |
|---|---|---|---|
| DTO بک‌اند | `meeting.room` | `meeting.roomName` | `meeting.room` (بازگردانی) |
| Type فرانت | `meeting.room?: string` | `SessionMeetingInfo.roomName` | `room` |
| مصرف در صفحه | خواندن session در بارگذاری و نمایش `joinUrl` | فقط با کلیک «ورود به جلسه»؛ `meeting.roomName`؛ نمایش `JaasMeeting` | خواندن اطلاعات persisted در بارگذاری؛ ورود فقط با توکن تازه و `room` |
| `JaasMeeting` | وجود ندارد | prop داخلی `roomName`، `roomName: appId/roomName` | prop داخلی می‌تواند بماند؛ مقدار آن باید از `meeting.room` API پر شود |
| خطای 503 | وجود ندارد | پیام «پیکربندی نشده» | با قرارداد جدید حذف/تبدیل به نمایش اطلاعات persisted + پیام عدم دسترسی به سرویس ویدیویی |

**ناسازگاری فعلی:** working tree بک‌اند و فرانت هر دو `roomName` هستند، اما قرارداد approved حفظ `room` است. بنابراین هر دو باید به `room` برگردند یا `roomName` فقط additive شود. پیشنهاد: حذف `roomName` از Phase 1 و حفظ `room`. `OWNER DECISION REQUIRED` (فقط اگر مالک واقعاً `roomName` additive را لازم بداند).

**رفتار پیشنهادی UI:**
- برای نوبت مجازی فعال، اطلاعات جلسه در بارگذاری صفحه بازیابی و نمایش داده شود (زمان/وضعیت/نوع) تا قید «قابل دریافت بودن اطلاعات» در UI هم رعایت شود؛
- دکمه‌ی «ورود به جلسه» فقط وقتی `meeting` معتبر است فعال باشد؛ کلیک آن دوباره `GET /session` می‌زند تا توکن تازه بگیرد؛
- در حالت JaaS غیرفعال، اطلاعات ذخیره‌شده نمایش داده شود و پیام واضح «سرویس ویدیویی در دسترس نیست» بدون نمایش لینک خام؛
- لینک خام `joinUrl` هرگز به‌عنوان لینک قابل کلیک/ورود نمایش داده نشود. `RECOMMENDATION ONLY`

---

## 7. ماتریس تست‌های فعلی و رفتار مورد انتظار

### 7.1 تست‌های بک‌اند

| تست/فایل | انتظار فعلی | وضعیت با قرارداد پیشنهادی |
|---|---|---|
| `SessionServiceTest.doctorGetsAModeratorToken`, `patientGetsAParticipantToken` | `meeting.roomName()` | تغییر به `meeting.room()`؛ بقیه رفتار حفظ شود |
| `strangerGetsNoMeeting`, `cancelledAppointmentIsRefused`, `tooEarlyIsRefused`, `tooLateIsRefused`, `inPersonVisitHasNoMeeting` | بدون تغییر | حفظ شود |
| `disabledJaasRefusesTheVirtualSession` | انتظار `503` | **بازنویسی:** `200`، `meeting=null`، `joinUrl=null`، بدون token/room interaction |
| `updateLinkIsAlwaysRefused` | انتظار `422` در حالت پیش‌فرض (غیرفعال) | **بازنویسی:** در حالت غیرفعال نوشتن لینک و `200`؛ تست جدا برای `422` در حالت فعال |
| `readingInsideTheWindowStartsTheSession` | بدون `enableJaas()`، انتظار ارتقا (در working tree خطا) | **حفظ و گسترش:** یک تست با JaaS غیرفعال و یک تست با JaaS فعال؛ ارتقا و `startedAt` در هر دو |
| `bookingSettlesTheRoom`, `bookingKeepsTheStoredLinkWhenJaasIsOff`, `noTokenBeforeTheWindowEvenWhenJaasIsOn`, تست‌های cancel/complete | بدون تغییر | حفظ شود |
| `SessionControllerTest` دو تست room | `$.meeting.roomName` | تغییر به `$.meeting.room` |
| `SessionControllerTest.unconfiguredJaasIsUnavailable` | انتظار `503 SRV-002` | **بازنویسی:** `200` با `meeting=null`، `joinUrl=null` (یا عدم وجود مقدار) |
| `SessionControllerTest.replacingTheManagedRoomIsRefused` | 422 | حفظ برای JaaS فعال؛ افزودن تست موفق غیرفعال و تست‌های 400/404/409 |
| `JaasAttendanceEndToEndAcceptanceTest` | `$.meeting.roomName` | تغییر به `$.meeting.room` (اجرا فقط با DB یک‌بارمصرف) |
| `JaasRoomServiceTest` | تست فرمت URL | حفظ (approved) |

### 7.2 تست‌های Frontend

| تست/فایل | انتظار فعلی | وضعیت با قرارداد پیشنهادی |
|---|---|---|
| `JaasMeeting.test.tsx` | prop داخلی `roomName` | قابل حفظ؛ اگر نام prop به `room` تغییر کرد، هم‌زمان به‌روزرسانی شود |
| `AppointmentDetailPage.test.tsx` (fixture `roomName`) | `meeting.roomName` | تغییر به `meeting.room` |
| تست «fetches session data on Join Meeting ...» | عدم دریافت session در بارگذاری، خطای 503 | بازنویسی مطابق دریافت اطلاعات persisted و پیام در دسترس نبودن سرویس |
| تست «shows a clear error when the meeting service is not configured» | انتظار خطای 503 | تبدیل به تست نمایش اطلاعات ذخیره‌شده در حالت غیرفعال (یا حذف پس از جایگزینی) |
| تست‌های join/doctor-patient token/missing auth/expired/leave/duplicate click | مبتنی بر lazy-fetch | با حفظ UI join تنظیم شوند؛ fetch بارگذاری و fetch تازه هنگام join هر دو پوشش داده شود |
| تست‌های پرداخت/لغو/نقش‌ها | تغییر یافته در working tree | باید رفتار اصلی `main` حفظ و تست‌های رگرسیون پرداخت/لغو سبز بمانند |
| تست جدید لازم | ندارد | نمایش اطلاعات persisted در حالت JaaS غیرفعال؛ عدم نمایش لینک خام؛ عدم فعال بودن ورود بدون `meeting` معتبر |

---

## 8. فهرست دقیق فایل‌های نیازمند تغییر در Stage اجرایی بعدی

### 8.1 قطعی (برای انطباق با قرارداد approved)

**Backend production:**
1. `backend/src/main/java/ir/ArkByte/hamyar/appointment/service/SessionService.java` — بازگرداندن ترتیب ارتقای جلسه قبل از منطق JaaS؛ حالت غیرفعال `200` با اطلاعات persisted و `joinUrl=null`, `meeting=null`؛ `updateLink` غیرفعال می‌نویسد و در فعال `422`.
2. `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionMeetingResponse.java` — بازگرداندن `String room`.
3. `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/SessionController.java` — تصحیح OpenAPI: حذف 503، شرح پاسخ غیرفعال/joinability، `PUT` غیرفعال، `PUT` فعال 422.
4. `backend/src/main/java/ir/ArkByte/hamyar/appointment/api/dto/SessionInfoResponse.java` — تصحیح توضیحات Schema مطابق قرارداد نهایی.
5. `backend/src/main/java/ir/ArkByte/hamyar/video/config/JaasProperties.java` — تصحیح Javadoc (حذف ادعای 503).
6. `backend/src/main/resources/application.properties` — تصحیح کامنت‌های `hamyar.jaas.*`.
7. `.env.example` — تصحیح کامنت‌های JaaS.

**Backend tests:**
8. `backend/src/test/java/ir/ArkByte/hamyar/service/SessionServiceTest.java` — ماتریس بخش 7.1.
9. `backend/src/test/java/ir/ArkByte/hamyar/controller/SessionControllerTest.java` — `room`، تست‌های غیرفعال/فعال PUT، 400/404/409.
10. `backend/src/test/java/ir/ArkByte/hamyar/video/JaasAttendanceEndToEndAcceptanceTest.java` — `$.meeting.room`.

**Frontend:**
11. `frontend/src/services/appointmentService.ts` — `meeting.room` (حذف `roomName` یا additive تأییدشده).
12. `frontend/src/features/appointments/AppointmentDetailPage.tsx` — مصرف `meeting.room`، بازیابی/نمایش اطلاعات persisted، رفتار UI حالت غیرفعال.
13. `frontend/src/features/appointments/AppointmentDetailPage.test.tsx` — به‌روزرسانی fixtureها/تست‌ها و افزودن تست حالت غیرفعال.

**مستندات قرارداد/استقرار (پس از تثبیت کد):**
14. `docs/features/jaas-deployment.md` — تصحیح بخش‌های 503/422.
15. `docs/api/openapi.yaml` — افزودن/تصحیح Schema `meeting` با `room` و رفتار غیرفعال (فقط پس از تأیید).
16. `Progress.md`, `Testing-Strategy.md` — جداسازی/تصحیح ادعاهای 503/422/V43.
17. ۱۷ فایل `backend/docs/backend-architecture/*.md` — تصحیح ادعاهای `roomName`/503/422/`V43` و جداسازی محتوای فازهای آینده.

### 8.2 مشروط / بدون تغییر

- `frontend/src/features/appointments/JaasMeeting.tsx`, `JaasMeeting.test.tsx`: اگر prop داخلی `roomName` بماند، تغییر لازم نیست؛ فقط mapping ورودی از `meeting.room` اصلاح می‌شود. اگر مالک یکسان‌سازی نام prop به `room` بخواهد، این دو فایل هم تغییر می‌کنند.
- `frontend/src/services/jitsiExternalApi.ts`: خارج از قرارداد Session؛ نیازمند تست مستقیم (یافته‌ی D3) پیش از تأیید.
- `backend/src/main/java/ir/ArkByte/hamyar/video/service/JaasRoomService.java` و `MeetingUrlGenerator.java`: بدون تغییر؛ منطق اعتبار اتاق مطابق قرارداد است.
- `backend/src/main/java/ir/ArkByte/hamyar/appointment/mapper/AppointmentMapper.java`: بدون تغییر منطقی؛ فقط Javadoc «null when JaaS is disabled» در صورت لزوم.
- `V43__jaas_doctor_call_start.sql` و شاخه `feat/jaas-01-doctor-call-start`: خارج از محدوده، بدون تغییر.
- تست‌های Migration: حفظ؛ تغییر expected versionها فقط در Stage مجاز با DB یک‌بارمصرف.

---

## 9. تصمیم‌های باز برای تأیید مالک

1. پاسخ دقیق `GET /session` در حالت JaaS غیرفعال: تأیید `200` با فیلدهای persisted و `joinUrl=null`, `meeting=null`؛ یا افزودن فیلد additive مثل `joinable`.
2. پاسخ `PUT /session/link` در حالت غیرفعال: `200` با `joinUrl=null, meeting=null` (پیشنهاد) یا بازگرداندن لینک ذخیره‌شده مطابق `main`.
3. سیاست JaaS فعال برای `PUT /session/link`: حفظ `422 BIZ-010`.
4. `room`: بازگردانی فقط `room` (پیشنهاد) یا حفظ `room` + افزودن additive `roomName`.
5. رفتار UI: دریافت اطلاعات جلسه‌ی مجازی در بارگذاری صفحه (پیشنهاد) یا حفظ lazy-fetch با نمایش جداگانه‌ی حالت غیرفعال.
6. نام prop داخلی `JaasMeeting`: حفظ `roomName` یا تغییر به `room`.

---

## 10. اعلام ایمنی اجرا

در این Stage فقط همین فایل ایجاد شد. هیچ Source Code، Test Code، Configuration یا Migration تغییر نکرد. هیچ تست، build، type-check، DB/PostgreSQL/Flyway، Docker، سرویس خارجی/JaaS یا Git mutation اجرا نشد. هیچ `.env`، credential، token یا secret خوانده/چاپ نشد.
