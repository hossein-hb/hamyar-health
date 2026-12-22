# ۸. معماری Redis و کش

> **راهنمای جهت‌دهی:** همهٔ توضیحات فارسی است و نام کلیدها، فرمان‌ها، کلاس‌ها و مقادیر `enum` داخل بک‌تیک قرار گرفته‌اند تا رندر راست‌به‌چپ درست بماند.

## الف) وضعیت فعلی (As-Is)

- مطابق کد فعلی، Redis فقط برای جریان‌های `OTP`/توکن احراز هویت و رجیستری `AccessTokenStore` استفاده می‌شود (`auth/otp/OtpService.java`، `auth/service/AccessTokenStore.java`، `common/security/JwtAuthenticationFilter.java`). **ماژول `video` و ویدیو از Redis استفاده نمی‌کنند**: هم‌زمانی وب‌هوک و قفل پردازش در PostgreSQL است (`jaas_webhook_events.claim_token`، `claimed_at`، `JaasWebhookRepository.claim`) و اتاق/وضعیت جلسه در دیتابیس.
- هیچ کلید `provider`/`failover`/`health` در Redis وجود ندارد و تنها کش برنامه‌ای `ActiveUserDirectory` است (کش ۳۰ ثانیه‌ای درون‌حافظه‌ای).
- **در کد فعلی وجود ندارد:** کش وضعیت سلامت ارائه‌دهنده، قفل توزیع‌شده مبتنی بر Redis برای انتخاب ارائه‌دهنده، یا هر استفادهٔ Redis در مسیر `join`/`failover`.

## ب) وضعیت هدف (To-Be) — بر اساس PRD

- نتیجهٔ `healthCheck`/`getStatus` می‌تواند برای TTL کوتاه (پیشنهاد: چند ثانیه تا یک دقیقه) کش شود تا هر درخواست منتظر بررسی شبکه نماند؛ نام کلید پیشنهادی `hamyar:video:provider-status:<provider>` است.
- **صحت انتخاب و `failover` نباید به Redis تکیه کند:** تصمیم نهایی باید در PostgreSQL (`virtual_sessions.provider`، `provider_status`، `failover_count`) ثبت و با قفل ردیف (الگوی `findByIdForUpdate`) هم‌زمانی‌امن شود؛ Redis فقط شتاب‌دهنده است و فقدان آن نباید انتخاب را نادرست کند.
- انتخاب باید هم‌زمانی‌امن و در حد امکان idempotent باشد؛ idempotency در سطح دیتابیس (قید یکتا/قفل ردیف) تضمین می‌شود، نه با `SETNX` صرف در Redis.
- هرگز `JWT`، راز امضا، `meeting token` یا اعتبارنامهٔ ارائه‌دهنده در Redis به‌عنوان وضعیت عمومی کش یا لاگ نمی‌شود.

## ج) شکاف و اقدامات لازم (Gap)

| شکاف | اقدام |
|---|---|
| نبود کش/سلامت ارائه‌دهنده | افزودن کش TTL کوتاه اختیاری برای `ProviderStatus` با امکان کار در نبود Redis |
| نبود ثبت تصمیم چند‌ارائه‌دهنده در دیتابیس | ذخیرهٔ `provider`/`provider_status`/`failover_count` روی `VirtualSession` (سند ۷ و ۱۷) |
| نبود سیاست عدم نشت راز در Redis | بازبینی کلیدها و پرهیز از ذخیرهٔ توکن‌ها/رازها |

---

## ۸.۱ نقش Redis در این بک‌اند

Redis اینجا **کش به معنای معمول نیست**. یک **ذخیره‌گاه وضعیت کوتاه‌عمر** برای سه چیز است که باید بین
درخواست‌های HTTP زنده بمانند ولی نباید ردیفی در PostgreSQL باشند:

1. کدهای یک‌بارمصرف، توکن‌هایی که به دنبالشان می‌آیند و شمارنده‌های ضدسوءاستفادهٔ جریان‌های احراز هویت؛
2. رجیستری توکن‌های دسترسی‌ای که هنوز مجاز به عمل هستند (ابطال پیش از انقضای JWT)؛
3. چیز دیگری نه — بدون نشست، بدون کش برنامه، بدون محدودسازی نرخ بیرون از جریان OTP.

پیکربندی از `application.properties` می‌آید و **مقدار پیش‌فرض ندارد**:
`spring.data.redis.host/port/password/database` ← `REDIS_HOST`، `REDIS_PORT`، `REDIS_PASSWORD`،
`REDIS_DATABASE`.

