# همراه‌یار (Hamyar) — بک‌اند

بک‌اند همراه‌یار: یادآوری‌ها، کشف پزشک و نوبت‌دهی برای بیماران، به‌صورت یک اپلیکیشن Spring Boot
(Java 25، Spring Boot 4.1.2) با PostgreSQL، Redis و SMTP.

## اجرا

```bash
# پیش‌نیاز: PostgreSQL 16 (با btree_gist)، Redis و متغیرهای محیطی در .env
./mvnw spring-boot:run
```

- مستندات API: `http://localhost:8080/swagger-ui/index.html` و سند ماشین‌خوان `http://localhost:8080/v3/api-docs`
- تست‌ها: `./mvnw test`
- بیلد: `./mvnw -DskipTests compile`

## تست‌ها

- تست‌های واحد (بدون Docker): `./mvnw test`
- تست‌های یکپارچگی PostgreSQL (با Docker و Testcontainers، بدون نیاز به متغیر محیطی):
  - همه تست‌های PG: `./scripts/run-pg-tests.sh`
  - یک کلاس مشخص: `./mvnw -Dtest=SlotAddressPostgresIntegrationTest test`
- تست‌های PG کلاس‌هایی هستند که از `AbstractPostgresIntegrationTest` ارث می‌برند. هر کلاس یک
  کانتینر `postgres:16-alpine` را با Testcontainers بالا می‌آورد و Flyway را روی آن اجرا می‌کند.
- اگر Docker در دسترس نباشد، این تست‌ها به‌صورت خودکار skip می‌شوند و شکست نمی‌خورند.
- در صورت نیاز می‌توان آدرس یک PostgreSQL بیرونی را با `HAMYAR_PG_TEST_URL` (و در صورت لزوم
  `HAMYAR_PG_TEST_USERNAME` و `HAMYAR_PG_TEST_PASSWORD`) تنظیم کرد؛ این مقادیر بر مقادیر
  کانتینر اولویت دارند.
- توجه: `@Testcontainers(disabledWithoutDocker = true)` باعث می‌شود در نبود Docker این تست‌ها حتی
  با تنظیم `HAMYAR_PG_TEST_URL` هم skip شوند. مقدار `HAMYAR_PG_TEST_URL` فقط مقادیر اتصال را در
  زمانی که کانتینر Testcontainers استفاده می‌شود بازنویسی می‌کند.

## مستندات معماری

مستندات کامل و به‌روزِ معماری بک‌اند (فارسی) از اینجا شروع می‌شود:

**[docs/backend-architecture/README.md](docs/backend-architecture/README.md)**

این مجموعه شامل نمای کلی سیستم، معماری کلی، ماژول‌ها و پکیج‌ها، لایه‌های معماری، API و endpointها،
احراز هویت و مجوز دسترسی، معماری دیتابیس، Redis و کش، ایمیل و اعلان‌ها، پیکربندی و راه‌اندازی،
جریان‌های اجرایی، وابستگی ماژول‌ها، مدیریت خطا و اعتبارسنجی، معماری تست، ارزیابی معماری و مسیر
یادگیری توسعه‌دهنده است.
