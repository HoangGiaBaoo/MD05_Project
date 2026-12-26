FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

# Tag 1.30 (không ghi số vá) để mỗi lần build nhận bản vá mới nhất của nhánh ổn định.
FROM nginx:1.30-alpine-slim AS runtime
LABEL org.opencontainers.image.source="https://github.com/HoangGiaBaoo/MD05_Project"
# Vá các gói của Alpine, lý do như ở Dockerfile gốc. Phần còn lại để nginx chạy được bằng user thường: file pid đặt ở /tmp,
# thư mục tạm thuộc về user nginx.
RUN apk upgrade --no-cache \
    && sed -i -e '/^user /d' -e 's|^pid .*|pid /tmp/nginx.pid;|' /etc/nginx/nginx.conf \
    && chown -R nginx:nginx /var/cache/nginx
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist /usr/share/nginx/html
USER 101
# sed ở trên không khớp vẫn báo thành công; kiểm cấu hình ngay lúc build. Phải đứng sau USER 101: chạy bằng root sẽ để lại
# /tmp/nginx.pid của root và container không lên được.
RUN nginx -t
HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=3 CMD wget -qO- http://127.0.0.1:8080/healthz >/dev/null || exit 1
