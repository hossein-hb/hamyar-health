
# syntax=docker/dockerfile:1

FROM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /workspace

# ابتدا فقط فایل Maven برای استفادهٔ بهتر از Cache
COPY backend/pom.xml ./pom.xml

# نگهداری وابستگی‌های Maven در Cache بین Buildها
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B dependency:go-offline

# سپس کپی سورس
COPY backend/src ./src

# ساخت JAR
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -DskipTests package

# Runtime
FROM eclipse-temurin:25-jre-alpine AS runtime

WORKDIR /app

COPY --from=build /workspace/target/*.jar /app/app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
