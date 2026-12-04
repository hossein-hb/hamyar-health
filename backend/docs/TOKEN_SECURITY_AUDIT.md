# ممیزی امنیتی Token و احراز هویت — Hamyar Health Backend

> دامنه: کل چرخهٔ احراز هویت (Access Token، Refresh Token، CSRF، Cookie، Spring Security،
> CORS/Environment و یکپارچگی Frontend).
> مبنای این سند **کد واقعی مخزن** است، نه فرض دربارهٔ معماری. هر یافته با فایل و کلاس مشخص شده و
> هر ادعای «سالم است» بر اساس خواندن همان کد یا اجرای تست مربوطه است.
> تاریخ اجرا: ۲۰۲۶-۱۲-۰۵ — Spring Boot 4.1.2 / Java 25 / JJWT 0.13.0 / PostgreSQL 18 / Redis 8.

---

## ۱. خلاصهٔ اجرایی

معماری Token این پروژه از قبل بالغ بود: Access Token یک JWS امضاشده با HS256 است و علاوه بر `exp`،
در Redis ثبت می‌شود تا قابل ابطال باشد؛ Refresh Token در دیتابیس فقط به‌صورت SHA-256 ذخیره می‌شود؛
CSRF سراسری فعال است و روی همهٔ درخواست‌های تغییردهنده اعمال می‌شود؛ Cookieها `HttpOnly` هستند و
هیچ توکنی در بدنهٔ پاسخ نوشته نمی‌شود.

در این ممیزی **هیچ آسیب‌پذیری P0 (Critical) پیدا نشد**؛ یعنی مسیری برای جعل Token، ارتقای نقش یا
دسترسی به Endpoint حساس بدون مجوز وجود ندارد. اما چهار نقص واقعی در «چرخهٔ مدیریت Token» پیدا و اصلاح
شد که مهم‌ترینشان این بود: **چرخش Refresh Token اتمیک نبود** و دو درخواست هم‌زمان می‌توانستند از یک
Refresh Token دو نشست زنده بسازند، و **بازاستفاده از Refresh Token چرخیده به‌عنوان سرقت تشخیص داده
نمی‌شد**.

| سطح | تعداد | وضعیت |
|-----|-------|--------|
| P0 — Critical | ۰ | — |
| P1 — High | ۳ | هر سه اصلاح شد |
| P2 — Medium | ۲ | هر دو اصلاح شد |
| P3 — Low | ۴ | مستند شد؛ عمداً بدون تغییر (با دلیل) |

---

## ۲. معماری فعلی Token (پاسخ به پرسش ۱ گزارش)

### ۲.۱. Access Token

| ویژگی | مقدار واقعی در کد |
|-------|-------------------|
| الگوریتم | HS256 (`Jwts.SIG.HS256`) در `JwtAccessTokenIssuer.issue` |
| کلید | `hamyar.auth.jwt-secret` ← `HAMYAR_AUTH_JWT_SECRET`؛ حداقل ۳۲ بایت |
| Claims | `iss=hamyar`، `aud=hamyar-api`، `sub=userId`، `role`، `iat`، `exp` |
| عمر | `hamyar.auth.access-token-ttl` (پیش‌فرض `15m`) |
| محل نگهداری سمت سرور | `AccessTokenStore` در Redis: `hamyar:auth:access:<token>` + Set `hamyar:auth:access:user:<id>` |
| انتقال به مرورگر | Cookie با نام `hamyar_access_token`، `HttpOnly`، `Path=/` |
| انتقال برای کلاینت غیرمرورگر | `Authorization: Bearer <jwt>` (هدر بر Cookie اولویت دارد) |

اعتبارسنجی در `JwtAuthenticationFilter` سه شرط دارد و هر سه باید برقرار باشند:
۱) امضا/`exp`/`iss`/`aud` توسط JJWT، ۲) وجود توکن در Redis (`AccessTokenStore.isActive`)،
۳) فعال بودن حساب (`ActiveUserDirectory.isActive` با کش ۳۰ ثانیه‌ای).

### ۲.۲. Refresh Token

