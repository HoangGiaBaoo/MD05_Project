#!/usr/bin/env bash
# Gửi lại các event mà một service đã bỏ sang <service>.dlt. Chạy trên server, sau khi đã sửa nguyên nhân.
#   ./resend-dead-letters.sh billing-service
# Chạy lại không gửi trùng: Kafka nhớ đã đọc tới đâu theo group. Các service khác cùng nghe topic đó cũng tự bỏ qua vì eventId không đổi.
set -euo pipefail

service="${1:?Thiếu tên service, ví dụ: billing-service}"
kafka="${KAFKA_CONTAINER:-hospital-kafka-1}"
bin=/opt/kafka/bin
# Không tách bằng dấu phẩy, xuống dòng hay một byte lạ: stack trace trong header có hai thứ đầu, offset và timestamp dạng nhị phân có thể chứa thứ ba.
unit='@@FIELD@@' record='@@EVENT@@'

in_kafka() { docker exec -i "$kafka" "$@"; }

raw="$(mktemp)"; events="$(mktemp)"
trap 'rm -f "$raw" "$events"' EXIT

in_kafka "$bin/kafka-console-consumer.sh" --bootstrap-server localhost:9092 --topic "$service.dlt" --group "$service-dlt-resend" \
  --command-property auto.offset.reset=earliest --timeout-ms 10000 \
  --formatter-property print.headers=true --formatter-property print.key=true \
  --formatter-property "key.separator=$unit" --formatter-property "headers.separator=$unit" --formatter-property "line.separator=$record" \
  > "$raw" 2>/dev/null || true       # hết event để đọc thì lệnh này cũng báo lỗi timeout

# Mỗi dòng: topic gốc, ba header mà EventConsumer cần, khóa, nội dung.
tr -d '\000-\010\013-\037' < "$raw" | LC_ALL=C awk -v RS="$record" -v FS="$unit" '
  NF > 3 {
    topic = id = type = trace = ""
    for (i = 1; i <= NF - 2; i++) {
      if (index($i, "kafka_dlt-original-topic:") == 1) topic = substr($i, 26)
      if (index($i, "eventId:") == 1) id = $i
      if (index($i, "eventType:") == 1) type = $i
      if (index($i, "X-Correlation-Id:") == 1) trace = $i
    }
    if (topic && id && type && trace) print topic "\t" id "," type "," trace "\t" $(NF - 1) "\t" $NF
    else print "Bỏ qua một event thiếu header" > "/dev/stderr"
  }' > "$events"

if [ ! -s "$events" ]; then echo "Không có event nào cần gửi lại trong $service.dlt"; exit 0; fi

for topic in $(cut -f1 "$events" | sort -u); do
  awk -F'\t' -v t="$topic" '$1 == t' "$events" | cut -f2- | in_kafka "$bin/kafka-console-producer.sh" --bootstrap-server localhost:9092 \
    --topic "$topic" --reader-property parse.headers=true --reader-property parse.key=true
done
echo "Đã gửi lại $(wc -l < "$events") event:"
cut -f1,2 "$events"                   # chỉ in ID và loại event, không in nội dung
