# Một Dockerfile cho mọi module:  docker build --build-arg SERVICE=appointment-service -t hospital-appointment-service .
# Thư viện đã tải sẵn, chỉ đọc. Trên máy dev thì trống; CI thay bằng cache của runner (build-contexts trong ci-cd.yml).
FROM scratch AS gradle-deps

FROM eclipse-temurin:21-jdk AS build
ARG SERVICE
WORKDIR /src
# Chép cả repo (đã lọc bằng .dockerignore): Gradle 9 báo lỗi nếu settings.gradle nhắc tới module không có thư mục.
COPY . .
# Test đã chạy ở job CI riêng.
# Mount thứ nhất giữ thư viện giữa các lần build trên cùng máy. GitHub Actions không giữ được nên cần mount thứ hai:
# thiếu nó thì mỗi service tải lại hàng trăm file, đủ để Maven Central chặn vì quá nhiều request (429).
RUN --mount=type=cache,target=/root/.gradle,sharing=locked --mount=type=bind,from=gradle-deps,target=/gradle-deps \
    chmod +x gradlew && GRADLE_RO_DEP_CACHE=/gradle-deps ./gradlew --no-daemon ":${SERVICE}:bootJar" \
    && cp ${SERVICE}/build/libs/*.jar /app.jar

FROM eclipse-temurin:21-jre-alpine AS runtime
LABEL org.opencontainers.image.source="https://github.com/HoangGiaBaoo/MD05_Project"
# Image nền ra chậm hơn bản vá của Alpine. CI luôn build lại tầng này, không lấy từ cache (no-cache-filters).
RUN apk upgrade --no-cache
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
WORKDIR /app
COPY --from=build /app.jar app.jar
USER app
ENV HEALTH_PORT=8080 TZ=Asia/Ho_Chi_Minh
# Dạng shell để đọc HEALTH_PORT lúc chạy: mỗi service một cổng, compose truyền vào.
HEALTHCHECK --interval=10s --timeout=3s --start-period=90s --retries=6 \
    CMD wget -qO- "http://127.0.0.1:${HEALTH_PORT}/actuator/health/readiness" >/dev/null || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