- JWS با همان کلید اما `aud=hamyar-auth` و `jti` یکتا؛ عمر `7d`.
- در دیتابیس (`refresh_tokens`) **فقط** `SHA-256(compact)` ذخیره می‌شود (`AuthService.hash`).
- چرخش: در `AuthService.refresh` ردیف قبلی `revoked_at` می‌گیرد و یک جفت تازه صادر می‌شود.
- Cookie: `hamyar_refresh_token`، `HttpOnly`، `Path=/auth` (فقط به `/auth/refresh` و `/auth/logout` می‌رسد).

### ۲.۳. CSRF

- `CookieCsrfTokenRepository.withHttpOnlyFalse()` + `CsrfTokenRequestAttributeHandler` (بدون XOR، چون
  توکن خام از `GET /auth/csrf` به Frontend داده می‌شود).
- کوکی `XSRF-TOKEN` با `Path=/`، `SameSite=Lax`، `Secure` در پروفایل `prod`.
- هدر الزامی: `X-XSRF-TOKEN`. همهٔ `POST/PUT/PATCH/DELETE` — از جمله Endpointهای عمومی مثل
  `/auth/login` و `/auth/register/send-code` — محافظت می‌شوند.
- رد شدن با `403 AUTH-011` و پیام اختصاصی CSRF از `SecurityConfig.writeAccessDenied`.

### ۲.۴. نقش‌ها

`ROLE_PATIENT` / `ROLE_DOCTOR` / `ROLE_ADMIN` روی `SimpleGrantedAuthority` از Claim `role`؛ قواعد
دسترسی با `@PreAuthorize` روی همان کنترلر (`AdminController` سطح کلاس، `AppointmentController` و
`DoctorController` سطح متد) و `anyRequest().authenticated()` به‌عنوان تور ایمنی.

---

## ۳. روش بررسی

تمام فایل‌های زیر خوانده شد (بدون حدس): `SecurityConfig`، `JwtAuthenticationFilter`، `JwtTokenSupport`،
`JwtAccessTokenIssuer`، `JwtRefreshTokenIssuer`، `JwtSecretGuard`، `ActiveUserDirectory`،
`AccessTokenStore`، `AuthCookieService`، `AuthController`، `AuthService`، `LogoutCookieAdvice`،
`OtpService`، `OtpScope`، `UserService`، `UserController`، `AdminService`، `AdminController`،
`GlobalExceptionHandler`، `ErrorCodes`، `RefreshToken`/`RefreshTokenRepository`، `User`،
`RoleName`، `RegisterRequest`، `DoctorRegisterRequest`، `OpenApiConfig`، `PasswordConfig`،
سه فایل `application*.properties`، مهاجرت `V2__schema_v3.sql` (DDL جدول `refresh_tokens`)،
به‌همراه `frontend/src/services/apiClient.ts` و `authService.ts`.

---

## ۴. یافته‌ها (پاسخ به پرسش‌های ۲ و ۳)

### F-1 — P1: چرخش Refresh Token اتمیک نبود (Race Condition)

| | |
|---|---|
| فایل | `auth/service/AuthService.java` (`refresh`) + `user/repository/RefreshTokenRepository.java` |
| علت اصلی | توالی «خواندن ردیف ← بررسی `revoked_at` ← نوشتن `revoked_at` ← صدور جفت تازه» بدون قفل؛ دو تراکنش هم‌زمان هر دو `revoked_at = null` را می‌بینند. |
| سناریو | دو تب مرورگر یا یک مهاجم که همان Refresh Cookie را به‌صورت موازی می‌فرستد: هر دو درخواست موفق می‌شوند و **دو جفت Token زنده** تولید می‌شود. |
| تأثیر | یک Refresh Token به دو نشست تبدیل می‌شود؛ در عمل می‌تواند نشستی را زنده نگه دارد که کاربر فکر می‌کند بسته شده است. تشخیص Replay هم بی‌معنا می‌شود، چون ردیف دومی وجود ندارد که Replay باشد. |
| اصلاح | `findByTokenHash` با `@Lock(PESSIMISTIC_WRITE)` و `@Query` صریح → `SELECT … FOR UPDATE`. درخواست دوم تا Commit اولی صبر می‌کند و بعد ردیف باطل‌شده را می‌بیند. |
| تست | `RefreshRotationTest` (۵ تست) + نیازمند تأیید دستی با دو `curl` موازی (بخش ۸). |

### F-2 — P1: بازاستفاده از Refresh Token چرخیده به‌عنوان سرقت شناسایی نمی‌شد

