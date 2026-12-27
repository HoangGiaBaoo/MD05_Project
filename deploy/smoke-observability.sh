#!/usr/bin/env bash
# Kiểm stack giám sát có số liệu và log THẬT hay không: container healthy mà không có dữ liệu thì cũng như không.
# CHỈ ĐỌC. Chạy trên server sau observability.sh.
# shellcheck disable=SC2329   # các hàm kiểm do check gọi qua tên
set -u
cd "$(dirname "$0")" || exit 1
export COMPOSE_FILE=docker-compose.observability.yml
BASE="${1:-http://localhost}"
env_of() { sed -n "s/^$1=//p" .env 2>/dev/null | head -1; }

# Vừa bật xong thì số liệu và log cần vài chục giây mới tới: mỗi mục thử lại cho đến khi đạt, tối đa 60 giây.
check() {   # check <mô tả> <hàm trả về 0 khi đạt; chưa đạt thì in ra còn thiếu gì>
  local out deadline=$((SECONDS + 60))
  while ! out="$("$2")"; do
    [ "$SECONDS" -lt "$deadline" ] || { echo "  HỎNG $1: $out"; return 1; }
    sleep 3
  done
  echo "  OK   $1"
}

prometheus() { curl -s -m 5 "http://localhost:9090/api/v1/$1" "${@:2}"; }
targets_up() {
  local up
  up="$(prometheus query --data-urlencode 'query=count(up == 1)' | sed -n 's/.*"value":\[[^,]*,"\([0-9]*\)"\].*/\1/p')"
  [ "${up:-0}" = 10 ] || { echo "mới có ${up:-0}/10 nguồn"; return 1; }
}
alerting_ready() {
  [[ "$(prometheus rules)" == *'"name":"ServiceDown"'* ]] || { echo "chưa nạp alerts.yml"; return 1; }
  [[ "$(prometheus alertmanagers)" == *alertmanager:9093* ]] || { echo "chưa nối được Alertmanager"; return 1; }
}
dashboards_loaded() {   # mật khẩu đi qua stdin để không hiện trong danh sách tiến trình
  local n
  n="$(printf 'user = "admin:%s"' "$(env_of GRAFANA_ADMIN_PASSWORD)" \
    | curl -s -m 5 -K - 'http://localhost:3000/api/search?type=dash-db&tag=hospital' | grep -o '"uid"' | wc -l)"
  [ "$n" -ge 2 ] || { echo "mới thấy $n dashboard"; return 1; }
}

# Một request đi qua bốn chặng, mã truy vết do ta đặt, rồi tìm lại trong Elasticsearch đúng như người dùng tìm trên Kibana.
TRACE="smoke-$(date +%s)-$RANDOM"
TOKEN="$(printf '{"email":"%s","password":"%s"}' "$(env_of SMOKE_EMAIL)" "$(env_of SMOKE_PASSWORD)" \
  | curl -s -m 10 -H 'Content-Type: application/json' --data-binary @- "$BASE/api/v1/auth/login" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')"
DOCTOR_ID="$(curl -s -m 10 -H "Authorization: Bearer $TOKEN" "$BASE/api/v1/doctors?size=1" | sed -n 's/.*"items":\[{"id":"\([^"]*\)".*/\1/p')"
curl -s -m 10 -o /dev/null -H "Authorization: Bearer $TOKEN" -H "X-Correlation-Id: $TRACE" \
  "$BASE/api/v1/appointments/available-slots?doctorId=$DOCTOR_ID&date=$(TZ=Asia/Ho_Chi_Minh date -d tomorrow +%F)"
trace_found() {
  local found missing=""
  found="$(docker compose exec -T elasticsearch curl -s "localhost:9200/hospital-logs-*/_search?size=50&_source=service.name&q=correlationId:%22$TRACE%22")"
  for service in web api-gateway appointment-service doctor-service; do
    [[ "$found" == *"\"name\":\"$service\""* ]] || missing+=" $service"
  done
  [ -z "$missing" ] || { echo "không thấy log của:$missing"; return 1; }
}

pids=()
check "Prometheus: 8 service và 2 exporter đều có số liệu" targets_up & pids+=($!)
check "Cảnh báo: đã nạp quy tắc và nối Alertmanager" alerting_ready & pids+=($!)
check "Grafana: có dashboard" dashboards_loaded & pids+=($!)
check "Log: truy vết được một request qua web, gateway, appointment, doctor" trace_found & pids+=($!)
FAILED=0
for pid in "${pids[@]}"; do wait "$pid" || FAILED=1; done
exit "$FAILED"
