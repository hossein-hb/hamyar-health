# ۶. احراز هویت و مجوز دسترسی

## ۶.۱ مدل در یک بند

این API **بدون‌حالت** است: نه `HttpSession`، نه context امنیتی سمت سرور. فراخوان هویت خود را با یک
**JWT HS256 با عمر ۱۵ دقیقه** اثبات می‌کند. توکن توسط endpointهای احراز هویت به‌صورت کوکی `HttpOnly`
تحویل داده می‌شود (هرگز در بدنهٔ JSON)، و هم به‌صورت همان کوکی و هم به‌صورت
`Authorization: Bearer <token>` پذیرفته می‌شود. کنار امضا، فیلتر **دو چیز دیگر را در هر درخواست** بررسی
می‌کند: توکن باید هنوز در Redis ثبت باشد (`AccessTokenStore`) و حساب باید هنوز `is_active` باشد
(`ActiveUserDirectory` با کش ۳۰ ثانیه‌ای). توکن تمدید رشتهٔ تصادفی مبهمی است که **هش SHA-256** آن در
`refresh_tokens` ذخیره می‌شود، پس می‌تواند سمت سرور چرخانده و ابطال شود. کدهای یک‌بارمصرف، توکن‌های
ثبت‌نام و شمارنده‌های تلاش در Redis زندگی می‌کنند.

کلاس‌های درگیر:

| موضوع | کلاس |
|---|---|
| ساخت/اعتبارسنجی توکن | `auth/service/JwtAccessTokenIssuer` |
| رجیستری ابطال توکن | `auth/service/AccessTokenStore` |
| مدیریت کوکی | `auth/service/AuthCookieService` |
| قواعد حساب/اعتبارنامه | `auth/service/AuthService` |
| ماشین حالت OTP | `auth/otp/OtpService`، `auth/otp/OtpScope` |
| احراز هویت درخواست | `common/security/JwtAuthenticationFilter` |
| قواعد مجوز | `common/security/SecurityConfig` + `@PreAuthorize` |
| نگهبان کلید در production | `common/security/JwtSecretGuard` |
| Principal | `common/web/HamyarPrincipal` |

## ۶.۲ طراحی توکن

**توکن دسترسی** (`JwtAccessTokenIssuer`):

```
header  = base64url({"alg":"HS256","typ":"JWT"})
payload = base64url({"sub":<userId>,"role":"PATIENT|DOCTOR|ADMIN",
                     "iss":"hamyar","iat":<epochSeconds>,"exp":iat+900})
signature = base64url(HMAC-SHA256(header + "." + payload, secret))
```

اعتبارسنجی سخت‌گیرانه است و برای هر شکست `Optional.empty()` برمی‌گرداند:

1. امضا، `iss`، `aud` و `exp` را JJWT بررسی می‌کند (پس `none`، امضای جعلی، توکن منقضی و توکن با audience اشتباه رد می‌شوند)؛
2. `iat <= now + 60 s` (تحمل انحراف ساعت) در `JwtAccessTokenIssuer.verify`؛
3. `role` باید یک `RoleName` معتبر باشد.

ساخت و اعتبارسنجی با JJWT 0.13.0 (`jjwt-api` برای کامپایل، `jjwt-impl` فقط در runtime) انجام می‌شود؛
سریال/دیسریال JSON همچنان با Jackson 3 است، از طریق آداپتور `JwtTokenSupport` (ماژول `jjwt-jackson` هنوز
Jackson 2 است). کلید از `hamyar.auth.jwt-secret` می‌آید: نبودن در توسعه ⇒ کلید تصادفی ۲۵۶ بیتی برای هر
فرایند با `WARN`؛ کمتر از ۳۲ بایت ⇒ استثنا در زمان راه‌اندازی؛ در پروفایل `prod`، `JwtSecretGuard` نیز وقتی
کلید نیست یا کمتر از ۳۲ بایت است از بالا آمدن امتناع می‌کند.