| | |
|---|---|
| فایل | `auth/service/AuthService.java` + `auth/service/RefreshTokenRevoker.java` (جدید) |
| علت اصلی | اگر توکنی قبلاً چرخیده بود، فقط `401` برمی‌گشت؛ هیچ نشانه‌ای مبنی بر «این توکن نباید دیگر دست کسی باشد» ثبت نمی‌شد. |
| سناریو | مهاجم یک Refresh Token قدیمی را از روی دستگاه قربانی کپی می‌کند. قربانی با Token تازه کار می‌کند؛ مهاجم Token قدیمی را Replay می‌کند — بدون این اصلاح فقط رد می‌شود، اما اگر مهاجم **اول** Replay کند و قربانی بعد، مهاجم صاحب نشست تازه می‌شود و قربانی هم بی‌خبر می‌ماند. |
| تأثیر | سرقت Refresh Token (که عمر ۷ روزه دارد) قابل تشخیص و مهار نبود. |
| اصلاح | پنجرهٔ مهلت `ROTATION_GRACE = 30s` برای «بازندهٔ بی‌گناه دو چرخش هم‌زمان» + پس از آن، ابطال **همهٔ** نشست‌های حساب (Refresh در DB + Access در Redis) از طریق `RefreshTokenRevoker`. این کلاس با `Propagation.REQUIRES_NEW` کار می‌کند، چون پاسخ `401` یک Exception است و تراکنش بیرونی را Rollback می‌کند؛ بدون آن، ابطال هم برگشت می‌خورد. |
| تست | `RefreshRotationTest`: سه حالت (درون مهلت، بیرون مهلت، ردیف منقضی). |

### F-3 — P1: رفتار نامشخص در قطعی Redis (Fail-Closed صریح نبود)

| | |
|---|---|
| فایل | `auth/service/AccessTokenStore.java` (`isActive`) |
| علت اصلی | `redis.hasKey(...)` بدون مدیریت خطا؛ `DataAccessException` از داخل یک Servlet Filter بیرون می‌زد و به `@RestControllerAdvice` نمی‌رسید (پاسخ HTML/500 به‌جای قرارداد خطای API). |
| سناریو | قطعی کوتاه Redis یا Restart آن هنگام درخواست‌های عادی. |
| تأثیر | پاسخ غیرقابل‌پیش‌بینی برای Frontend؛ و در بدترین حالت اگر کسی برای «رفع خطا» استثنا را می‌بلعید، حالت **Fail-Open** می‌شد و توکن‌های باطل‌شده تا ۱۵ دقیقه دوباره کار می‌کردند. |
| اصلاح | `catch (DataAccessException)` → `return false` + `log.warn` صریح: توکن رد می‌شود (Fail-Closed)، یعنی در قطعی Redis هیچ توکنی پذیرفته نمی‌شود. |
| تست | `AccessTokenStoreFailureTest` (۲ تست: قطعی Redis و توکن خالی/`null`). |

### F-4 — P2: حذف/غیرفعال‌سازی حساب، Access Tokenها را باطل نمی‌کرد

| | |
|---|---|
| فایل | `user/service/UserService.java` (`deleteAccount`) |
| علت اصلی | فقط `refreshTokenRepository.revokeAllActiveByUserId` صدا زده می‌شد؛ رجیستری Redis دست‌نخورده می‌ماند. |
| سناریو | کاربر «حذف حساب» را می‌زند، سپس همان Access Token تا ۱۵ دقیقه در رجیستری زنده است؛ حساب تنها از طریق `ActiveUserDirectory` (با کش ۳۰ ثانیه‌ای) و فقط پس از حذف ردیف `users` مسدود می‌شود. |
| تأثیر | تا ۳۰ ثانیه (شاخهٔ Soft-delete) یا بیشتر، نشستی که کاربر فکر می‌کند پایان یافته همچنان کار می‌کند. |
| اصلاح | افزودن `accessTokenStore.revokeAllForUser(userId)` در همان متد. |
| تست | پوشش موجود `UserServiceTest` (تغییر امضای سازنده) + تأیید با بررسی کد. |

### F-5 — P2: Frontend توکن‌ها را در `localStorage` نگه می‌داشت

