# رزرو نوبت، پرداخت از کیف پول و مهلت پرداخت بیمار

این سند جریان کامل بیمار برای مشاهده تعرفه، انتخاب زمان، پیش‌نمایش و ثبت نوبت، پرداخت از کیف پول، رفتار با موجودی ناکافی، شمارش معکوس مهلت پرداخت، وضعیت‌های نوبت و اعلان انقضای مهلت را توضیح می‌دهد.

## مسیرها و دسترسی

| نقش | مسیر | صفحه | کامپوننت |
|---|---|---|---|
| `PATIENT` / `ELDERLY` | `/doctors`، `/appointments/book`، `/appointments/summary` | جستجو و نوبت‌دهی پزشکان | `frontend/src/features/appointments/DoctorBookingPage.tsx` |
| `PATIENT` / `ELDERLY` | `/appointments/{id}` | جزئیات و پرداخت نوبت | `frontend/src/features/appointments/AppointmentDetailPage.tsx` |
| `PATIENT` / `ELDERLY` | `/wallet` (با `returnAppointmentId` اختیاری) | کیف پول من | `frontend/src/features/wallet/WalletPage.tsx` |

- مسیرهای `/appointments/{id}` و `/wallet` در `protectedScreens` و `patientAllowedScreens` در `App.jsx` ثبت شده‌اند. پزشک و ادمین به داشبورد خود هدایت می‌شوند و کاربر بدون ورود به صفحه ورود می‌رود.
- گزینه «کیف پول» در منوی کناری بیمار (`AppShell.tsx`) اضافه شده است و جزئیات نوبت در گروه «برنامه روزانه من» فعال نمایش داده می‌شود.
- لینک کیف پول و نوبت‌های در انتظار پرداخت از داشبورد بیمار و برنامه روزانه در دسترس است.

## قراردادهای API تأییدشده

سرویس‌ها از `apiRequest` موجود استفاده می‌کنند:

| متد | مسیر | تابع سرویس | پاسخ مهم |
|---|---|---|---|
| `POST` | `/appointments/preview` | `appointmentService.previewAppointment` | `AppointmentPreview` شامل `doctor`، `slot`، `sessionType`، `priceAmount`، `priceCurrency` و `paymentTimeoutMinutes` |
| `POST` | `/appointments` | `appointmentService.bookAppointment` | `BookAppointmentResponse` با `id`، `status=PENDING_PAYMENT`، price snapshot و `paymentExpiresAt` |
| `GET` | `/appointments/{id}` | `appointmentService.getAppointment` | `AppointmentResponse` شامل وضعیت، قیمت snapshot و مهلت پرداخت؛ سرور نوبت‌های سررسیدشده را `EXPIRED` می‌کند |
| `PATCH` | `/appointments/{id}/cancel` | `appointmentService.cancelAppointment` | لغو نوبت؛ لغو `PENDING_PAYMENT` بدون جریمه و بدون رکورد مالی است |
| `POST` | `/payments/appointments/{id}/wallet` | `paymentService.payAppointmentFromWallet` | `PaymentResponse` با `appointmentStatus=CONFIRMED` در موفقیت؛ بدون body |
| `GET` | `/wallet` | `walletService.getWallet` | `id`، `balance`، `currency` |
| `GET` | `/wallet/transactions` | `walletService.listTransactions` | صفحه تراکنش‌ها با `content`، `page`، `size`، `totalElements`، `totalPages` |
| `GET` | `/payments/me/transactions` | `paymentService.listPatientTransactions` | تاریخچهٔ مالی نوبت‌ها و بازپرداخت‌ها: `APPOINTMENT_PAYMENT` و `APPOINTMENT_REFUND` با مبلغ، وضعیت، مقصد بازپرداخت و جریمهٔ لغو |
| `POST` | `/wallet/topup` | `walletService.topUp` | `paymentId`، `status`، `amount`، `currency`، `gatewayUrl` |
| `GET` | `/notifications` | `notificationService.list` | صفحه اعلان‌ها شامل `type`، `entityType`، `entityId` |

### خطاهای مهم پرداخت