**توکن تمدید**: JWT امضاشدهٔ HS256 با `sub`، `jti`، `iat`/`exp` و `aud=hamyar-auth`، ساخته‌شده با
`JwtRefreshTokenIssuer` (عمر پیش‌فرض ۷ روز، `hamyar.auth.refresh-token-ttl`)؛ فقط digest هگز SHA-256 آن در
`refresh_tokens.token_hash` (یکتا) ذخیره می‌شود. مقدار روشن فقط در کوکی‌ای که کلاینت دارد وجود دارد.

**کوکی‌ها** (`AuthCookieService`):

| کوکی | Path | HttpOnly | SameSite | `Secure` | Max-Age |
|---|---|---|---|---|---|
| `hamyar_access_token` | `/` | بله | `Lax` (`hamyar.auth.cookie-same-site`) | `false` در dev، `true` در prod | ۹۰۰ ثانیه |
| `hamyar_refresh_token` | `/` | بله | `Lax` | `false` در dev، `true` در prod | ۷ روز |

`cleared()` هر دو را با `Max-Age=0` می‌سازد. کنترلر این `ResponseCookie`ها را به‌صورت هدر `Set-Cookie`
روی پاسخ می‌گذارد (helper `withCookies`)، و در مسیر خروج علاوه بر پاسخ ۲۰۴، همان دو کوکی به پاسخ
`ErrorResponse` نیز افزوده می‌شود تا مرورگر حتی هنگام ۴۰۱ بیرون برود.

مرورگر `POST /api/auth/refresh` و `POST /api/auth/logout` را زیر پیشوند `/api` صدا می‌زند؛ Vite در توسعه
و Nginx در production این پیشوند را حذف می‌کنند و Backend مسیر `/auth/refresh` و `/auth/logout` را می‌بیند.
اگر Path کوکی تمدید `/auth` باشد، مرورگر آن را برای `/api/auth/refresh` نمی‌فرستد (بازنویسی
`proxy_cookie_path` فقط در Nginx وجود داشت و در Vite نبود) و Refresh پس از Reload با ۴۰۱ شکست می‌خورد.
به همین دلیل هر دو کوکی روی `/` تنظیم می‌شوند تا در Vite، Nginx و فراخوانی مستقیم Backend با مسیر `/auth`
یکسان کار کنند. کوکی تمدید همچنان `HttpOnly`، با `SameSite=Lax` و در production با `Secure` است و
endpointهای تمدید و خروج CSRF را بررسی می‌کنند؛ Scope گسترده‌تر فقط یعنی مرورگر آن را با درخواست‌های
هم‌مبدأ دیگر هم می‌فرستد، ولی صفحه‌های دیگر نمی‌توانند مقدارش را بخوانند. `proxy_cookie_path` از Nginx حذف شد
چون دیگر بازنویسی مسیری لازم نیست.

`GET /auth/csrf` کوکی جداگانهٔ `XSRF-TOKEN` را مقداردهی و مقدار آن را برای bootstrap به کلاینت می‌دهد.
هر درخواست تغییردهندهٔ وضعیت باید همان مقدار را در هدر `X-XSRF-TOKEN` بفرستد؛ access و refresh cookieها
همچنان `HttpOnly` هستند. React از `/api` و صفحهٔ auth از reverse proxy هم‌مبدأ استفاده می‌کنند، بنابراین
`SameSite=Lax` با جریان login، refresh و logout سازگار است؛ اعتبارسنجی CSRF همچنان حفاظت اصلی است، نه فقط SameSite.