| | |
|---|---|
| فایل | `frontend/src/services/authService.ts` |
| علت اصلی | باقی‌ماندهٔ معماری قبلی؛ `saveAuthSession` در کلیدهای `hamyar_access_token` / `hamyar_refresh_token` می‌نوشت. چون Backend دیگر توکن را در بدنه برنمی‌گرداند، مقدار نوشته‌شده یک رشتهٔ ساختگی (`'session_active'`) بود. |
| سناریو | هر XSS کوچک می‌توانست این کلیدها را بخواند؛ و هر توسعه‌دهندهٔ بعدی با دیدن این کلیدها، توکن واقعی را در همان‌جا می‌گذاشت. |
| تأثیر | امروز افشای توکن واقعی نیست، اما الگوی خطرناک و گمراه‌کننده (`getAccessToken()` مقدار جعلی برمی‌گرداند). |
| اصلاح | حذف کامل نوشتن در `localStorage`؛ نگهداری فقط در حافظه + پاک‌سازی کلیدهای قدیمی در `init()`؛ `getAccessToken()` دیگر مقدار ساختگی نمی‌سازد. |
| تست | `authService.test.ts` (۱۲ تست) و `apiClientRefresh.test.ts` (۳ تست) سبز. |

### F-6 — P3: تولید رمز پیش‌فرض Spring Security (`InMemoryUserDetailsManager`)

- **مشاهده:** در لاگ استارت‌آپ `Using generated security password: …` دیده می‌شود؛ ریشه:
  `UserDetailsServiceAutoConfiguration` چون هیچ Bean از نوع `UserDetailsService`/`AuthenticationManager`
  تعریف نشده است.
- **تأیید عملی:** این کاربر **قابل استفاده نیست**، چون زنجیرهٔ فیلتر پروژه نه `httpBasic()` دارد و نه
  `formLogin()`؛ تنها فیلتر احراز هویت، `JwtAuthenticationFilter` است. تست
  `CsrfProtectionTest.anonymousRequestIsUnauthorized` نشان می‌دهد درخواست بدون JWT معتبر `401` می‌گیرد.
- **تصمیم:** تغییر نکرد (حذف AutoConfiguration ریسک شکست استارت با نام کلاس اشتباه دارد و سودی امنیتی
  ندارد). پیشنهاد آینده: `spring.autoconfigure.exclude` با FQCN تأییدشده یا تعریف صریح یک
  `AuthenticationProvider` اختصاصی.

### F-7 — P3: غیرفعال‌سازی توسط ادمین، Refresh Tokenها را باطل نمی‌کند

- `AdminService.updateUserStatus` فقط `isActive` را عوض می‌کند. در تمام مدت غیرفعالی، هم فیلتر (کش
  ≤۳۰ ثانیه) و هم `refresh` (بررسی مستقیم `user.isActive()`) دسترسی را می‌بندند؛ پس **نشست غیرمجاز
  زنده نمی‌ماند**. تنها اثر جانبی: اگر ادمین حساب را دوباره فعال کند، Refresh Tokenهای قدیمی دوباره
  معتبر می‌شوند.
- **تصمیم:** تغییر نکرد؛ افزودن وابستگی جدید به `AdminService` قرارداد سازنده را می‌شکند و ریسک
  تغییر در بخشی که درست کار می‌کند را توجیه نمی‌کند. ثبت‌شده به‌عنوان بهبود آینده.

### F-8 — P3 (اصلاح شد): کش شدن دائمی CSRF Token در Frontend

- `apiClient.ts` مقدار را در `csrfTokenPromise` تا آخر عمر صفحه نگه می‌داشت. Backend برای هر درخواستی
  که کوکی `XSRF-TOKEN` را همراه نداشته باشد یک کوکی تازه صادر می‌کند — حتی در پاسخ `403` — پس از آن
  هدر قدیمی هرگز با کوکی جدید تطابق نداشت و تا Reload بعدی همهٔ درخواست‌های تغییردهنده
  `403 AUTH-011` می‌گرفتند. این همان «Cookie و Header متفاوت» است که در تأیید پزشک دیده شد.
- **اصلاح:** منبع واحد و معتبر توکن، کوکی `XSRF-TOKEN` است و پیش از هر درخواست تغییردهنده خوانده
  می‌شود؛ تنها Bootstrapِ در جریان (in-flight) بین درخواست‌های هم‌زمان مشترک است. در صورت
  `403 AUTH-011` و تغییر مقدار کوکی، یک Retry با مقدار جدید انجام می‌شود. سمت Backend تغییری لازم
  نبود: `CookieCsrfTokenRepository` کوکی موجود را نمی‌چرخاند و فقط وقتی کوکی نباشد یکی می‌سازد.

