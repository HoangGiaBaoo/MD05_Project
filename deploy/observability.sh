#!/usr/bin/env bash
# Bật hoặc cập nhật stack giám sát. Chạy trên server, trong ~/hospital, sau stack ứng dụng; CI gọi sau mỗi lần triển khai.
# Chạy lại bao nhiêu lần cũng được: container không đổi thì để yên, file cấu hình thì nạp lại mà không khởi động lại.
# Hỏng ở đây không ảnh hưởng gì tới ứng dụng đang chạy.
set -euo pipefail
cd "$(dirname "$0")"
export COMPOSE_FILE=docker-compose.observability.yml
fail() { echo "::error::$1"; exit 1; }

# Lỗi của compose không in ra đây: nó trích nguyên dòng .env hỏng, mà log Actions của repo này ai cũng đọc được.
images="$(umask 077; docker compose config --images 2>compose-error.log)" \
  || fail "Thiếu DISCORD_WEBHOOK_URL, GRAFANA_ADMIN_PASSWORD trong .env hoặc compose sai, xem ~/hospital/compose-error.log trên server"

# Các image này bung ra gần 8 GB. Kéo khi đĩa không đủ chỗ thì PostgreSQL và Kafka của ứng dụng cũng hết chỗ ghi theo.
missing=0
for image in $images; do docker image inspect "$image" >/dev/null 2>&1 || missing=1; done
if [ "$missing" = 1 ]; then
  free_gb="$(df -BG --output=avail / | tail -1 | tr -dc 0-9)"
  [ "$free_gb" -ge 10 ] || fail "Đĩa còn ${free_gb} GB, cần 10 GB để tải image giám sát. Mở rộng phân vùng trước (docs/03-devops.md mục 9)"
  docker compose pull --quiet
fi

# Mẫu chỉ mục phải có trước dòng log đầu tiên: chỉ mục tạo ra khi chưa có mẫu thì sai kiểu dữ liệu và không tự xóa sau 7 ngày.
docker compose up -d --wait --wait-timeout 300 elasticsearch
put() { docker compose exec -T elasticsearch curl -fsS -X PUT "localhost:9200/$1" -H 'Content-Type: application/json' --data-binary @- < "$2" >/dev/null; }
put _ilm/policy/hospital-logs elasticsearch/ilm-policy.json
put _index_template/hospital-logs elasticsearch/index-template.json

docker compose up -d --wait --wait-timeout 300 --remove-orphans
docker compose kill -s SIGHUP prometheus alertmanager fluent-bit   # nạp lại cấu hình; Grafana tự đọc lại dashboard

# Data view và hai câu tìm kiếm dựng sẵn; ghi đè nên sửa trong repo, không sửa trên Kibana.
imported="$(docker compose exec -T kibana sh -c 'cat > /tmp/hospital.ndjson && curl -fsS -X POST "localhost:5601/api/saved_objects/_import?overwrite=true" \
  -H "kbn-xsrf: true" -F file=@/tmp/hospital.ndjson' < kibana/hospital.ndjson)"
[[ "$imported" == *'"success":true'* ]] || fail "Không nạp được data view vào Kibana"

bash ./smoke-observability.sh