- موجودی ناکافی: HTTP `422` با کد `BIZ-010` و پیام «موجودی کیف پول برای این برداشت کافی نیست». نوبت در `PENDING_PAYMENT` باقی می‌ماند.
- مهلت گذشته: ابتدا نوبت `EXPIRED` می‌شود و سپس HTTP `409` با کد `BIZ-004` و پیام «مهلت پرداخت این نوبت تمام شده است».
- تلاش تکراری پرداخت: HTTP `409` با کد `BIZ-004`؛ رابط کاربری با قفل ارسال و وضعیت `CONFIRMED` از ارسال دوباره جلوگیری می‌کند.
- تعرفه ثبت‌نشده برای نوع جلسه: HTTP `422` با خطای اعتبارسنجی فیلد `sessionType`؛ در UI آن نوع جلسه غیرقابل رزرو نشان داده می‌شود.
- لغو نوبت پرداخت‌نشده با `PATCH /appointments/{id}/cancel` انجام می‌شود و سرور برای `PENDING_PAYMENT` جریمه‌ای ثبت نمی‌کند. تغییر زمان نوبت `PENDING_PAYMENT` در UI ارائه نمی‌شود چون سرور آن را رد می‌کند.

## مدل مالی نوبت و بازپرداخت

- تعرفهٔ ثبت‌شدهٔ پزشک **NET** است؛ کارمزد پلتفرم بر اساس همان مبلغ محاسبه و روی آن اضافه می‌شود و بیمار **GROSS** را می‌پردازد. مثال: خالص ۲۵٬۰۰۰ تومان، کارمزد ۱۲٪ = ۳٬۰۰۰ تومان، پرداختی بیمار ۲۸٬۰۰۰ تومان.
- در `preview`، `book` و `reschedule`، سرور یک snapshot مالی کامل روی نوبت ذخیره می‌کند: `priceAmount` (GROSS)، `doctorNetAmount`، `commissionAmount`، `commissionRate` و `commissionPolicyId`. تغییر سیاست کارمزد پس از رزرو، قیمت نوبت موجود را تغییر نمی‌دهد.
- `priceAmount` در پیش‌نمایش و جزئیات نوبت همان مبلغ قابل پرداخت بیمار (GROSS) است. خلاصهٔ پرداخت نوبت علاوه بر مبلغ ناخالص، سهم خالص پزشک، کارمزد پلتفرم و نرخ کارمزد را نشان می‌دهد.
- پرداخت از کیف پول و درگاه هر دو به مبلغ کامل GROSS انجام می‌شود. `Payment.amount`، `capturedAmount` و برداشت کیف پول برابر GROSS هستند؛ سهم پزشک برابر NET و سهم پلتفرم برابر کارمزد است.
- مبنای جریمهٔ لغو، مبلغ GROSS وصول‌شدهٔ واقعی است. بازپرداخت و برگشت سهم‌ها از snapshot اصلی پرداخت و تخصیص‌ها استفاده می‌کنند و هرگز از سیاست کارمزد فعلی بازسازی نمی‌شوند.
- نوبت‌های قدیمی بدون snapshot مالی جدید قابل پرداخت نیستند و با خطای دامنه‌ای `422 BIZ-010` و پیام «این نوبت با مدل مالی قدیمی ثبت شده است و امکان پرداخت آن وجود ندارد؛ لطفاً نوبت را لغو و دوباره رزرو کنید» رد می‌شوند؛ پرداخت‌ها و تاریخچهٔ مالی قبلی دست‌نخورده می‌ماند.
- در کیف پول، بخش «تراکنش‌های نوبت و بازپرداخت» از `GET /payments/me/transactions` پر می‌شود و پرداخت نوبت و بازپرداخت لغو را جدا نشان می‌دهد. هر بازپرداخت مبلغ واقعی، وضعیت (`PENDING`، `PROCESSING`، `SUCCEEDED`، `FAILED`، `EXHAUSTED`)، مقصد (`WALLET` یا `GATEWAY`) و جریمهٔ لغو را به‌صورت جداگانه نمایش می‌دهد؛ بازپرداخت در انتظار هرگز «تکمیل‌شده» نمایش داده نمی‌شود. این endpoint فقط‌خواندنی است و از رکوردهای موجود پرداخت/بازپرداخت ساخته می‌شود، بنابراین callback تکراری رکورد تکراری نمی‌سازد.

## نمایش تعرفه و جریان رزرو