### F-9 — P3: چرخش CSRF Token هنگام Login انجام نمی‌شود

- با `CookieCsrfTokenRepository` و API بی‌حالت، توکن CSRF یک راز Double-Submit است و به نشست گره
  نمی‌خورد؛ نچرخیدن آن آسیب واقعی ایجاد نمی‌کند (مهاجم بدون خواندن کوکی نمی‌تواند هدر بسازد).
  **تصمیم:** مستند شد.

### F-10 — P3: مدیریت چند دستگاه

- هر Login یک ردیف مستقل در `refresh_tokens` می‌سازد (Multi-Device پشتیبانی می‌شود)، اما Endpoint
  «فهرست نشست‌ها / ابطال نشست دیگر» وجود ندارد. `logout` بدون Refresh Token همه را باطل می‌کند.
  **تصمیم:** خارج از دامنهٔ این ممیزی؛ ثبت شد.

---

## ۵. اصلاحات انجام‌شده (پاسخ به پرسش ۵)

| فایل | تغییر |
|------|--------|
| `user/repository/RefreshTokenRepository.java` | `findByTokenHash` با `@Lock(PESSIMISTIC_WRITE)` و `@Query` صریح → قفل ردیف تا پایان تراکنش |
| `auth/service/AuthService.java` | تفکیک «منقضی» از «باطل‌شده»؛ افزودن `ROTATION_GRACE` و `rejectReplayedToken`؛ تزریق `RefreshTokenRevoker` |
| `auth/service/RefreshTokenRevoker.java` | **جدید** — ابطال همهٔ نشست‌های یک حساب در تراکنش مستقل (`REQUIRES_NEW`) |
| `auth/service/AccessTokenStore.java` | `isActive` در خطای Redis صریحاً Fail-Closed + لاگ هشدار |
| `user/service/UserService.java` | ابطال Access Tokenها هنگام حذف/غیرفعال‌سازی حساب |
| `frontend/src/services/authService.ts` | حذف ذخیره‌سازی توکن در `localStorage`؛ پاک‌سازی کلیدهای قدیمی |
| `src/test/.../service/AuthServiceTest.java` | فقط افزودن Mock و آرگومان جدید سازنده |
| `src/test/.../service/UserServiceTest.java` | فقط افزودن Mock و آرگومان جدید سازنده |

فایل‌های جدید تست: `auth/service/RefreshRotationTest.java`، `auth/service/AccessTokenStoreFailureTest.java`،
`controller/CsrfProtectionTest.java`، `controller/AdminAuthorizationTest.java`،
`frontend/src/services/apiClientRefresh.test.ts`.

تغییرات مربوط به CSRF (پیام دقیق در `SecurityConfig` و `springdoc.swagger-ui.csrf.enabled`) از Session
قبلی و همچنان **uncommitted** است؛ در این ممیزی تغییری روی آن‌ها اعمال نشد.

قرارداد API تغییر نکرد: هیچ Endpoint، Status Code، Error Code یا شکل پاسخ عوض نشد. تنها رفتار قابل
مشاهده، دو حالت است: قطعی Redis حالا `401` می‌دهد (نه `500`) و Replay قدیمی Refresh Token کل نشست‌های
همان حساب را می‌بندد (`401 AUTH-002`).

---

## ۶. تست‌های اجراشده (پاسخ به پرسش‌های ۶ و ۷)

```bash
./mvnw -o test        # کل مجموعهٔ بک‌اند
npx vitest run src/services/apiClient.test.ts src/services/apiClientRefresh.test.ts src/services/authService.test.ts
```

| مجموعه | تعداد | نتیجه |
|--------|-------|--------|
| کل تست‌های بک‌اند (`./mvnw -o test`) | ۳۰۳ اجرا، ۴ skip | ۳۰۲ سبز، **۱ شکست از قبل موجود** (F-11 پایین) |
| `RefreshRotationTest` (جدید) | ۵ | سبز |
| `AccessTokenStoreFailureTest` (جدید) | ۲ | سبز |
| `CsrfProtectionTest` (جدید) | ۷ | سبز |
| `AdminAuthorizationTest` (جدید) | ۴ | سبز |
| `AuthControllerTest` | ۱۵ | سبز |
| `SecurityCorsTest` / `SecurityProdCookieTest` | ۸ / ۱ | سبز |
| `AuthServiceTest` / `UserServiceTest` / `AccessTokenStoreTest` / `JwtAuthenticationFilterTest` | ۱۶ / ۳ / ۳ / ۱ | سبز |
| Frontend (`vitest`) | ۱۷ | سبز |