چون API بی‌حالت است و Session نگه نمی‌دارد، `JwtAuthenticationFilter` در هر درخواست احراز هویت را دوباره
در `SecurityContext` می‌گذارد. `CsrfConfigurer` به‌طور پیش‌فرض `CsrfAuthenticationStrategy` را به
`SessionManagementFilter` می‌دهد که در هر درخواست احرازشده کوکی `XSRF-TOKEN` را پاک می‌کند؛ نتیجه این بود که
پس از Login و Reload، Logout هدر `X-XSRF-TOKEN` بدون کوکی هم‌نام می‌فرستاد و `403 AUTH-011` می‌گرفت.
`SecurityConfig` این استراتژی را با `NullAuthenticatedSessionStrategy` جایگزین کرده است تا جفت double-submit
بین Login، Refresh/Reload و Logout پایدار بماند. این تغییر هیچ بررسی CSRF را حذف نمی‌کند: نبود جفت معتبر
همچنان `403 AUTH-011` است و کوکی `XSRF-TOKEN` مثل قبل با `Path=/`، بدون `HttpOnly`، با `SameSite=Lax` و در
production با `Secure` صادر می‌شود. در Logout فقط دو کوکی نشست منقضی می‌شوند و کوکی CSRF برای Login بعدی می‌ماند.

**رجیستری Redis** (`AccessTokenStore`)، نگاه کنید به فصل ۸:
`hamyar:auth:access:<jwt>` → `userId` (TTL ۹۰۰ ثانیه) و `hamyar:auth:access:user:<userId>` → مجموعهٔ
توکن‌ها (TTL ۹۰۰ ثانیه).

## ۶.۳ ثبت‌نام (بیمار)

سه گام، هر گام با وضعیت Redis خودش.

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت
    participant AC as AuthController
    participant AS as AuthService
    participant OS as OtpService
    participant R as Redis
    participant NS as NotificationService
    participant M as SMTP
    participant DB as PostgreSQL

    Note over C,DB: گام ۱ - POST /auth/register/send-code
    C->>AC: {email}
    AC->>AS: sendRegistrationCode(request)
    AS->>DB: UserRepository.existsByEmail(email)
    alt ایمیل قبلاً ثبت شده
        AS-->>C: 409 BIZ-001
    end
    AS->>OS: sendCode(email, REGISTRATION)
    OS->>R: Lua OTP_SAVER (قفل NX PX 120s + کلید otp PX 120s)
    alt cooldown هنوز فعال
        OS-->>C: 409 BIZ-004 (ثانیه‌های باقی‌مانده)
    end
    OS->>NS: sendOtp(email, code)
    NS->>M: EmailTemplates.otp(...) از طریق EmailNotificationSender
    alt ارسال شکست خورد
        OS->>R: حذف کلید قفل + otp
        OS-->>C: 503 SRV-003
    end
    OS-->>AC: OtpTokenResponse(requestToken, message)
    AC-->>C: 200 {token}

    Note over C,DB: گام ۲ - POST /auth/register/verify-code
    C->>AC: {email, code, requestToken}
    AC->>AS: verifyRegistrationCode(request)
    AS->>OS: verifyCode(email, code, requestToken, REGISTRATION)
    OS->>R: GET lock:enter (بلاک شده؟)، GET attempt (>= 5؟)
    OS->>R: GET signup:lock:<email> باید برابر requestToken باشد
    OS->>R: Lua OTP_CONSUMER (مقایسه + حذف)
    alt عدم تطابق یا انقضا
        OS->>R: INCR attempt (TTL 300s)
        OS-->>C: 401 AUTH-002
    end
    OS->>R: DEL attempt، SET signup:token:<email> TTL 600s
    OS-->>AC: signupToken
    AC-->>C: 200 {token}

    Note over C,DB: گام ۳ - POST /auth/register
    C->>AC: RegisterRequest (+ signupToken)
    AC->>AS: register(request)
    AS->>OS: requireToken(email, signupToken, REGISTRATION)
    AS->>AS: normalizeEmail / normalizeDigits
    AS->>DB: existsByEmail، existsByNationalId
    AS->>DB: RoleRepository.findByName(PATIENT)
    AS->>AS: AuthMapper.toNewUser(passwordEncoder.encode(...))
    AS->>DB: UserRepository.save، UserPreferenceRepository.save
    AS->>AS: AuditService.recordActor(userId)
    AS->>OS: consumeToken(email, signupToken, REGISTRATION)
    AS->>DB: RefreshTokenRepository.save(sha256(random))
    AS->>R: AccessTokenStore.store(jwt, userId)
    AS-->>AC: AuthTokensResponse
    AC->>AC: authCookies.issue(tokens) + هدر Set-Cookie
    AC-->>C: 201 {user, tokenType, expiresIn} + Set-Cookie ×۲
