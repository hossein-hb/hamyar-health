# ۷. معماری دیتابیس

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام جدول‌ها، ستون‌ها، موجودیت‌ها، مهاجرت‌ها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند. نمودار `ER` با `Mermaid` ذاتاً چپ‌به‌راست است.

## الف) وضعیت فعلی (As-Is)

- خط پایهٔ `main` **۴۳ مهاجرت ردیابی‌شده** (`V1`–`V42` و `V44`) و **۴۴ کلاس `@Entity`** دارد؛ درخت کاری **۴۵ فایل مهاجرت** دارد چون `V43__jaas_doctor_call_start.sql` و `V45__virtual_session_fallback_link.sql` ردیابی‌نشده‌اند. جدول تفصیلی بخش ۷.۷ فقط تا `V13` را پوشش می‌دهد و باید با مهاجرت‌های بعدی (از جمله ویدیو) کامل شود.
- جدول‌های ویدیویی فعلی:

| جدول | موجودیت | ستون‌های کلیدی |
|---|---|---|
| `virtual_sessions` | `VirtualSession` | `id`، `appointment_id` (یکتا، `ON DELETE RESTRICT`)، `started_at`، `ended_at`، `recording_url` (همیشه `NULL`)، `status` (`SCHEDULED`/`IN_PROGRESS`/`COMPLETED`/`CANCELLED`)، `created_at`، `updated_at`؛ در درخت کاری دو ستون nullable لینک جایگزین مشترک `fallback_link_url VARCHAR(500)` و `fallback_link_expires_at TIMESTAMPTZ` با محدودیت‌های `CHECK` جفت‌بودن NULL (`ck_vsessions_fallback_link_pair`) و شکل نشانی (`ck_vsessions_fallback_link_url`). `V45` فقط این ستون‌ها و محدودیت‌ها را اضافه می‌کند و هیچ فرادادهٔ ارائه‌دهنده‌ای ندارد. `V45` در Git ردیابی‌نشده، commit‌نشده و روی پایگاه‌دادهٔ عملیاتی/تولید اعمال‌نشده است؛ اجرای آن در محیط جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1` شواهد تاریخی است. فایل `V43__jaas_doctor_call_start.sql` خارج از محدودهٔ Phase 1 و بخشی از خط پایهٔ `main` نیست و در این خط پایه اعمال نشده است |
| `availability_slots` | `AvailabilitySlot` | `meeting_url` محل نگهداری آدرس اتاق (`/` `hamyar-<32hex>` زیر دامنهٔ `JaaS`) است |
| `jaas_webhook_events` | `JaasWebhookEvent` | `V19`/`V20`/`V21`: `idempotency_key` یکتا، `event_type`، `event_ts`، `fqn`، `room_name`، `raw_body` `JSONB`، `status` (`PENDING`/`PROCESSING`/`PROCESSED`/`FAILED`/`IGNORED`)، `attempts`، `claim_token`، `claimed_at`، `next_attempt_at`، `error_code`، `virtual_session_id` |
| `jaas_participant_connections` | `JaasParticipantConnection` | `V22`/`V23`: `virtual_session_id` (FK `CASCADE`)، `jaas_session_id`، `participant_id`، `participant_jid`، `joined_at`/`left_at`، `disconnect_reason`، `participant_user_id`، `participant_role` |

- مقایسهٔ `VirtualSession` با فیلدهای PRD:

| فیلد PRD | در ستون/کد فعلی | وضعیت |
|---|---|---|
| `provider` | ندارد | **در کد فعلی وجود ندارد** |
| `room_name` | فقط در `availability_slots.meeting_url` قابل استخراج است | **فیلد مستقل ندارد** |
| `meeting_url` | روی `availability_slots` است، نه `virtual_sessions` | **فیلد مستقل ندارد** |
| `provider_status` | ندارد | **در کد فعلی وجود ندارد** |
| `fallback_reason` | ندارد | **در کد فعلی وجود ندارد** |
| `failover_count` | ندارد | **در کد فعلی وجود ندارد** |
| `started_at` | `virtual_sessions.started_at` | **وجود دارد** |
| `ended_at` | `virtual_sessions.ended_at` | **وجود دارد** |

- لینک جایگزین مشترک Phase 2 فقط دو ستون nullable `fallback_link_url` و `fallback_link_expires_at` را روی `virtual_sessions` دارد؛ ستون‌های `provider`، `room_name`، `meeting_url` (روی خود جلسه)، `provider_status`، `fallback_reason` و `failover_count` همچنان وجود ندارند.
- `enum`های پیشنهادی PRD در کد فعلی وجود ندارند: `Provider` (`SELF_HOSTED_JITSI`، `JAAS`، `FALLBACK_LINK`) و `ProviderStatus` (`AVAILABLE`، `DEGRADED`، `UNAVAILABLE`، `UNKNOWN`). تنها `enum` ویدیویی فعلی `VirtualSessionStatus` است.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- **یک مهاجرت جدید Flyway لازم است** (پیشنهاد نام `V46__multi_provider_video.sql`؛ این مهاجرت پیشنهادی است و ساخته یا اجرا نشده است): افزودن ستون‌های `provider`، `room_name`، `meeting_url`، `provider_status`، `fallback_reason` و `failover_count` به `virtual_sessions` با محدودیت‌های `CHECK` برای دو `enum` و پیش‌فرض `failover_count = 0`. مهاجرت باید روی ردیف‌های موجود بدون خطا اجرا شود (پیشنهاد: مقدار `provider` قدیمی‌ها `JAAS` یا `NULL` و `provider_status` پیش‌فرض `UNKNOWN`). `V45` اکنون به مهاجرت لینک جایگزین مشترک اختصاص دارد، بنابراین شمارهٔ بررسی‌شدهٔ بعدی برای این پیشنهاد `V46` است.
- `Provider` با مقادیر `SELF_HOSTED_JITSI`، `JAAS`، `FALLBACK_LINK` و `ProviderStatus` با مقادیر `AVAILABLE`، `DEGRADED`، `UNAVAILABLE`، `UNKNOWN` به‌صورت `@Enumerated(EnumType.STRING)` در `VirtualSession` تعریف می‌شوند.
- تصمیم انتخاب ارائه‌دهنده و نتیجهٔ `failover` روی `virtual_sessions` ثبت می‌شود تا درخواست‌های بعدی و وب‌هوک‌ها همان تصمیم را ببینند؛ قفل ردیف با الگوی `VirtualSessionRepository.findByIdForUpdate` انجام می‌شود.
- جدول‌های `JaaS` فعلی برای پردازش وب‌هوک حفظ می‌شوند؛ در صورت افزودن وب‌هوک برای ارائه‌دهنده‌های دیگر، جدول/فیلد ارائه‌دهنده باید به‌صورت افزایشی و بدون شکستن مهاجرت‌های `V19`…`V23` اضافه شود.
- `availability_slots.meeting_url` تا زمان مهاجرت کامل حفظ می‌شود تا وب‌هوک‌های `JaaS` و گزارش حضور فعلی نشکنند.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود فیلدهای فرادادهٔ ارائه‌دهنده روی `virtual_sessions` | نوشتن مهاجرت پیشنهادی `V46__multi_provider_video.sql` (ساخته‌نشده) + به‌روزرسانی موجودیت و `EntityModelTest`؛ `V45` فقط لینک جایگزین مشترک است |
| نبود `enum`های `Provider`/`ProviderStatus` | تعریف در `appointment/domain` یا `video/domain` و اعمال `CHECK` در دیتابیس |
| نگهداری اتاق روی اسلات | افزودن `room_name`/`meeting_url` روی جلسه و همگام‌سازی مهاجرتی با `availability_slots.meeting_url` |
| جدول تفصیلی مهاجرت‌ها تا `V13` | تکمیل مستندات مهاجرت‌های بعدی (از `V14` تا `V42` و `V44`؛ `V43` ردیابی‌نشده است؛ و سپس `V45`) |

---

## ۷.۱ نمای کلی

- **موتور:** PostgreSQL 16 با افزونهٔ `btree_gist` (`CREATE EXTENSION` در `V1__baseline_schema.sql`).
  این افزونه برای محدودیت‌های بازه‌ای `EXCLUDE USING gist` لازم است که از هم‌پوشانی اسلات‌ها و نوبت‌ها
  جلوگیری می‌کنند.
- **مالک اسکیما:** Flyway. ۴۳ مهاجرت ردیابی‌شده در `main` (`V1`–`V42` و `V44`) در `src/main/resources/db/migration/`؛ فایل `V43__jaas_doctor_call_start.sql` ردیابی‌نشده و خارج از خط پایه است.
- **نمای JPA:** ۲۴ کلاس `@Entity` روی دقیقاً ۲۴ جدول (`EntityModelTest` مجموعه را assert می‌کند).
- **تست‌ها:** H2 در حافظه با `ddl-auto=create-drop` و Flyway خاموش، پس DDL و تریگرهای PostgreSQL توسط
  مجموعهٔ تست **اجرا نمی‌شوند**.
- **مهرهای زمانی:** همه `TIMESTAMPTZ`، نوشته‌شده در UTC از `Clock` تزریق‌شده
  (`common/config/TimeConfig`)؛ منطق روز تقویمی در سرویس‌ها به `Asia/Tehran` تبدیل می‌شود.

## ۷.۲ فهرست جدول‌ها

| جدول | موجودیت | هدف | ستون‌های کلیدی / نکات |
|---|---|---|---|
| `roles` | `Role` (`@Immutable`) | مرجع نقش | PK `id SMALLINT`، `name` یکتا، CHECK `PATIENT/DOCTOR/ADMIN` |
| `users` | `User` | هر حساب | `email` یکتا + CHECK حروف کوچک، `national_id` یکتا ۱۰ رقمی، `password_hash`، FK `role_id`، `is_active`، `failed_login_attempts`، `locked_until`، `birth_date`، `last_login_at`، `password_changed_at` |
| `refresh_tokens` | `RefreshToken` | توکن‌های تمدید هش‌شده | `token_hash` یکتا (هگز SHA-256)، `expires_at`، `revoked_at`، FK کاربر `ON DELETE CASCADE` |
| `user_preferences` | `UserPreference` | تنظیمات رابط/دسترس‌پذیری ۱:۱ | `font_size` با CHECK، `simple_mode`، `voice_enabled`، `high_contrast`، `reminder_lead_time_minutes` با CHECK ۵…۱۴۴۰ |
| `specialties` | `Specialty` | مرجع | `name` یکتا |
| `doctors` | `Doctor` | پروفایل پزشک | FK یکتای `user_id`، FK `specialty_id`، `license_number` یکتا، `verification_status` با CHECK، `verified_at`، `rejection_reason`، ستون‌های قدیمی `clinic_address/latitude/longitude`، FK `address_id`، `is_accepting_bookings`، `version` |
| `session_types` | `SessionType` | مرجع | PK `code` با CHECK `IN_PERSON/VIRTUAL/BOTH` |
| `availability_slots` | `AvailabilitySlot` | پنجره‌های قابل رزرو | `start_at < end_at`، CHECK جزئیات نوع، `EXCLUDE` بدون هم‌پوشانی برای هر پزشک وقتی باز است، `UNIQUE (id, doctor_id, start_at, end_at)` به‌عنوان هدف FK ترکیبی، `version` |
| `appointments` | `Appointment` | رزروها | FK `patient_id`، `doctor_id` (از طریق FK ترکیبی اسلات اعمال می‌شود)، `slot_id`، `start_at/end_at` کپی‌شده، CHECK `session_type_code`، CHECK `status`، ستون‌های لغو، `rescheduled_from_id`، FK `assessment_id`، `share_summary_with_doctor`، `version` |
| `booking_proposals` | `BookingProposal` | پیش‌نویس‌های صدا/متن | FK `user_id`، `assessment/doctor/slot/specialty/session_type` اختیاری، CHECK `status`، FK `appointment_id` |
| `doctor_reviews` | `DoctorReview` | نظرات بازبینی‌شده | FK ترکیبی `(appointment_id, patient_id, doctor_id)` → `appointments`، امتیاز ۱…۵، `is_approved`، `approved_by` |
| `virtual_sessions` | `VirtualSession` | یک ردیف برای هر ویزیت مجازی | `appointment_id` یکتا، CHECK وضعیت/زمان‌ها |
| `medical_documents` | `MedicalDocument` | فرادادهٔ سند | `storage_key` یکتا و ایمن از نظر مسیر، CHECK mime، اندازه ≤ ۱۰ MiB |
| `document_access_logs` | `DocumentAccessLog` | تاریخچهٔ VIEW/DOWNLOAD | فقط-افزودنی |
| `prescriptions` | `Prescription` | سربرگ نسخه | FK ترکیبی به `appointments`، CHECK وضعیت/صدور |
| `prescription_items` | `PrescriptionItem` | اقلام متن‌آزاد | FK به `prescriptions` |
| `reminders` | `Reminder` | یک یادآور برای هر نوبت | FK `user_id` (CASCADE)، FK `appointment_id` اجباری (CASCADE)، CHECK `type` = `APPOINTMENT`، CHECK `status`، `lead_time_minutes` (۵…۱۴۴۰، NULL = تنظیم کلی)، `notification_sent_at` |
| `notifications` | `Notification` | فید درون‌برنامه‌ای | CHECK `type` شامل `OTP`، `entity_type/entity_id` (بدون FK به‌صورت آگاهانه)، `is_read` |
| `ai_assessments` | `AiAssessment` | ارزیابی علائم | `symptom_text`، `recommended_specialty_id`، `is_emergency`، CHECK `engine`، `usefulness_rating` ۱…۵ |
| `audit_logs` | `AuditLog` (`@Immutable`) | تاریخچهٔ نوشته‌شده توسط تریگر | `table_name/record_id/action`، `changed_by`، `old_data/new_data` JSONB، CHECK payload |
| `provinces` | `Province` | مرجع جغرافیایی | `name` یکتا، `code` یکتا |
| `cities` | `City` | مرجع جغرافیایی | `(province_id, name)` یکتا، FK CASCADE |
| `addresses` | `Address` | آدرس ساخت‌یافتهٔ مطب | FK `city_id` با SET NULL، `district`، `district_key` (نرمال‌شده)، CHECK کد پستی، CHECK جفت lat/lng |

**جدول‌های حذف‌شده.** `V1` جدول‌های `family_contacts`، `notification_settings` و
`notification_deliveries` را می‌ساخت؛ `V8__remove_family_contacts.sql` هر سه را حذف می‌کند. `V7` نقش
`ELDERLY` را حذف و کاربرانش را به `PATIENT` منتقل می‌کند. `V14__drop_reminder_actions.sql` جدول
`reminder_actions` (تاریخچهٔ اقدام‌ها) را حذف می‌کند؛ وضعیت نهایی روی خود `reminders` می‌ماند. هیچ موجودیتی
برای آن‌ها باقی نمانده است.

## ۷.۳ نمودار ER (مدل منطقی)

فقط روابط رسم شده‌اند؛ هر ستون `*_id` ذکرشده در بالا یک FK واقعی است مگر خلافش ذکر شده باشد.

```mermaid
erDiagram
    ROLES ||--o{ USERS : "role_id"
    USERS ||--o| USER_PREFERENCES : "user_id"
    USERS ||--o{ REFRESH_TOKENS : "user_id"
    USERS ||--o| DOCTORS : "user_id"
    SPECIALTIES ||--o{ DOCTORS : "specialty_id"
    PROVINCES ||--o{ CITIES : "province_id"
    CITIES ||--o{ ADDRESSES : "city_id"
    ADDRESSES ||--o| DOCTORS : "address_id"
    SESSION_TYPES ||--o{ AVAILABILITY_SLOTS : "session_type_code"
    DOCTORS ||--o{ AVAILABILITY_SLOTS : "doctor_id"
    AVAILABILITY_SLOTS ||--o{ APPOINTMENTS : "slot_id + doctor_id + times"
    USERS ||--o{ APPOINTMENTS : "patient_id"
    APPOINTMENTS ||--o| VIRTUAL_SESSIONS : "appointment_id"
    APPOINTMENTS ||--o{ DOCTOR_REVIEWS : "appointment_id + patient + doctor"
    APPOINTMENTS ||--o| PRESCRIPTIONS : "appointment_id + patient + doctor"
    PRESCRIPTIONS ||--o{ PRESCRIPTION_ITEMS : "prescription_id"
    APPOINTMENTS ||--o{ MEDICAL_DOCUMENTS : "appointment_id"
    MEDICAL_DOCUMENTS ||--o{ DOCUMENT_ACCESS_LOGS : "document_id"
    AI_ASSESSMENTS ||--o{ APPOINTMENTS : "assessment_id (اختیاری)"
    AI_ASSESSMENTS ||--o{ BOOKING_PROPOSALS : "assessment_id (اختیاری)"
    SPECIALTIES ||--o{ AI_ASSESSMENTS : "recommended_specialty_id"
    SPECIALTIES ||--o{ BOOKING_PROPOSALS : "specialty_id (اختیاری)"
    USERS ||--o{ BOOKING_PROPOSALS : "user_id"
    DOCTORS ||--o{ BOOKING_PROPOSALS : "doctor_id (اختیاری)"
    AVAILABILITY_SLOTS ||--o{ BOOKING_PROPOSALS : "slot_id (اختیاری)"
    APPOINTMENTS ||--o| BOOKING_PROPOSALS : "appointment_id (اختیاری)"
    USERS ||--o{ REMINDERS : "user_id"
    APPOINTMENTS ||--o{ REMINDERS : "appointment_id (اختیاری)"
    USERS ||--o{ NOTIFICATIONS : "user_id"
    USERS ||--o{ AI_ASSESSMENTS : "user_id"
    USERS ||--o{ AUDIT_LOGS : "changed_by (اختیاری)"
```

## ۷.۴ نوع روابط و رفتار cascade

| رابطه | نوع | Fetch (JPA) | هنگام حذف (DB) |
|---|---|---|---|
| `User → Role` | many-to-one | LAZY | `RESTRICT` |
| `Doctor → User` | one-to-one | LAZY | `RESTRICT` |
| `Doctor → Specialty` | many-to-one | LAZY | `RESTRICT` |
| `Doctor → Address` | one-to-one، `CascadeType.ALL` + `orphanRemoval` | LAZY | `SET NULL` |
| `City → Province` | many-to-one | LAZY | `CASCADE` |
| `Address → City` | many-to-one | LAZY | `SET NULL` |
| `AvailabilitySlot → Doctor` | many-to-one | LAZY | `RESTRICT` |
| `Appointment → User (بیمار)` | many-to-one | LAZY | `RESTRICT` |
| `Appointment → Doctor` | many-to-one | LAZY | (ستون FK مستقیم ندارد؛ از طریق اسلات اعمال می‌شود) |
| `Appointment → AvailabilitySlot` | many-to-one | LAZY | `RESTRICT` (FK ترکیبی) |
| `Appointment → AiAssessment` | many-to-one | LAZY | `SET NULL` |
| `VirtualSession → Appointment` | one-to-one | LAZY | `RESTRICT` |
| `DoctorReview → Appointment/Doctor/User` | many-to-one | LAZY | `RESTRICT` از طریق FK ترکیبی |
| `Prescription → Appointment/Doctor/User` | many-to-one | LAZY | `RESTRICT` از طریق FK ترکیبی |
| `Reminder → User` | many-to-one | LAZY | `CASCADE` |
| `Reminder → Appointment` | many-to-one | LAZY | `CASCADE` |
| `Notification → User` | many-to-one | LAZY | `CASCADE` |
| `AiAssessment → User` | many-to-one | LAZY | `CASCADE` |
| `AiAssessment → Specialty` | many-to-one | LAZY | `SET NULL` |
| `BookingProposal → User` | many-to-one | LAZY | `CASCADE` |
| `BookingProposal → Doctor/Slot/Specialty/Assessment/SessionType` | many-to-one | LAZY | `SET NULL` |
| `BookingProposal → Appointment` | many-to-one | LAZY | `RESTRICT` |

**هیچ مجموعهٔ JPA وجود ندارد** (هیچ `@OneToMany`)، پس رفتار cascade تقریباً تماماً مسئلهٔ دیتابیس است؛
تنها cascade در JPA `Doctor.address` است.

## ۷.۵ محدودیت‌ها و ایندکس‌هایی که معنای کسب‌وکار دارند

| محدودیت | جدول | معنا |
|---|---|---|
| `uq_users_email`، `ck_users_email_lower` | `users` | یک حساب برای هر ایمیل، همیشه حروف کوچک |
| `uq_users_national_id`، `ck_users_national_id` | `users` | کد ملی یکتای ۱۰ رقمی |
| `ck_users_failed_logins` | `users` | شمارنده منفی نمی‌شود |
| `uq_doctors_license` | `doctors` | یک پروفایل برای هر شمارهٔ نظام پزشکی |
| `ck_doctors_coords_pair` | `doctors` | عرض و طول جغرافیایی یا هر دو تهی یا هر دو مقدار |
| `ex_slots_no_doctor_overlap` | `availability_slots` | پزشک نمی‌تواند دو پنجرهٔ **باز** هم‌پوشان داشته باشد (بازه‌های نیم‌باز) |
| `ck_slots_type_details` | `availability_slots` | `IN_PERSON` ⇒ آدرس و بدون URL؛ `VIRTUAL` ⇒ URL https و بدون آدرس؛ `BOTH` ⇒ هر دو |
| `uq_appt_active_slot` (یکتای جزئی) | `appointments` | یک نوبت فعال (`PENDING`/`CONFIRMED`) برای هر اسلات |
| `ex_appt_no_doctor_overlap`، `ex_appt_no_patient_overlap` | `appointments` | بدون رزرو دوبارهٔ پزشک یا بیمار |
| `fk_appointments_slot` (ترکیبی) | `appointments` | `start_at/end_at/doctor_id` کپی‌شده باید با اسلات برابر باشد |
| `ck_appointments_cancel` | `appointments` | `CANCELLED` ⇔ `cancelled_at` مقدار دارد |
| `ck_reminders_time_required` | `reminders` | هر یادآور زمان دارد |
| `ck_reminders_lead_time` | `reminders` | `lead_time_minutes` تهی یا بین ۵ و ۱۴۴۰ |
| `ck_notifications_type` | `notifications` | ۹ نوع مجاز |
| `uq_reviews_appt_patient_doctor` | `doctor_reviews` | یک نظر برای هر نوبت |
| `ck_reviews_approval` | `doctor_reviews` | `is_approved` ⇔ `approved_by` مقدار دارد |
| `ck_vsessions_times` | `virtual_sessions` | وضعیت و مهرهای زمانی باید هم‌خوان باشند |
| `ck_vsessions_fallback_link_pair` | `virtual_sessions` | `fallback_link_url` و `fallback_link_expires_at` یا هر دو NULL یا هر دو مقدار دارند (فقط در `V45` ردیابی‌نشده) |
| `ck_vsessions_fallback_link_url` | `virtual_sessions` | نشانی ذخیره‌شده باید با `https://` شروع شود و فضای خالی نداشته باشد؛ اعتبارسنجی دقیق میزبان در `GoogleMeetUrlValidator` است (فقط در `V45` ردیابی‌نشده) |
| `ck_audit_payload` | `audit_logs` | شکل payload برای INSERT/UPDATE/DELETE |

ایندکس‌هایی که باید بشناسید: `ix_slots_doctor_start`، `ix_appt_patient_start`، `ix_appt_doctor_start`،
`ix_reminders_user_time`، `ix_reminders_due` (جزئی، `status='CONFIRMED'`)،
`ix_reminders_due_notification` (جزئی، `CONFIRMED AND notification_sent_at IS NULL` — دقیقاً poll
زمان‌بند)، `ix_notifications_user_unread` (جزئی)، `ix_reviews_doctor_approved` (جزئی)،
`ix_addresses_city_district`.

## ۷.۶ تریگرها و رفتار سمت دیتابیس

نُه تریگر/تابع در مهاجرت‌ها زندگی می‌کنند:

| تریگر | جدول | اثر |
|---|---|---|
| `tr_reviews_require_completed` | `doctor_reviews` | درج/به‌روزرسانی فقط برای نوبت `COMPLETED` (`fn_require_completed_appointment`) |
| `tr_meddocs_require_virtual` | `medical_documents` | فقط نوبت‌های `VIRTUAL` |
| `tr_meddocs_check_uploader` | `medical_documents` | بارگذار باید بیمار یا کاربر پزشک باشد |
| `tr_vsessions_require_virtual` | `virtual_sessions` | فقط نوبت‌های `VIRTUAL` |
| `tr_appt_slot_type_match` | `appointments` | نوع نوبت باید با نوع اسلات سازگار باشد (`BOTH` هر دو را می‌پذیرد) |
| `tr_audit_appointments` | `appointments` | نوشتن `audit_logs` |
| `tr_audit_prescriptions` | `prescriptions` | نوشتن `audit_logs` |
| `tr_audit_prescription_items` | `prescription_items` | نوشتن `audit_logs` |
| `tr_audit_medical_documents` | `medical_documents` | نوشتن `audit_logs` |

این‌ها SQLSTATE `23000` را بالا می‌آورند که Spring آن را به‌صورت `DataIntegrityViolationException` ظاهر
می‌کند → advice آن را به `409 BIZ-001` تبدیل می‌کند، مگر اینکه سرویس زودتر تبدیلش کرده باشد.

تریگر audit تنظیمی را می‌خواند که `AuditService.recordActor` نوشته است:

```sql
select set_config('hamyar.user_id', :actor, true);
```

`AuditService` این دستور را فقط روی PostgreSQL صادر می‌کند (یک‌بار در هر JVM از روی dialect هیبرنیت
تشخیص داده می‌شود)، پس تست‌های H2 تحت تأثیر نیستند.

## ۷.۷ مهاجرت‌های Flyway و تناظر آن‌ها با مدل موجودیت

| نسخه | محتوا | اثر روی موجودیت‌ها |
|---|---|---|
| `V1__baseline_schema.sql` | ۲۰ جدول ERD v2 + `btree_gist`، تریگرهای نظرات/اسناد/جلسات، تریگرهای audit | پایهٔ بیشتر موجودیت‌ها |
| `V2__schema_v3.sql` | `users.locked_until/birth_date`؛ ستون‌های تأیید پزشک؛ نوع جلسهٔ `BOTH`؛ `session_type_code`، `assessment_id`، `share_summary_with_doctor` در نوبت؛ `type`/`repeat_rule` در یادآوری؛ امتیاز ارزیابی؛ `user_preferences`، `notifications`، `booking_proposals`، `refresh_tokens`؛ تریگر تطابق نوع اسلات | `User`، `Doctor`، `Appointment`، `Reminder`، `UserPreference`، `Notification`، `BookingProposal`، `RefreshToken` |
| `V3__address_and_family_verification.sql` | `provinces`، `cities`، `addresses`؛ `doctors.address_id`؛ ستون‌های `version`؛ ستون‌های تأیید مخاطب خانوادگی؛ ایندکس‌های کوئری | `Province`، `City`، `Address`، `@Version` روی `Doctor`/`AvailabilitySlot`/`Appointment` |
| `V4__reference_data.sql` | seed نقش‌ها، انواع جلسه، ۱۰ تخصص، ۳۱ استان، حدود ۱۲۰ شهر | دادهٔ مرجع |
| `V5__migrate_legacy_doctor_address.sql` | انتقال `doctors.clinic_address` به `addresses` (شهر عمداً تهی می‌ماند) | فقط داده |
| `V6__family_contact_opt_out.sql` | ستون توکن opt-out روی `family_contacts` | بعداً حذف شد |
| `V7__remove_elderly_role.sql` | کاربران `ELDERLY` → `PATIENT`، حذف ردیف نقش، به‌روزرسانی CHECK | `RoleName` |
| `V8__remove_family_contacts.sql` | حذف سه جدول خانوادگی، حذف `reminders.notify_family`، جایگزینی نوع اعلان `FAMILY_NOTIFICATION_SENT` با `OTP` | `NotificationType`، `Reminder` |
| `V9__limit_reminder_types.sql` | کاهش انواع یادآوری به `APPOINTMENT`/`PREPARATION` | `ReminderType` |
| `V10__reminder_notification_dispatch.sql` | `reminders.notification_sent_at` + ایندکس ارسال | `Reminder.notificationSentAt` |
| `V11__appointment_reminder_lead_time.sql` | `user_preferences.reminder_lead_time_minutes` (۵…۱۴۴۰، پیش‌فرض ۶۰) | `UserPreference` |
| `V12__drop_reminder_repeat_rule.sql` | حذف `repeat_rule` و CHECKهای آن | `Reminder` (وقوع واحد) |
| `V13__appointment_only_reminders.sql` | یادآور فقط برای نوبت: حذف ردیف‌های بی‌نوبت و پیش‌نویس، `appointment_id`/`remind_at` اجباری، حذف `source` و `original_text`، `status` شامل `DISMISSED`، `type` فقط `APPOINTMENT`، ستون `lead_time_minutes` | `Reminder`، `ReminderStatus`، `ReminderType` |

سه پیامد این تاریخ که هنگام خواندن کد مهم است:

1. **`V1` و `V2` مدلی را توصیف می‌کنند که مهاجرت‌های بعدی آن را برمی‌گردانند** (مخاطبان خانوادگی،
   `ELDERLY`، یادآوری دارو، قواعد تکرار، پیش‌نویس‌های هوش مصنوعی). مدل فعلی حاصل `V1`…`V13` است، نه `V1`.
2. **دادهٔ seed بخشی از قرارداد است.** `V4` تخصص‌ها را با نام و به ترتیب مشخص seed می‌کند چون
   `RuleBasedSymptomAnalyzer`، `VoiceIntentParser` و `assessment-scenarios.json` به همان نام‌ها/idها
   ارجاع می‌دهند؛ تغییر ترتیب seed سناریوهای ارزیابی را می‌شکند.
3. **`V5` عمداً `addresses.city_id` را برای آدرس‌های قدیمی تهی می‌گذارد**؛ شهر تهی یعنی پزشک در فیلترهای
   `provinceId`/`cityId` ظاهر نمی‌شود.

## ۷.۸ بررسی انحراف اسکیما

`EntityModelTest` نردهٔ محافظ سمت JPA است: `ir.ArkByte.hamyar` را برای کلاس‌های `@Entity` اسکن می‌کند و
assert می‌کند دقیقاً ۲۴ مورد وجود دارد و نام‌های `@Table` آن‌ها دقیقاً همان ۲۴ جدول مورد انتظار است.
کاری که **نمی‌کند** مقایسهٔ ستون‌ها، نوع‌ها یا محدودیت‌ها با مهاجرت‌هاست — این مقایسه فقط وقتی رخ می‌دهد
که برنامه روی PostgreSQL اجرا شود (در پیکربندی فعلی `ddl-auto` تلاش می‌کند اسکیما را `update` کند؛
فصل ۱ §۱.۶ و فصل ۱۰ را ببینید).

هیچ گام `flyway:validate` در بیلد Maven نیست و پروفایل تست Flyway را کاملاً خاموش می‌کند، پس عدم‌تطابق
بین یک فیلد موجودیت و یک ستون مهاجرت فقط در زمان اجرا روی یک PostgreSQL واقعی کشف می‌شود.

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (جدول‌های ویدیویی فعلی و مقایسهٔ `VirtualSession` با فیلدهای PRD)، ب (مهاجرت پیشنهادی فرادادهٔ ارائه‌دهنده و `enum`ها) و ج (شکاف) اضافه شد. این مهاجرت پیشنهادی اکنون `V46__multi_provider_video.sql` نام دارد و ساخته نشده است؛ `V45` فقط مهاجرت لینک جایگزین مشترک است.
- تصریح شد که `provider`، `room_name`، `meeting_url` (روی جلسه)، `provider_status`، `fallback_reason` و `failover_count` در کد فعلی وجود ندارند و `started_at`/`ended_at` وجود دارند.
- خط پایهٔ `main` (۴۳ مهاجرت ردیابی‌شده: `V1`–`V42` و `V44`؛ ۴۴ موجودیت؛ `V43` در خط پایهٔ `main` نیست و در درخت کاری یک فایل اضافهٔ ردیابی‌نشده است) و جدول‌های `V19`…`V23` مستند شد.
- **به‌روزرسانی Phase 2:** ستون‌های `fallback_link_url`/`fallback_link_expires_at` و محدودیت‌های `CHECK` مهاجرت `V45`، وضعیت دقیق `V45` (ردیابی‌نشده، commit‌نشده، اعمال‌نشده روی پایگاه‌دادهٔ عملیاتی/تولید، اجرای تاریخی در محیط جداگانهٔ موقت PostgreSQL 16 در `Stage 2.2.1`) و پیشنهاد آیندهٔ `V46` برای فرادادهٔ ارائه‌دهنده ثبت شد.