پوشش موضوعی تست‌های جدید:

- **CSRF:** توکن معتبر، نبودِ کامل توکن، کوکی بدون هدر، هدر بدون کوکی، جفت معتبر از `GET /auth/csrf`،
  Logout احراز هویت‌شده بدون CSRF، تفکیک `401` از `403`.
- **چرخهٔ Refresh:** چرخش، Replay درون مهلت، Replay بیرون مهلت (ابطال همهٔ نشست‌ها)، ردیف منقضی،
  حساب غیرفعال.
- **مجوز نقش:** ادمین موفق، بیمار `403`، پزشک `403`، ناشناس `401` روی `PATCH /admin/doctors/{id}/verify`.
- **Frontend:** یک‌بار Refresh برای دو `401` هم‌زمان، شکست Refresh بدون حلقهٔ بی‌نهایت، عدم Refresh روی
  خود `/auth/*`.

### F-11 — شکست از قبل موجود و بی‌ارتباط

`DtoRulesTest.everyDtoRecordIsNamedRequestResponseOrParams` روی رکورد تودرتوی `Turn` داخل
`AssistantChatRequest` شکست می‌خورد (`Turn` به `Request/Response/Params` ختم نمی‌شود). این فایل و این
تست **در این ممیزی تغییر نکرده‌اند** (`git diff` خالی است) و شکست از قبل از این کار در مخزن وجود داشته
است. چون به امنیت Token مربوط نیست و اصلاحش یک تغییر نام در ماژول دستیار است، عمداً دست نخورد.

---

## ۷. مواردی که بررسی شد و سالم بودند (عمداً بازنویسی نشد)

- **Secret:** هیچ کلید یا رمزی در سورس نیست؛ `JwtSecretGuard` در `prod` کلید خالی، کوتاه‌تر از ۳۲ بایت و
  مقدار پیش‌فرض Compose را رد می‌کند. کلید موقت تنها در `dev` و با `log.warn` ساخته می‌شود.
- **جداسازی نوع توکن:** `aud` متفاوت (`hamyar-api` / `hamyar-auth`) + `requireIssuer` + `requireAudience`
  مانع استفادهٔ Refresh Token به‌جای Access Token (و برعکس) می‌شود؛ تست
  `AuthServiceTest.accessTokenIsNotAcceptedAsARefreshToken` آن را تأیید می‌کند.
- **Algorithm Confusion:** امضا با کلید متقارن و `verifyWith(key)` انجام می‌شود؛ `alg=none` و کلید
  عمومی جعل‌شده ممکن نیست.
- **ذخیرهٔ Refresh Token:** فقط `SHA-256`، با `uq_rt_token_hash`؛ هیچ توکن خامی در DB نیست.
- **رمز عبور:** BCrypt؛ `password_hash` هرگز در پاسخ یا Export نیست (`TestFixtures` روی نام فیلدها
  assert می‌کند).
- **ارتقای نقش در ثبت‌نام:** `RegisterRequest.isSelfServiceRole` با `@AssertTrue` هر نقشی جز `PATIENT`
  را `422` می‌کند؛ `doctor/register` نقش را از بدنه نمی‌گیرد.
- **دروازهٔ تأیید پزشک:** `PENDING/REJECTED` نمی‌تواند وارد شود و بررسی پس از تطبیق رمز انجام می‌شود تا
  وجود حساب پزشک لو نرود.
- **Lock-out:** ۵ تلاش ناموفق → قفل ۱۵ دقیقه؛ `refresh` هم قفل را دور نمی‌زند.
- **Password Change/Reset:** هر دو `refreshTokenRepository.revokeAllActiveByUserId` و
  `accessTokenStore.revokeAllForUser` را صدا می‌زنند.
- **Cookieها:** `HttpOnly` برای هر دو توکن؛ `Path` محدود برای Refresh (`/auth`)؛ `Secure` در `prod`؛
  `SameSite=Lax` (قابل تنظیم)؛ `logout` همان `Path`/`Domain` را پاک می‌کند.