```

ثبت‌نام پزشک همان سه گام روی `/auth/doctor/register` است، با دو تفاوت: نقش به `DOCTOR` اجبار می‌شود،
پروفایل `doctors` با `verificationStatus = PENDING` ساخته می‌شود، و **هیچ نشستی صادر نمی‌شود** (فقط
`MessageResponse`). حساب تا تأیید مدیر نمی‌تواند وارد شود (`AuthService.login` پس از بررسی رمز،
`DoctorVerificationStatus.VERIFIED` را چک می‌کند).

## ۶.۴ تأیید ایمیل با OTP

دو گام تبادل کد، مستقل از کنترلرها:

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت
    participant OS as OtpService
    participant R as Redis
    participant N as NotificationService
    participant AU as AuthService

    Note over C,AU: گام ۱ - sendCode(email, scope)
    C->>OS: POST .../send-code {email}
    OS->>R: TTL کلید قفل (cooldown باقی‌مانده؟)
    OS->>R: Lua OTP_SAVER (SET lock NX PX 120s، SET otp PX 120s)
    alt Lua مقدار ۰ برگرداند
        OS-->>C: 409 BIZ-004 با ثانیه‌های باقی‌مانده
    else ذخیره شد
        OS->>N: sendOtp(email, کد ۶ رقمی)
        alt ارسال شکست خورد
            OS->>R: DEL lock + otp
            OS-->>C: 503 SRV-003
        end
        OS-->>C: 200 {token = request token}
    end

    Note over C,AU: گام ۲ - verifyCode(email, code, requestToken, scope)
    C->>OS: POST .../verify-code {email, code, requestToken}
    OS->>R: GET lock:enter:<email> (بلاک شده؟)
    OS->>R: GET attempt:<email> (>= 5؟)
    OS->>R: GET lock:<email> باید برابر requestToken باشد
    OS->>R: Lua OTP_CONSUMER (مقایسه و حذف)
    alt -1 منقضی یا 0 عدم تطابق
        OS->>R: INCR attempt (EXPIRE 300s)
        OS-->>C: 401 AUTH-002
    else 1 تطابق
        OS->>R: DEL attempt، SET token:<email> PX 600s
        OS-->>C: 200 {token = sign-up/reset token}
        C->>AU: گام ۳ این توکن را برمی‌گرداند
        AU->>OS: consumeToken(email, token, scope) [Lua، یک‌بارمصرف]
    end
```

ماشین حالت پشت این کلیدها:

```mermaid
stateDiagram-v2
    [*] --> CodeIssued: sendCode (کلیدهای lock + otp)
    CodeIssued --> Cooldown: cooldown ارسال ۱۲۰ ثانیه، request token در کلید قفل
    Cooldown --> CodeIssued: پایان cooldown
    CodeIssued --> WrongCode: عدم تطابق verifyCode
    WrongCode --> CodeIssued: شمارندهٔ تلاش < ۵ (TTL ۳۰۰ ثانیه)
    WrongCode --> Blocked: پنجمین شکست (TTL ۹۰۰ ثانیه روی lock:enter)
    Blocked --> [*]: ۱۵ دقیقه صبر، درخواست کد جدید
    CodeIssued --> TokenIssued: تطابق verifyCode (حذف OTP، پاک‌سازی تلاش‌ها)
    TokenIssued --> Consumed: consumeToken در گام ۳ (حذف توکن)
    TokenIssued --> Expired: ۶۰۰ ثانیه
    Expired --> [*]
    Consumed --> [*]
```

قواعد کدگذاری‌شده در `OtpService`/`OtpScope`:

- یک کد برای هر آدرس در هر جریان؛ کد جدید تا ۱۲۰ ثانیه قابل درخواست نیست.
- کد ۶ رقمی است (`SecureRandom`) با TTL ۱۲۰ ثانیه.
- **request token** بازگشتی از گام ۱ به‌عنوان *مقدار* کلید قفل ارسال ذخیره می‌شود، پس با cooldown
  (۱۲۰ ثانیه) منقضی می‌شود و باید در گام ۲ دوباره ارائه شود. این کار گام ۲ را به آخرین ارسال گره
  می‌زند.
- پنج کد اشتباه در ۵ دقیقه، آدرس را ۱۵ دقیقه بلاک می‌کند.
- توکن ثبت‌نام/بازیابی TTL ده‌دقیقه‌ای دارد و در گام ۳ به‌صورت اتمیک (Lua) مصرف می‌شود.
- ثبت‌نام و بازیابی رمز **پیشوندهای کلید متفاوت** دارند (`hamyar:auth:signup:` و
  `hamyar:auth:password:`)، پس کد یک جریان روی جریان دیگر — حتی برای همان آدرس — قابل replay نیست.
- OTP هرگز لاگ نمی‌شود و هرگز در بدنهٔ پاسخ برنمی‌گردد.

## ۶.۵ ورود

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت
    participant AC as AuthController
    participant AS as AuthService
    participant DB as PostgreSQL
    participant R as Redis

    C->>AC: POST /auth/login {email, password}
    AC->>AS: login(request)
    AS->>DB: UserRepository.findByEmail(lower(email))
    alt ایمیل ناشناس
        AS-->>C: 401 AUTH-001
    end
    AS->>AS: isActive؟ در غیر این صورت 401 AUTH-004
    AS->>AS: lockedUntil > now؟ در غیر این صورت 401 AUTH-003
    AS->>AS: passwordEncoder.matches(...)
    alt رمز اشتباه
        AS->>DB: failedLoginAttempts + 1 (پنجمین => شمارنده ۰، قفل ۱۵ دقیقه)
        AS-->>C: 401 AUTH-001 یا 401 AUTH-003
    end
    AS->>DB: پروفایل پزشک VERIFIED؟ (فقط برای ROLE_DOCTOR)
    alt تأییدنشده
        AS-->>C: 401 AUTH-004
    end
    AS->>DB: بازنشانی شمارنده‌ها، lastLoginAt
    AS->>AS: AuditService.recordActor(userId)
    AS->>AS: JwtAccessTokenIssuer.issue(user, now)
    AS->>R: AccessTokenStore.store(jwt, userId)
    AS->>DB: RefreshTokenRepository.save(hash(refresh))
    AS-->>AC: AuthTokensResponse
    AC->>AC: ساخت و نوشتن هر دو کوکی
    AC-->>C: 200 {user, tokenType, expiresIn}
```

بررسی تأیید پزشک **پس از** بررسی رمز اجرا می‌شود تا مهاجم از پاسخ نفهمد آدرسی به یک پزشک تعلق دارد یا
نه.

## ۶.۶ درخواست احرازشده به API

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت
    participant F as JwtAuthenticationFilter
    participant J as JwtAccessTokenIssuer
    participant R as Redis
    participant A as ActiveUserDirectory
    participant DB as PostgreSQL
    participant S as SecurityFilterChain
    participant MS as @PreAuthorize
    participant CT as کنترلر

    C->>F: درخواست + هدر Bearer یا کوکی hamyar_access_token
    F->>F: هدر bearer بر کوکی اولویت دارد
    F->>J: verify(token, clock.instant())
    J-->>F: TokenClaims(userId, role, expiresAt) یا empty
    F->>R: AccessTokenStore.isActive(token)
    R-->>F: true / false
    F->>A: isActive(userId)
    A->>A: کش ۳۰ ثانیه‌ای برخورد کرد؟
    A->>DB: existsByIdAndIsActiveTrue (در صورت miss)
    A-->>F: true / false
    F->>F: SecurityContext = UsernamePasswordAuthenticationToken(HamyarPrincipal, ROLE_x)
    F->>S: ادامهٔ زنجیره
    S->>S: authorizeHttpRequests (فهرست عمومی، در غیر این صورت authenticated)
    S->>MS: عبارت نقش روی هندلر
    MS->>CT: فراخوانی
    CT-->>C: 200 / 201 / 204
```