- کارت هر پزشک `inPersonFee`، `virtualFee` و `currency` را از پروفایل عمومی نمایش می‌دهد. تعرفه `null` با متن «تعرفه ثبت نشده — غیرقابل رزرو» نشان داده می‌شود.
- اگر هر دو تعرفه ثبت نشده باشند، دکمه رزرو غیرفعال است. در انتخاب نوع ویزیت، گزینه بدون تعرفه غیرفعال است و نوع پیش‌فرض فقط از بین انواع دارای تعرفه انتخاب می‌شود.
- پس از انتخاب زمان آزاد، دکمه «مشاهده پیش‌نمایش و ادامه» بدون ارسال درخواست رزرو، `POST /appointments/preview` را صدا می‌زند و پزشک، تاریخ و ساعت، نوع ویزیت، مبلغ قابل پرداخت از پاسخ پیش‌نمایش و مهلت پرداخت پس از ثبت را نمایش می‌دهد.
- دکمه «تأیید و رزرو نوبت» فقط پس از دریافت پیش‌نمایش فعال است و با قفل `useRef` و وضعیت `booking` از ثبت دوباره جلوگیری می‌کند.
- در صورت موفقیت، پاسخ سرور (شامل `status=PENDING_PAYMENT` و `paymentExpiresAt`) مبنای نمایش است و بیمار به `/appointments/{id}` هدایت می‌شود. هیچ نوبتی قبل از تأیید سرور `CONFIRMED` نمایش داده نمی‌شود.
- خطای تعارض یا غیرقابل رزرو بودن زمان با پیام سرور نمایش داده می‌شود و زمان‌های همان روز دوباره بارگذاری می‌شوند.

## مهلت پرداخت و شمارش معکوس

- شمارش معکوس در `frontend/src/features/appointments/usePaymentCountdown.ts` از `paymentExpiresAt` مطلق سرور و ساعت سیستم محاسبه می‌شود؛ هرگز از مقدار تازه ۱۵ دقیقه‌ای در بارگذاری صفحه استفاده نمی‌کند.
- با بارگذاری مجدد صفحه، تغییر تب یا بازگشت به پنجره، زمان باقی‌مانده از همان ددلاین سرور دوباره محاسبه می‌شود (`visibilitychange` و `focus`).
- هر ثانیه یک `setInterval` فعال است؛ با unmount، تغییر ددلاین یا رسیدن به صفر پاک می‌شود تا نشتی حافظه یا بازه تکراری ایجاد نشود.
- هنگام رسیدن به صفر، UI فوراً وضعیت پرداخت منقضی و غیرفعال را نشان می‌دهد و نوبت را از سرور refresh می‌کند. اگر سرور موقتاً هنوز `PENDING_PAYMENT` برگرداند، حداکثر سه تلاش با فاصله ۱٫۵ ثانیه انجام می‌شود و دکمه پرداخت غیرفعال می‌ماند؛ سرور مرجع نهایی است.
- مهلت ناموجود یا نامعتبر با هشدار «مهلت پرداخت این نوبت نامعتبر یا ناموجود است؛ امکان پرداخت وجود ندارد.» نمایش داده می‌شود و دکمه پرداخت غیرفعال است.
- ددلاین و زمان باقی‌مانده با ارقام و قالب فارسی نمایش داده می‌شوند.

## پرداخت از کیف پول و موجودی ناکافی

