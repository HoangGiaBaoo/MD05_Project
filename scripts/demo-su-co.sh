#!/usr/bin/env bash
# Kịch bản demo 5: billing-service chết giữa lúc bác sĩ ghi kết quả khám. Chạy TRÊN server, mất khoảng 3 phút:
#   ssh deploy@<server> 'cd hospital && bash -s' < scripts/demo-su-co.sh
# Phải thấy: ghi kết quả vẫn được, Discord nhận cảnh báo, bật lại billing-service thì hóa đơn tự xuất hiện.
# Để lại một lượt khám và một hóa đơn giả lập, vì kết quả khám không xóa được.
set -euo pipefail
BASE="${1:-http://localhost}"
PASSWORD="${DEMO_PASSWORD:-$(sed -n 's/^DEMO_PASSWORD=//p' .env)}"
BILLING=hospital-billing-service-1
START=$SECONDS
say() { echo "$(date +%T) (+$((SECONDS - START))s) $*"; }
fail() { say "HỎNG: $*"; exit 1; }
field() { sed -n "s/.*\"$1\":\"\([^\"]*\)\".*/\1/p" | head -1; }
login() {
  printf '{"email":"%s","password":"%s"}' "$1" "$PASSWORD" \
    | curl -sS -m 30 -H 'Content-Type: application/json' --data-binary @- "$BASE/api/v1/auth/login" | field accessToken
}
api() { curl -sS -m 30 -H "Authorization: Bearer $1" -H 'Content-Type: application/json' "${@:3}" "$BASE/api/v1/$2"; }
wait_for() { for _ in $(seq "$1"); do "${@:2}" && return; sleep 2; done; return 1; }
alert() { curl -s 'localhost:9093/api/v2/alerts?filter=alertname%3D%22ServiceDown%22' | grep -q 'billing-service'; }
no_alert() { ! alert; }
# Tin đã gửi được tới Discord, trừ đi tin bị lỗi.
sent() { curl -s localhost:9093/metrics | awk '/^alertmanager_notifications_total{.*discord/{s+=$NF} /^alertmanager_notifications_failed_total{.*discord/{s-=$NF} END{print s+0}'; }
more_sent() { [ "$(sent)" -gt "$1" ]; }

PATIENT="$(login benhnhan01@example.com)"; DESK="$(login letan@example.com)"; DOCTOR="$(login bacsi01@example.com)"
[ -n "$PATIENT" ] && [ -n "$DESK" ] && [ -n "$DOCTOR" ] || fail "không đăng nhập được tài khoản demo"
DOCTOR_ID="$(cut -d. -f2 <<<"$DOCTOR" | tr '_-' '/+' | sed 's/$/==/' | base64 -d 2>/dev/null | field sub || true)"

for day in $(seq 2 14); do
  SLOT="$(api "$PATIENT" "appointments/available-slots?doctorId=$DOCTOR_ID&date=$(TZ=Asia/Ho_Chi_Minh date -d "+$day day" +%F)" | field startAt)"
  [ -n "$SLOT" ] && break
done
[ -n "$SLOT" ] || fail "bác sĩ không còn khung giờ trống trong 14 ngày tới"
TRACE="su-co-$(date +%s)"
ID="$(api "$PATIENT" appointments -H "Idempotency-Key: $TRACE" -d "{\"doctorId\":\"$DOCTOR_ID\",\"startAt\":\"$SLOT\"}" | sed -n 's/.*"data":{"id":"\([^"]*\)".*/\1/p')"
[ -n "$ID" ] || fail "không đặt được lịch"
[ "$(api "$DESK" "appointments/$ID/confirm" -X POST -o /dev/null -w '%{http_code}')" = 200 ] || fail "lễ tân không xác nhận được"
say "Đã đặt và xác nhận một lịch hẹn"

# Script hỏng giữa chừng thì vẫn phải bật lại billing-service.
trap 'docker start "$BILLING" >/dev/null' EXIT
before="$(sent)"
docker stop "$BILLING" >/dev/null; say "Đã TẮT billing-service"
code="$(api "$DOCTOR" examinations -H "X-Correlation-Id: $TRACE" -o /dev/null -w '%{http_code}' -d "{\"appointmentId\":\"$ID\",\"symptoms\":\"Giả lập\",\"diagnosis\":\"Giả lập\",\"conclusion\":\"Giả lập\",\"items\":[{\"code\":\"BLOOD_TEST\",\"quantity\":2}]}")"
[ "$code" = 201 ] || fail "ghi kết quả khám trả về $code"
say "Bác sĩ vẫn ghi được kết quả khám (201), trong khi xem hóa đơn thì trả về $(api "$PATIENT" invoices -o /dev/null -w '%{http_code}')"
wait_for 75 alert || fail "không có cảnh báo ServiceDown"
wait_for 20 more_sent "$before" || fail "cảnh báo có rồi nhưng không gửi được tới Discord"
say "Discord đã nhận cảnh báo ServiceDown"

before="$(sent)"
docker start "$BILLING" >/dev/null; say "Đã BẬT lại billing-service"
invoice() { api "$PATIENT" 'invoices?size=100' | grep -o '{[^{}]*}' | grep "\"appointmentAt\":\"$SLOT\"" | grep -o '"totalAmount":[0-9.]*'; }
wait_for 60 invoice >/dev/null || fail "hóa đơn không xuất hiện"
say "Hóa đơn tự xuất hiện: $(invoice) (150.000 tiền khám + 2 × 80.000 xét nghiệm = 310.000)"
wait_for 60 no_alert && wait_for 60 more_sent "$before" || fail "không có tin đã khôi phục"
say "Discord đã nhận tin khôi phục"
echo
echo "Xem cả chuỗi trên Kibana (cần đang mở SSH tunnel):"
printf "http://localhost:5601/app/discover#/view/hospital-trace?_g=(time:(from:now-24h,to:now))&_a=(query:(language:kuery,query:'correlationId:%%22%s%%22'))\n" "$TRACE"