دسترسی فقط از طریق `StringRedisTemplate` است (`OtpService`، `AccessTokenStore`). بدون `RedisTemplate`
سفارشی، بدون سریالایزر Jackson، بدون `@Cacheable`، بدون انتزاع Spring Cache در کل کد. کلیدها و مقادیر
رشتهٔ ساده‌اند.

## ۸.۲ ساختار کلیدها

همهٔ کلیدها پیشوند `hamyar:` دارند.

### جریان‌های OTP (`OtpScope`)

| کلید | نویسنده | مقدار | TTL |
|---|---|---|---|
| `hamyar:auth:signup:lock:<email>` | `OtpService.sendCode` (Lua `OTP_SAVER`، `SET NX`) | **request token** همین ارسال | ۱۲۰ ثانیه (cooldown ارسال) |
| `hamyar:auth:signup:otp:<email>` | همان اسکریپت Lua | کد ۶ رقمی | ۱۲۰ ثانیه |
| `hamyar:auth:signup:token:<email>` | `OtpService.issueToken` | توکن ثبت‌نام | ۶۰۰ ثانیه |
| `hamyar:auth:signup:attempt:<email>` | `incrementAttempts` | شمارندهٔ صحیح | ۳۰۰ ثانیه از اولین شکست |
| `hamyar:auth:signup:lock:enter:<email>` | `verifyCode` پس از ۵ شکست | `"1"` | ۹۰۰ ثانیه |
| `hamyar:auth:password:lock:<email>` | مانند بالا | request token | ۱۲۰ ثانیه |
| `hamyar:auth:password:otp:<email>` | همان | کد | ۱۲۰ ثانیه |
| `hamyar:auth:password:token:<email>` | همان | توکن بازیابی | ۶۰۰ ثانیه |
| `hamyar:auth:password:attempt:<email>` | همان | شمارنده | ۳۰۰ ثانیه |
| `hamyar:auth:password:lock:enter:<email>` | همان | `"1"` | ۹۰۰ ثانیه |

این دو پیشوند همان چیزی هستند که جریان‌ها را مستقل می‌کنند: کد ثبت‌نام روی endpointهای بازیابی رمز برای
همان آدرس قابل استفاده نیست.

**کاربرد دوگانهٔ کلید `lock`.** با `SET NX PX 120000` ساخته می‌شود تا cooldown ارسال را اعمال کند و
*مقدارش* همان request tokenی است که گام ۲ باید بازگرداند. چون کلید با cooldown منقضی می‌شود، request
token حداکثر ۲ دقیقه معتبر است — همان عمر کد.

### رجیستری توکن دسترسی (`AccessTokenStore`)

| کلید | نوع | مقدار | TTL |
|---|---|---|---|
| `hamyar:auth:access:<jwt>` | رشته | `userId` | ۹۰۰ ثانیه |
| `hamyar:auth:access:user:<userId>` | مجموعه | هر JWT زندهٔ آن کاربر | ۹۰۰ ثانیه (با هر `store` تازه می‌شود) |

`store()` هر دو کلید را در یک متد می‌نویسد (دو round trip، بدون تراکنش)، `isActive()` یک `hasKey` است و
`revokeAllForUser()` اعضای مجموعه را می‌خواند، کلیدهای توکن آن‌ها را با یک `DEL` چندکلیدی حذف می‌کند و
سپس مجموعه را پاک می‌کند.

پیامدهایی که باید بدانید:

- `isActive` فقط **وجود** را بررسی می‌کند؛ `userId` ذخیره‌شده را با `sub` توکن مقایسه نمی‌کند. این ایمن
  است چون امضا قبلاً بررسی شده و رشتهٔ توکن خودِ کلید است.
- TTL مجموعه با هر ورود آن کاربر تازه می‌شود، پس مجموعه می‌تواند از توکن‌های تکی بیشتر عمر کند؛ در این
  حالت `revokeAllForUser` ممکن است کلیدهایی را حذف کند که قبلاً منقضی شده‌اند (بی‌ضرر).
- خروج یک نشست فقط توکن **تمدید** را ابطال می‌کند؛ توکن دسترسی تا انقضای ۹۰۰ ثانیه‌ای یا تا بازیابی رمز
  (که کل مجموعهٔ کاربر را ابطال می‌کند) زنده می‌ماند.

## ۸.۳ عملیات اتمیک و اسکریپت‌های Lua

سه نمونهٔ `DefaultRedisScript<Long>` در `OtpService` وجود دارد:

**`OTP_SAVER`** (فراخوانی‌شده توسط `sendCode`) — cooldown را رزرو و هر دو مقدار را اتمیک ذخیره می‌کند:

```lua
local locked = redis.call('SET', KEYS[1], ARGV[4], 'NX', 'PX', ARGV[1])
if not locked then
    return 0
end
redis.call('SET', KEYS[2], ARGV[2], 'PX', ARGV[3])
return 1
```

`KEYS[1]` = کلید قفل، `KEYS[2]` = کلید otp؛ `ARGV[1]` = میلی‌ثانیهٔ cooldown، `ARGV[2]` = کد،
`ARGV[3]` = TTL کد به میلی‌ثانیه، `ARGV[4]` = request token. برگرداندن `0` یعنی «کدی قبلاً ارسال شده»؛
سرویس سپس `TTL` را می‌خواند تا به فراخوان بگوید چقدر صبر کند و پاسخ `409 BIZ-004` می‌دهد.

در شکست ایمیل، سرویس هر دو کلید را حذف می‌کند (`redis.delete([...])`) تا کاربر بی‌درنگ دوباره تلاش کند؛
استثنا به‌صورت `503 SRV-003` دوباره پرتاب می‌شود.

**`OTP_CONSUMER`** (فراخوانی‌شده توسط `verifyCode`) — مقایسه و حذف، تا کد حتی با درخواست‌های هم‌زمان
یک‌بارمصرف بماند:

```lua
local stored_otp = redis.call('GET', KEYS[1])
if stored_otp == false then return -1
elseif stored_otp == ARGV[1] then redis.call('DEL', KEYS[1]); return 1
else return 0 end
```

`1` = تطابق (کد حذف شد)، `0` = عدم تطابق، `-1` = کدی ذخیره نشده (منقضی یا هرگز ارسال نشده).

**`TOKEN_CONSUMER`** (فراخوانی‌شده توسط `consumeToken`) — همان شکل برای توکن ثبت‌نام/بازیابی، تا گام
«ساخت حساب» یا «تعیین رمز» قابل replay نباشد. اگر چیزی جز `1` برگرداند، سرویس
`InvalidTokenException` پرتاب می‌کند و تراکنش اطراف rollback می‌شود — همین دلیل است که دو درخواست
هم‌زمان گام ۳ نمی‌توانند هر دو حساب بسازند، هرچند `requireToken` یک خواندن ساده است.

شمارندهٔ تلاش **اسکریپت Lua نیست**: `INCR` + `EXPIRE` وقتی شمارنده به ۱ می‌رسد. برای یک شمارندهٔ
per-address به‌قدر کافی اتمیک است و بدترین حالت از دست رفتن `EXPIRE` شمارنده‌ای است که تا حذف کلید در
تأیید موفق زنده می‌ماند.

## ۸.۴ راهبرد انقضا

| داده | راهبرد | چرا |
|---|---|---|
| کد OTP | TTL مطلق ۱۲۰ ثانیه | کد نباید از پیام بیشتر عمر کند |
| Cooldown ارسال / request token | TTL مطلق ۱۲۰ ثانیه، `NX` | جلوگیری از سیل ایمیل و گره زدن گام ۲ به آخرین ارسال |
| توکن ثبت‌نام/بازیابی | TTL مطلق ۶۰۰ ثانیه | کافی برای یک فرم، به‌قدر کافی کوتاه برای محدودکردن replay |
| شمارندهٔ تلاش | لغزشی از اولین شکست (۳۰۰ ثانیه) | انبوهی از حدس‌ها بلاک می‌شود، یک اشتباه تایپی جزای ابدی ندارد |
| بلاک | TTL مطلق ۹۰۰ ثانیه | برابر با مدت قفل ورود |
| توکن دسترسی | TTL برابر `exp` توکن (۹۰۰ ثانیه) | ورودی رجیستری نباید از توکن بیشتر عمر کند |

هیچ کلیدی `PERSIST` ندارد؛ هیچ چیز در Redis قرار نیست پایدار باشد. پس flush شدن Redis همه را بیرون
می‌کند و جریان‌های OTP در جریان را باطل می‌کند، اما هیچ دادهٔ کسب‌وکاری از دست نمی‌رود — توکن‌های تمدید
در PostgreSQL هستند، پس کلاینت‌ها می‌توانند بی‌صدا توکن دسترسی جدید بگیرند **فقط اگر** توکن تمدیدشان
ابطال نشده باشد (جریان تمدید به Redis نیاز ندارد). این ویژگی آگاهانه و مفید است:
`POST /auth/refresh` پس از ری‌استارت Redis هم کار می‌کند.