معناشناسی شکست:

- توکن نبودن/نامعتبر بودن/ابطال‌شده روی مسیر محافظت‌شده → `AuthenticationEntryPoint` پاسخ
  `401 {"code":"AUTH-002"}` می‌نویسد.
- توکن معتبر با نقش نادرست → `AccessDeniedException` → `403 {"code":"AUTH-011"}`.
- فیلتر **هرگز** درخواست را قطع نمی‌کند، و همین است که endpointهای عمومی را برای کلاینتی که اتفاقاً
  کوکی کهنه می‌فرستد در دسترس نگه می‌دارد.

`ActiveUserDirectory` پاسخ «آیا این حساب فعال است؟» را **۳۰ ثانیه** در یک `ConcurrentHashMap` با
`expiresAt` برای هر ورودی کش می‌کند و `invalidate(userId)` را ارائه می‌دهد (در کد فعلی هیچ‌جا فراخوانی
نمی‌شود، چون `AdminService.updateUserStatus` مسیر دیگری است و عملاً همان ۳۰ ثانیه را صبر می‌کند).

## ۶.۷ تمدید توکن (چرخش)

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت
    participant AC as AuthController
    participant AS as AuthService
    participant DB as PostgreSQL
    participant R as Redis

    C->>AC: POST /auth/refresh (توکن بدنه یا کوکی hamyar_refresh_token)
    AC->>AC: توکن بدنه اولویت دارد؛ سپس کوکی؛ در غیر این صورت 401 AUTH-002
    AC->>AS: refresh(RefreshTokenRequest)
    AS->>DB: findByTokenHash(sha256(token))
    alt توکن ناشناس
        AS-->>C: 401 AUTH-002
    end
    AS->>AS: revokedAt != null یا expiresAt <= now؟ => 401 AUTH-002
    AS->>AS: کاربر فعال است؟ قفل است؟ => 401 AUTH-004 / AUTH-003
    AS->>DB: علامت revokedAt = now روی توکن قدیمی
    AS->>AS: صدور توکن دسترسی جدید + تمدید جدید
    AS->>R: ذخیرهٔ توکن دسترسی جدید
    AS->>DB: ذخیرهٔ هش تمدید جدید
    AS-->>AC: AuthTokensResponse
    AC->>AC: بازنویسی هر دو کوکی
    AC-->>C: 200
```

توکن تمدید قدیمی بی‌درنگ بی‌مصرف می‌شود (چرخش با تشخیص استفادهٔ مجدد در سطح «قبلاً ابطال شده»؛ ابطال
خانوادهٔ توکن وجود ندارد، پس توکن دزدیده‌وشده فقط باعث می‌شود دارندهٔ قانونی در تمدید بعدی شکست بخورد).

## ۶.۸ خروج

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت
    participant AC as AuthController
    participant AS as AuthService
    participant ADV as LogoutCookieAdvice
    participant DB as PostgreSQL

    C->>AC: POST /auth/logout (احرازشده) + توکن تمدید اختیاری
    AC->>AC: cleared = authCookies.cleared()  [همیشه]
    AC->>AC: request attribute CLEARED_COOKIES = cleared
    AC->>AC: ساخت ResponseEntity 204 با دو هدر Set-Cookie
    AC->>AS: logout(principal.id(), LogoutRequest یا null)
    alt توکن تمدید ارائه شده
        AS->>DB: findByTokenHash
        AS->>AS: token.user.id == فراخوان؟ در غیر این صورت 401 AUTH-002
        AS->>DB: ابطال همان یک توکن (اگر قبلاً ابطال نشده)
    else توکنی ارائه نشده
        AS->>DB: revokeAllActiveByUserId(فراخوان)
    end
    alt سرویس خطا داد (مثلاً 401)
        AS-->>ADV: بدنهٔ ErrorResponse از GlobalExceptionHandler
        ADV->>ADV: افزودن دو هدر Set-Cookie (Max-Age=0)
        ADV-->>C: 401 + دو کوکی پاک‌شده
    else موفق
        AC-->>C: 204 + دو کوکی پاک‌شده
    end
```

