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
# Tách jar thành từng tầng. Thư viện (100 MB) giống nhau giữa các bản và giữa các service nên server chỉ lưu một lần; mỗi bản mới
# chỉ thêm phần code. Đặt lại ngày sửa file vì ngày cũng nằm trong mã băm của tầng: khác ngày là thành tầng khác.
RUN java -Djarmode=tools -jar /app.jar extract --layers --destination /layers && find /layers -exec touch -hd @0 {} +

FROM eclipse-temurin:21-jre-alpine AS runtime
LABEL org.opencontainers.image.source="https://github.com/HoangGiaBaoo/MD05_Project"
# Thư viện nằm ngay trên image nền, trước mọi lệnh RUN: Docker bung mỗi tầng chồng lên tầng dưới, tầng dưới khác nhau là phải bung lại
# cả 100 MB cho từng image. Cũng vì vậy mà WORKDIR (tạo thư mục với ngày hiện tại) đứng sau.
COPY --from=build /layers/dependencies/ /app/
# Image nền ra chậm hơn bản vá của Alpine. CI luôn build lại tầng này, không lấy từ cache (no-cache-filters).
RUN apk upgrade --no-cache
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
WORKDIR /app
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./
USER app
ENV HEALTH_PORT=8080 TZ=Asia/Ho_Chi_Minh
# Dạng shell để đọc HEALTH_PORT lúc chạy: mỗi service một cổng, compose truyền vào.
# start-period dài vì server chỉ có 2 vCPU mà mọi service khởi động cùng lúc: đo được 101 giây với 5 service. Hết hạn sớm là deploy.sh lùi oan
# một bản tốt. Service lên nhanh vẫn được nhận ngay, không phải chờ hết hạn.
HEALTHCHECK --interval=10s --timeout=3s --start-period=180s --retries=6 \
    CMD wget -qO- "http://127.0.0.1:${HEALTH_PORT}/actuator/health/readiness" >/dev/null || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