## ۸.۵ چه کسی با Redis حرف می‌زند و چرا

| کامپوننت | عملیات | دلیل |
|---|---|---|
| `OtpService.sendCode` | `OTP_SAVER`، `DELETE`، `GET TTL` | صدور کد + cooldown به‌صورت اتمیک، گزارش ثانیه‌های باقی‌مانده |
| `OtpService.verifyCode` | `GET`، `OTP_CONSUMER`، `INCR`/`EXPIRE`، `SET` کلید بلاک، `DELETE` شمارنده‌ها | تأیید، شمارش شکست‌ها، بلاک پس از ۵، صدور توکن |
| `OtpService.requireToken` / `consumeToken` | `GET` / `TOKEN_CONSUMER` | مجوز دادن و سوزاندن توکن گام ۳ |
| `AuthService.issueTokens` | `AccessTokenStore.store` | ثبت هر توکن دسترسی صادرشده |
| `AuthService.resetPassword` | `AccessTokenStore.revokeAllForUser` | پایان بی‌درنگ همهٔ نشست‌های دیگر |
| `JwtAuthenticationFilter` | `AccessTokenStore.isActive` | رد توکن‌های ابطال‌شده پیش از `exp` |

## ۸.۶ تنها کش واقعی: `ActiveUserDirectory`

```java
private static final Duration CACHE_TTL = Duration.ofSeconds(30);
private final Map<Long, Entry> cache = new ConcurrentHashMap<>();
```

- هدف: پرهیز از یک round trip دیتابیس در **هر** درخواست فقط برای دانستن اینکه حساب هنوز فعال است.
- کلید: `userId`؛ مقدار: `(active, expiresAt)`.
- مسیر miss: `UserRepository.existsByIdAndIsActiveTrue(userId)` و سپس ذخیره.
- `invalidate(userId)` وجود دارد اما **هرگز فراخوانی نمی‌شود** (چیزی در `AdminService.updateUserStatus` به
  آن نمی‌رسد)، پس حساب غیرفعال‌شده تا ۳۰ ثانیه می‌تواند کار کند.
- بدون حذف ورودی‌های کهنه: map با تعداد کاربران متمایزی که JVM می‌بیند رشد می‌کند و ورودی‌ها فقط
  بازنویسی می‌شوند. برای مقیاس انتظاری ناچیز است؛ برای فرایند دیرزیست با کاربران زیاد، یک map بی‌کران
  است.

هیچ کش دیگری وجود ندارد. کش سطح دوم Hibernate هم نیست (نه وابستگی `hibernate-ehcache`/`hibernate-jcache`،
نه `@Cacheable` روی موجودیت‌ها یا کوئری‌ها).

## ۸.۷ رفتار در شکست

Redis در زمان درخواست یک **وابستگی سخت** است:

- اگر Redis در دسترس نباشد، `OtpService` و `AccessTokenStore` استثنای `RedisConnectionFailureException`
  پرتاب می‌کنند. در فیلتر این اتفاق *بیرون* از هر کنترلری رخ می‌دهد، پس توسط `GlobalExceptionHandler`
  مدیریت نمی‌شود — کانتینر servlet صفحهٔ ۵۰۰ خودش را برمی‌گرداند. در سرویس‌های احراز هویت به‌صورت ۵۰۰
  `SRV-001` از طریق catch-all ظاهر می‌شود.
- هیچ fallback، هیچ کش محلی OTP و هیچ «حالت تخریب‌شده» وجود ندارد.
- هیچ health check / Actuator برای Redis نیست (بدون وابستگی `spring-boot-starter-actuator`)، پس آمادگی
  را باید از لاگ‌ها و درخواست‌های شکست‌خورده فهمید.

برای توسعهٔ محلی، Redis باید در حال اجرا باشد (پیش‌فرض `localhost:6379`، دیتابیس از `REDIS_DATABASE`) حتی
برای ثبت‌نام یک کاربر، چون هر مسیر ثبت‌نام یک OTP ذخیره می‌کند و هر توکن صادرشده ثبت می‌شود.

---

## تغییرات نسبت به نسخه قبلی

- بخش‌های راهنما، الف (عدم استفادهٔ ماژول `video` از Redis و تکیه بر PostgreSQL برای قفل/وب‌هوک)، ب (کشاختیاری `ProviderStatus` و الزام ثبت تصمیم در دیتابیس) و ج (شکاف) اضافه شد.
- تصریح شد که `idempotency` و هم‌زمانی‌امن بودن نباید فقط بر Redis تکیه کند و راز/توکن نباید کش شود.