- در وضعیت `PENDING_PAYMENT`، مبلغ snapshot نوبت (`priceAmount` / `priceCurrency`)، مهلت پرداخت، شمارش معکوس، موجودی فعلی کیف پول و دکمه «پرداخت از کیف پول» نمایش داده می‌شود. تنها روش پرداخت نوبت در UI کیف پول است و هیچ گزینه یا صفحه درگاه پرداخت نمایش داده نمی‌شود.
- پرداخت با `POST /payments/appointments/{id}/wallet` و بدون body انجام می‌شود. قفل ارسال و غیرفعال شدن دکمه مانع درخواست تکراری است.
- پس از پاسخ موفق، جزئیات نوبت، موجودی کیف پول و تراکنش‌ها دوباره از سرور خوانده می‌شوند. پیام موفقیت فقط وقتی نمایش داده می‌شود که `GET /appointments/{id}` وضعیت `CONFIRMED` را برگرداند؛ در غیر این صورت نوبت همچنان در انتظار پرداخت می‌ماند و پیام بررسی دوباره نمایش داده می‌شود.
- در صورت خطای موجودی ناکافی (`BIZ-010`)، پیام فارسی سرور نمایش داده می‌شود و دکمه «رفتن به کیف پول و شارژ» بیمار را با `returnAppointmentId={id}` به `/wallet?returnAppointmentId={id}` می‌برد.
- در صفحه کیف پول، موجودی و تراکنش‌های اخیر از سرور نمایش داده می‌شوند. دکمه «بازگشت به نوبت» به `/appointments/{id}` برمی‌گردد و صفحه جزئیات نوبت در mount دوباره نوبت و کیف پول را از سرور می‌خواند.
- شارژ کیف پول از همان endpoint موجود `POST /wallet/topup` با مبلغ صحیح تومان استفاده می‌کند؛ سپس نشانی `gatewayUrl` برگشتی را در پس‌زمینه دنبال می‌کند. نشانی باید HTTP(S)، بدون نام کاربری/رمز و روی همین میزبان یا مبدأ API باشد؛ در غیر این صورت درخواست ارسال نمی‌شود. هیچ جزئیات یا انتخاب درگاه پرداخت در UI نوبت یا کیف پول نمایش داده نمی‌شود.
- پاسخ عمومی callback به‌تنهایی موفقیت شارژ محسوب نمی‌شود. پس از callback، سرویس `GET /payments/{paymentId}` را می‌خواند و فقط وقتی وضعیت پرداخت `APPROVED` و هدف `WALLET_TOP_UP` باشد، موجودی و تراکنش‌ها را دوباره از سرور بارگذاری می‌کند و پیام موفقیت را نشان می‌دهد. در غیر این صورت خطای «شارژ کیف پول توسط سرور تأیید نشد» نمایش داده می‌شود و موجودی قبلی حفظ می‌شود.
- شارژ کیف پول فقط کیف پول را شارژ می‌کند و هیچ نوبتی را تأیید نمی‌کند؛ تأیید نوبت فقط با `POST /payments/appointments/{id}/wallet` انجام می‌شود.
- اگر مهلت پرداخت در حین شارژ کیف پول گذشته باشد، پس از بازگشت به صفحه نوبت وضعیت `EXPIRED` از سرور نمایش داده می‌شود، دکمه پرداخت وجود ندارد و هیچ درخواست پرداختی ارسال نمی‌شود.

### محدودیت‌های Mock Gateway و الزامات درگاه واقعی

- درگاه فعلی `MockPaymentGateway` یک شبیه‌سازی بدون تماس شبکه‌ای است و برای محیط توسعه/آزمون است؛ آماده تولید نیست. `gatewayUrl` به callback داخلی `/payments/callback` اشاره می‌کند و فقط `authority` ذخیره‌شده را بررسی می‌کند. هیچ پول واقعی جابه‌جا نمی‌شود و refund نیز شبیه‌سازی‌شده است.
- برای درگاه واقعی باید adapter سرور برای initiate/verify/refund، تأیید امضای callback/webhook، idempotency و retry، مدیریت refund دیررس، محدودیت‌های PCI و عدم ذخیره اطلاعات کارت، و جریان redirect/return با دامنه و CORS مشخص اضافه شود. UI فعلی عمداً فقط کیف پول را برای پرداخت نوبت نشان می‌دهد و گزینه درگاه Mock را نمایش نمی‌دهد.

## وضعیت‌های نوبت و لغو

- `PENDING_PAYMENT`: نمایش مهلت، شمارش معکوس، پرداخت از کیف پول و امکان لغو بدون جریمه با دیالوگ تأیید.
- `CONFIRMED`: نمایش تأیید نوبت و جزئیات عادی؛ نوبت‌های تاریخی تأییدشده حتی بدون price snapshot (قیمت `null`) بدون خطا نمایش داده می‌شوند و دکمه پرداخت ندارند.
- `EXPIRED`: نمایش پیام پایان مهلت و آزاد شدن زمان برای رزرو دوباره؛ بدون اقدام پرداخت.
- `CANCELLED`: نمایش پیام لغو و نبود اقدام پرداخت.
- `COMPLETED` و `PENDING`: پیام وضعیت مناسب و بدون اقدام پرداخت؛ در برنامه روزانه تغییر زمان برای `PENDING_PAYMENT` و وضعیت‌های پایان‌یافته نمایش داده نمی‌شود و لغو برای `PENDING_PAYMENT` در دسترس است.

