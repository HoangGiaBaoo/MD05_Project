#!/usr/bin/env bash
# Kiểm hệ thống từ cửa vào, như một client thật. CHỈ ĐỌC, không để lại dữ liệu.
#   ./smoke-test.sh [http://dia-chi]
# Thêm service mới thì thêm một dòng expect cho nó.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
BASE="${1:-http://localhost}"
env_of() { sed -n "s/^$1=//p" .env 2>/dev/null | head -1; }
# Trên server dùng một tài khoản riêng, email không công bố: tài khoản demo thì ai cũng biết, gõ sai 5 lần là khóa được nó và mọi
# lần triển khai đều đỏ. Không khai trong .env (máy dev) thì dùng tài khoản demo.
SMOKE_EMAIL="$(env_of SMOKE_EMAIL)"; SMOKE_EMAIL="${SMOKE_EMAIL:-benhnhan01@example.com}"
SMOKE_PASSWORD="$(env_of SMOKE_PASSWORD)"; SMOKE_PASSWORD="${SMOKE_PASSWORD:-$(env_of DEMO_PASSWORD)}"
FAILED=0
# Thử lại khi gặp 5xx hoặc quá giờ: một lần trục trặc thoáng qua không đáng để lùi cả bản. Lỗi thật thì thử lại vẫn lỗi.
CURL=(curl -s -m 10 --retry 2 --retry-delay 3 --retry-connrefused)

expect() {   # expect <mã mong đợi> <mô tả> <đường dẫn> [tham số curl...]
  local want="$1" name="$2" path="$3" got; shift 3
  got="$("${CURL[@]}" -o /dev/null -w '%{http_code}' "$@" "$BASE$path")"
  if [ "$got" = "$want" ]; then echo "  OK   $name ($got)"; else echo "  HỎNG $name: mong $want, nhận $got"; FAILED=1; fi
}

# Mật khẩu đi qua stdin để không hiện trong danh sách tiến trình.
TOKEN="$(printf '{"email":"%s","password":"%s"}' "$SMOKE_EMAIL" "$SMOKE_PASSWORD" \
  | "${CURL[@]}" -H 'Content-Type: application/json' --data-binary @- "$BASE/api/v1/auth/login" \
  | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
if [ -n "$TOKEN" ]; then echo "  OK   đăng nhập"; else echo "  HỎNG đăng nhập"; FAILED=1; fi
AUTH=(-H "Authorization: Bearer $TOKEN")

expect 200 "web: trang đăng nhập"         "/login"
expect 200 "identity: tôi là ai"          "/api/v1/users/me"       "${AUTH[@]}"
# Hồ sơ do event tạo ra (identity → Kafka → patient). Lần đầu có patient-service thì chờ nó đọc xong các event cũ.
for _ in $(seq 10); do
  [ "$("${CURL[@]}" -o /dev/null -w '%{http_code}' "${AUTH[@]}" "$BASE/api/v1/patients/me")" = 404 ] || break
  sleep 3
done
expect 200 "patient: hồ sơ của tôi"       "/api/v1/patients/me"    "${AUTH[@]}"
expect 200 "doctor: danh sách bác sĩ"     "/api/v1/doctors?size=1" "${AUTH[@]}"
# Đi qua hai service: appointment hỏi doctor. Hỏng địa chỉ hoặc token nội bộ thì lộ ra ở đây.
DOCTOR_ID="$("${CURL[@]}" "${AUTH[@]}" "$BASE/api/v1/doctors?size=1" | sed -n 's/.*"items":\[{"id":"\([^"]*\)".*/\1/p')"
expect 200 "appointment: khung giờ trống" "/api/v1/appointments/available-slots?doctorId=$DOCTOR_ID&date=$(TZ=Asia/Ho_Chi_Minh date -d tomorrow +%F)" "${AUTH[@]}"
expect 200 "appointment: lịch hẹn của tôi" "/api/v1/appointments?size=1" "${AUTH[@]}"
expect 200 "examination: kết quả của tôi"  "/api/v1/examinations?size=1" "${AUTH[@]}"
expect 200 "billing: bảng giá"             "/api/v1/service-prices" "${AUTH[@]}"
expect 200 "billing: hóa đơn của tôi"      "/api/v1/invoices?size=1" "${AUTH[@]}"
expect 200 "notification: thông báo của tôi" "/api/v1/notifications?size=1" "${AUTH[@]}"
expect 401 "không token thì bị chặn"      "/api/v1/users/me"
expect 403 "sai vai trò thì bị chặn"      "/api/v1/users"          "${AUTH[@]}"
expect 404 "/internal không lộ ra ngoài"  "/internal/users"        "${AUTH[@]}"
expect 404 "/actuator không lộ ra ngoài"  "/actuator/prometheus"   "${AUTH[@]}"
exit "$FAILED"