کوکی‌ها **پیش از** فراخوانی سرویس ساخته می‌شوند و در هر دو مسیر (۲۰۴ و ۴۰۱) ارسال می‌شوند، پس مرورگر
حتی وقتی توکن کهنه یا متعلق به دیگری است بیرون می‌رود. توکن دسترسی در Redis تا `exp` خود (حداکثر ۱۵
دقیقه) معتبر می‌ماند — خروج آن را ابطال نمی‌کند.

## ۶.۹ بازیابی رمز

```mermaid
sequenceDiagram
    autonumber
    participant C as کلاینت
    participant AC as AuthController
    participant AS as AuthService
    participant OS as OtpService
    participant DB as PostgreSQL
    participant R as Redis

    Note over C,R: گام ۱ - POST /auth/password/send-code
    C->>AC: {email}
    AC->>AS: sendPasswordResetCode
    AS->>DB: existsByEmail؟ در غیر این صورت 404 RES-001
    AS->>OS: sendCode(email, PASSWORD_RESET)
    OS-->>C: 200 {token} (پس از ایمیل OTP)

    Note over C,R: گام ۲ - POST /auth/password/verify-code
    C->>AC: {email, code, requestToken}
    AC->>AS: verifyPasswordResetCode
    AS->>OS: verifyCode(..., PASSWORD_RESET)
    OS-->>C: 200 {token = reset token، ۱۰ دقیقه}

    Note over C,R: گام ۳ - POST /auth/password/reset
    C->>AC: {email, token, newPassword}
    AC->>AS: resetPassword
    AS->>OS: requireToken(email, token, PASSWORD_RESET)
    AS->>DB: findByEmail
    AS->>DB: passwordHash = bcrypt(جدید)، passwordChangedAt = now، پاک‌سازی شمارنده‌ها
    AS->>AS: AuditService.recordActor(userId)
    AS->>DB: revokeAllActiveByUserId (همهٔ توکن‌های تمدید)
    AS->>R: AccessTokenStore.revokeAllForUser (همهٔ توکن‌های دسترسی زنده)
    AS->>OS: consumeToken (یک‌بارمصرف)
    AS-->>C: 200 MessageResponse
```

این تنها جریانی است که **توکن‌های دسترسی** را هم ابطال می‌کند. تفاوت آن با `PUT /users/me/password`
(`UserService.changePassword`) را ببینید که توکن‌های تمدید را ابطال می‌کند اما **نه** ورودی‌های رجیستری
Redis را — فهرست ایرادهای تأییدشده در فصل ۱۵.

## ۶.۱۰ مجوز دسترسی: قواعد، نقش‌ها و مالکیت

### قواعد سطح URL (`SecurityConfig.apiSecurity`)

| قاعده | مسیرها |
|---|---|
| `permitAll` (GET) | `/`، `/index.html` |
| `permitAll` (POST) | `/auth/register`، `/auth/doctor/register`، `/auth/register/send-code`، `/auth/register/verify-code`، `/auth/password/send-code`، `/auth/password/verify-code`، `/auth/password/reset`، `/auth/login`، `/auth/refresh` |
| `permitAll` (GET) | `/specialties`، `/locations/provinces`، `/locations/provinces/*/cities`، `/locations/cities/*/districts` |
| `permitAll` (GET) | `/doctors`، `/doctors/nearby`، `/doctors/*`، `/doctors/*/slots`، `/doctors/*/next-available`، `/doctors/*/reviews` |
| `permitAll` | `/v3/api-docs`، `/v3/api-docs.yaml`، `/v3/api-docs/**`، `/swagger-ui.html`، `/swagger-ui/**` |
| `authenticated` | `/doctors/me/**` (پیش از الگوی عمومی `/doctors/*` بررسی می‌شود) |
| `authenticated` | بقیه (`anyRequest`) |