## اعلان انقضای مهلت پرداخت

- نوع `APPOINTMENT_PAYMENT_EXPIRED` به `notificationService.ts` اضافه شد و در `NotificationsPage.tsx` با برچسب «پایان مهلت پرداخت» و رنگ خطا نمایش داده می‌شود.
- متن عنوان و متن پیام از سرور نمایش داده می‌شوند و UI هیچ جزئیات مالی اضافه‌ای نمی‌سازد.
- برای اعلان‌های دارای `entityType=APPOINTMENT` و `entityId`، کلیک روی اعلان پس از علامت‌گذاری خوانده‌شده بیمار را به `/appointments/{entityId}` می‌برد. رفتار قبلی اعلان‌های تیکت حفظ شده است.

## تست‌ها

- `frontend/src/features/appointments/usePaymentCountdown.test.tsx`: محاسبه از ددلاین مطلق، عدم ریست با remount، رسیدن به صفر و فراخوانی یک‌بار `onExpire`، ورودی نامعتبر/خالی و پاک‌سازی/عدم تکرار بازه.
- `frontend/src/features/appointments/DoctorBookingPage.test.tsx`: نمایش تعرفه‌ها، تعرفه ثبت‌نشده، غیرفعال بودن گزینه بدون تعرفه، پیش‌نمایش با قیمت سرور، رزرو با `PENDING_PAYMENT` و هدایت به جزئیات، خطای پیش‌نمایش/تعارض رزرو و جلوگیری از ثبت دوباره.
- `frontend/src/features/appointments/AppointmentDetailPage.test.tsx`: نمایش قیمت/موجودی/مهلت، پرداخت موفق و refresh تأییدشده، عدم تأیید خوش‌بینانه، موجودی ناکافی و هدایت با `returnAppointmentId`، refresh پس از بازگشت، جلوگیری از پرداخت تکراری، مهلت نامعتبر، صفر شدن شمارش و refresh محدود، لغو بدون جریمه و وضعیت‌های `CONFIRMED` تاریخی/`EXPIRED`/`CANCELLED`.
- `frontend/src/features/wallet/WalletPage.test.tsx`: نمایش موجودی و تراکنش‌ها، شارژ با API موجود و به‌روزرسانی موجودی، اعتبارسنجی مبلغ، رد شارژ تأییدنشده پس از callback، رد نشانی درگاه روی میزبان دیگر، نمایش پرداخت نوبت و بازپرداخت لغو با وضعیت/مقصد/جریمهٔ جداگانه و بازگشت به نوبت با شناسه حفظ‌شده.
- `frontend/src/features/notifications/NotificationsPage.test.tsx`: نمایش و ناوبری اعلان `APPOINTMENT_PAYMENT_EXPIRED` به نوبت صحیح در کنار رفتار قبلی تیکت.
- `frontend/src/App.test.tsx`: دسترسی مستقیم بیمار به `/appointments/{id}`، مسیر `/wallet` با `returnAppointmentId` و بازگشت به نوبت، و هدایت پزشک از `/wallet` بدون فراخوانی API بیمار.

## تصاویر بازبینی بصری (Stage 9)

تصاویر واقعی مرورگر در `frontend/test-artifacts/stage9/` ذخیره شده‌اند. نمونه‌های کلیدی:

- تعرفه پزشک: `01-doctor-pricing-desktop.png`، `03-doctor-pricing-mobile.png`
- فهرست پزشکان و پیش‌نمایش: `05-booking-list-desktop.png`، `10-booking-preview-desktop.png`، `12-booking-preview-mobile.png`
- نوبت در انتظار پرداخت و موجودی ناکافی: `13-appointment-pending-desktop.png`، `15-appointment-pending-mobile.png`، `16-appointment-insufficient-desktop.png`
- کیف پول و شارژ: `18-wallet-desktop.png`، `20-wallet-mobile.png`، `21-wallet-topup-success-desktop.png`
- تأیید، انقضا، لغو و نوبت تاریخی: `23-appointment-confirmed-desktop.png`، `28-appointment-expired-desktop.png`، `30-appointment-expired-mobile.png`، `33-cancel-dialog-desktop.png`، `35-appointment-cancelled-desktop.png`، `37-legacy-confirmed-desktop.png`
- اعلان انقضا: `31-notifications-desktop.png`، `32-notifications-mobile.png`
