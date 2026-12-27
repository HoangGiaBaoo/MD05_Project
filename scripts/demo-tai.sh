#!/usr/bin/env bash
# Tạo tải cho kịch bản demo 3 và 4: xem Grafana đổi số, rồi tìm một request trên Kibana.
#   DEMO_PASSWORD=... bash scripts/demo-tai.sh http://<server>      không có DEMO_PASSWORD thì đọc từ .env
# 200 request xem lịch trong khoảng nửa phút, rồi 5 lần hai bệnh nhân cùng đặt một khung giờ. Lịch đặt xong được hủy ngay.
set -euo pipefail
BASE="${1:-http://localhost:8080}"
PASSWORD="${DEMO_PASSWORD:-$(sed -n 's/^DEMO_PASSWORD=//p' .env 2>/dev/null || true)}"
[ -n "$PASSWORD" ] || { echo "Thiếu DEMO_PASSWORD"; exit 1; }
field() { sed -n "s/.*\"$1\":\"\([^\"]*\)\".*/\1/p" | head -1; }

login() {     # mật khẩu đi qua stdin để không hiện trong danh sách tiến trình
  printf '{"email":"%s","password":"%s"}' "$1" "$PASSWORD" \
    | curl -sS -m 10 -H 'Content-Type: application/json' --data-binary @- "$BASE/api/v1/auth/login" | field accessToken
}
A="$(login benhnhan01@example.com)"; B="$(login benhnhan02@example.com)"
[ -n "$A" ] && [ -n "$B" ] || { echo "Không đăng nhập được tài khoản demo"; exit 1; }
api() { curl -sS -m 30 -H "Authorization: Bearer $1" "${@:3}" "$BASE/api/v1/$2"; }

DOCTOR="$(api "$A" 'doctors?size=1' | sed 's/.*"items":\[{"id":"\([^"]*\)".*/\1/')"
slots_on() { api "$A" "appointments/available-slots?doctorId=$DOCTOR&date=$1" | grep -o '"startAt":"[^"]*"' | cut -d'"' -f4 || true; }

echo "200 request xem lịch…"
for _ in $(seq 20); do
  for path in 'doctors?size=5' 'specialties' 'appointments?size=5' 'invoices?size=5' 'notifications?size=5'; do
    api "$A" "$path" -o /dev/null & api "$B" "$path" -o /dev/null &
  done
  wait; sleep 1
done

# Tìm ngày gần nhất còn từ 5 khung giờ trống, tính từ ngày kia để còn hủy được (BR-06).
for day in $(seq 2 14); do
  mapfile -t SLOTS < <(slots_on "$(TZ=Asia/Ho_Chi_Minh date -d "+$day day" +%F)")
  [ "${#SLOTS[@]}" -ge 5 ] && break
done
[ "${#SLOTS[@]}" -ge 5 ] || { echo "Bác sĩ không còn đủ khung giờ trống trong 14 ngày tới"; exit 1; }

run="demo-$(date +%s)"
book() {      # book <token> <khung giờ> <mã truy vết> → mã HTTP và id lịch hẹn
  api "$1" appointments -w ' %{http_code}' -H "X-Correlation-Id: $3" -H "Idempotency-Key: $3" -H 'Content-Type: application/json' \
    -d "{\"doctorId\":\"$DOCTOR\",\"startAt\":\"$2\"}" | sed 's/.*"data":{"id":"\([^"]*\)".* \([0-9]*\)$/\2 \1/; s/^{.* \([0-9]*\)$/\1/'
}
OUT="$(mktemp -d)"; trap 'rm -rf "$OUT"' EXIT
for i in 0 1 2 3 4; do
  book "$A" "${SLOTS[$i]}" "$run-$i-a" > "$OUT/a" & book "$B" "${SLOTS[$i]}" "$run-$i-b" > "$OUT/b" & wait
  echo "Khung ${SLOTS[$i]}: bệnh nhân 1 → $(cut -d' ' -f1 "$OUT/a"), bệnh nhân 2 → $(cut -d' ' -f1 "$OUT/b")    (201 đặt được, 409 đã có người)"
  for who in a b; do
    read -r code id < "$OUT/$who" || true
    [ "$code" = 201 ] || continue
    trace="$run-$i-$who"
    token="$A"; [ "$who" = b ] && token="$B"
    api "$token" "appointments/$id/cancel" -o /dev/null -H 'Content-Type: application/json' -d '{"reason":"Dọn dữ liệu demo"}'
  done
done
echo
echo "Truy vết lượt cuối trên Kibana (cần đang mở SSH tunnel):"
printf "http://localhost:5601/app/discover#/view/hospital-trace?_g=(time:(from:now-24h,to:now))&_a=(query:(language:kuery,query:'correlationId:%%22%s%%22'))\n" "$trace"
