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

## مستندات معماری

مستندات کامل و به‌روزِ معماری بک‌اند (فارسی) از اینجا شروع می‌شود:

**[docs/backend-architecture/README.md](docs/backend-architecture/README.md)**

این مجموعه شامل نمای کلی سیستم، معماری کلی، ماژول‌ها و پکیج‌ها، لایه‌های معماری، API و endpointها،
احراز هویت و مجوز دسترسی، معماری دیتابیس، Redis و کش، ایمیل و اعلان‌ها، پیکربندی و راه‌اندازی،
جریان‌های اجرایی، وابستگی ماژول‌ها، مدیریت خطا و اعتبارسنجی، معماری تست، ارزیابی معماری و مسیر
یادگیری توسعه‌دهنده است.