ترتیب مهم است: `/doctors/me/**` پیش از قاعده‌های عمومی wildcard اعلان شده است، پس
`GET /doctors/me/profile` به‌طور تصادفی عمومی نمی‌شود.

### قواعد نقش (`@PreAuthorize`)

| نقش | endpointها |
|---|---|
| `ROLE_DOCTOR` (۱۱) | `GET/PUT /doctors/me/profile`، `GET /doctors/me/appointments`، پنج عملیات `/doctors/me/slots…`، `PATCH /appointments/{id}/complete`، `PUT /appointments/{id}/session/link`، `GET /doctors/me/appointments/{id}/patient-summary` |
| `ROLE_PATIENT` (۲) | `PUT /appointments/{id}/share-summary`، `POST /appointments/{id}/review` |
| `ROLE_ADMIN` (۱، سطح کلاس) | همهٔ هندلرهای `/admin/**` |

بقیه برای **هر نقش احرازشده** در دسترس است — یک پزشک می‌تواند یادآوری بسازد و یک مدیر می‌تواند نوبت
رزرو کند. برای این منابع، مالکیت محافظت می‌کند نه نقش.

### اعمال مالکیت

مالکیت همیشه بخشی از SQL است، پس id ارسالی کلاینت نمی‌تواند دامنهٔ دسترسی را باز کند:

| منبع | کوئری مقید |
|---|---|
| یادآوری | `ReminderRepository.findByIdAndUserId` |
| نوبت (هر دو طرف) | `AppointmentRepository.findByIdForParty(id, userId)` |
| نوبت (فقط بیمار) | `findByIdAndPatientId` |
| نوبت (فقط پزشک) | `findByIdAndDoctorUserId` |
| پیشنهاد | `BookingProposalRepository.findByIdAndUserId` |
| ارزیابی | `AiAssessmentRepository.findByIdAndUserId` |
| اعلان | `NotificationRepository.findByIdAndUserId` |
| نظر | `DoctorReviewRepository.findByIdAndPatientId` |
| اسلات | `AvailabilitySlotRepository.findByIdAndDoctorUserId` |
| توکن تمدید | `findByTokenHash` + `token.user.id.equals(callerId)` |

### جزئیات پیکربندی امنیت
- CSRF با `CookieCsrfTokenRepository` فعال است. `GET /auth/csrf` توکن bootstrap می‌دهد و تمام درخواست‌های
    تغییردهندهٔ وضعیت باید کوکی `XSRF-TOKEN` و هدر متناظر `X-XSRF-TOKEN` ارائه کنند. `SameSite=Lax` کاهش
    ریسک مکمل است، نه جایگزین اعتبارسنجی CSRF.
- CORS: دقیقاً یک origin مجاز (`hamyar.cors.allowed-origin`)، credentials مجاز، متدهای
    `GET/POST/PUT/PATCH/DELETE/OPTIONS`، هدرهای `Authorization, Content-Type, X-XSRF-TOKEN`،
    هدر نمایان `Location`.
  constructor در برابر `*` همراه با credentials خطا می‌دهد.
- هدرها: `frameOptions.deny()`، CSP
  `default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; frame-ancestors 'none'`
  (صفحهٔ درون‌بسته از style و script درون‌خطی استفاده می‌کند).
- `SessionCreationPolicy.STATELESS`؛ فیلتر **پیش از** `UsernamePasswordAuthenticationFilter` ثبت می‌شود و
  یک `@Bean` از `SecurityConfig` است (نه `@Component`، تا Boot آن را دوباره در زنجیرهٔ servlet ثبت نکند).
- هش رمز: `BCryptPasswordEncoder` (`common/config/PasswordConfig`) — salted، عمداً کند، با محدودیت ۷۲
  بایتی ورودی که با `@Size(max = 72)` + `@Pattern` روی DTOهای رمز رعایت می‌شود.