- **بدنهٔ پاسخ:** هیچ توکنی در JSON نیست (`AuthSessionResponse`) و تست‌ها `accessToken`/`refreshToken`
  را `doesNotExist` بررسی می‌کنند.
- **CORS:** فقط Originهای صریح، `allowCredentials` تنها برای همان‌ها، `*` رد می‌شود، هدر
  `X-XSRF-TOKEN` مجاز است.
- **CSRF:** روی همهٔ متدهای تغییردهنده فعال؛ هیچ Endpoint حساسی مستثنی نشده و CSRF سراسری خاموش نیست.
- **تفکیک خطاها:** `401 AUTH-002` (توکن نامعتبر/غایب)، `401 AUTH-003/004` (قفل/غیرفعال)،
  `403 AUTH-011` (نقش یا CSRF). پیام‌ها هیچ داده‌ای از کاربر یا توکن افشا نمی‌کنند.

---

## ۸. موارد باقی‌مانده و نیازمند بررسی دستی (پاسخ به پرسش ۱۰)

1. **اثبات Race Condition با دو تراکنش واقعی:** اصلاح F-1 بر `SELECT … FOR UPDATE` تکیه دارد. تست
   واحد آن را در سطح منطق پوشش می‌دهد، اما یک تست هم‌زمانی واقعی روی PostgreSQL اجرا نشد، چون پروژه
   Testcontainers ندارد و اجرای تست روی دیتابیس توسعه، داده‌های محلی را دست‌کاری می‌کند. پیشنهاد:
   ```bash
   # دو درخواست موازی با همان کوکی؛ انتظار: یکی 200 و دیگری 401 AUTH-002
   ```
2. **`NearbyDoctorsPostgresIntegrationTest`** با `@EnabledIfEnvironmentVariable` گیت شده و در این اجرا
   skip شد (۴ skip). برای اجرای Integration واقعی باید متغیر محیطی مربوطه تنظیم شود.
3. **کلاس `DtoRulesTest`** (F-11) از قبل شکست می‌خورد؛ مستقل از Token است.
4. **`InMemoryUserDetailsManager`** (F-6) و **ابطال Token هنگام Suspend ادمین** (F-7) به‌عنوان بهبود
   آینده ثبت شدند.
5. **آزمون مرورگر واقعی:** در این Session سروری اجرا نشد؛ درخواست‌های HTTP واقعی (Login → فراخوانی
   محافظت‌شده → Refresh → Logout) به‌صورت دستی روی `localhost:8080` و Frontend `5173` تأیید نشده است.
   آنچه تأیید شد: تست‌های Slice با زنجیرهٔ امنیتی واقعی (`SecurityConfig` واقعی، فیلتر واقعی،
   Method Security واقعی) و Mock فقط برای سرویس‌ها.
6. **تغییرات uncommitted** هستند؛ بازبینی و Commit با تصمیم مالک مخزن است.

---

## ۹. وضعیت نهایی (پاسخ به پرسش ۹)

با اصلاحات این ممیزی، مدیریت Token از نظر امنیتی **قابل قبول** است:

- هیچ مسیری برای جعل یا سرقت نشست بدون داشتن یک Credential معتبر باقی نمانده است؛
- ابطال نشست (Logout، تغییر رمز، بازنشانی رمز، حذف حساب، تشخیص سرقت) در **هر دو** لایه (DB و Redis)
  اعمال می‌شود؛
- چرخش Refresh Token اتمیک است و Replay پس از مهلت کوتاه، کل نشست‌های حساب را می‌بندد؛
- در قطعی Redis سیستم **Fail-Closed** است؛
- CSRF، CORS، Cookieها و جداسازی نقش‌ها بدون تضعیف هیچ‌کدام حفظ شده‌اند.

نکتهٔ مهم: سبز بودن تست‌ها به‌تنهایی اثبات امنیت نیست؛ این ارزیابی بر پایهٔ خواندن کد مسیرهای واقعی،
اجرای ۳۰۳ تست بک‌اند و ۱۷ تست Frontend و بازتولید ماتریس خطاها (CSRF/نقش/توکن) است. موارد بخش ۸
تنها بخش‌هایی هستند که اثباتشان به محیط واقعی (PostgreSQL هم‌زمان، مرورگر، Inbox ایمیل) نیاز دارد.
