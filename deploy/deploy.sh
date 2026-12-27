#!/usr/bin/env bash
# Chạy TRÊN server, làm việc trong ~/hospital:
#   printf '%s' "$GHCR_TOKEN" | bash incoming/deploy.sh <commit-sha> <ghcr-user>    CI gọi qua SSH, token đi qua stdin
#   ./deploy.sh <commit-sha>                                                        chạy tay, về một bản từng chạy tốt
# Bản mới không qua healthcheck hoặc smoke test thì tự quay về bản trước và thoát mã 1.
set -euo pipefail
FROM="$(cd "$(dirname "$0")" && pwd)"       # compose và smoke test đi cùng script này
cd ~/hospital

TAG="${1:?thiếu commit SHA}"
GHCR_USER="${2:-}"
[[ "$TAG" =~ ^[0-9a-f]{40}$ ]] || { echo "Tag phải là commit SHA đủ 40 ký tự: $TAG"; exit 2; }

exec 9>.deploy.lock
flock -n 9 || { echo "Đang có lần triển khai khác chạy"; exit 3; }
# Đứt SSH hay bấm Cancel giữa chừng: tee vẫn nhận output, nên script chạy nốt tới bước quay về thay vì chết ở lệnh echo kế tiếp.
(umask 077; : > deploy.log)
exec > >(tee -p -a deploy.log) 2>&1

PREV="$(cat .release 2>/dev/null || true)"
echo "Đang chạy: ${PREV:-chưa có} → triển khai: $TAG"

# .releases/<sha>/ giữ compose và smoke test của từng bản đã chạy tốt. Hai file này phải cùng bản với image: bản mới thêm một
# service thì smoke test mới đòi service đó, đem kiểm bản cũ sẽ luôn hỏng.
[ "$FROM" = "$PWD" ] && [ -d ".releases/$TAG" ] && FROM="$PWD/.releases/$TAG"
use_files_of() { [ "$1" = "$PWD" ] || cp -R "$1"/. .; }

# --- Chuẩn bị: hỏng ở đây thì chưa container nào, file nào bị đụng tới.
if [ -n "$GHCR_USER" ]; then
  # Token nằm trong thư mục tạm, xong việc là xóa; không đụng tới đăng nhập Docker của project khác trên máy này.
  DOCKER_CONFIG="$(mktemp -d)"; export DOCKER_CONFIG
  trap 'rm -rf "$DOCKER_CONFIG"' EXIT
  docker login ghcr.io -u "$GHCR_USER" --password-stdin >/dev/null 2>&1 || { echo "::error::Không đăng nhập được GHCR"; exit 1; }
fi
# Lỗi của compose không in ra đây: nó trích nguyên dòng .env hỏng, mà log Actions của repo này ai cũng đọc được.
images="$(umask 077; IMAGE_TAG="$TAG" docker compose --project-directory . -f "$FROM/docker-compose.yml" config --images 2>compose-error.log)" \
  || { echo "::error::docker-compose.yml hoặc .env không hợp lệ, xem ~/hospital/compose-error.log trên server"; exit 1; }
for image in $(grep '/hospital-' <<<"$images" | sort -u); do
  docker image inspect "$image" >/dev/null 2>&1 && continue
  for attempt in 1 2 3; do
    docker pull --quiet "$image" && break
    [ "$attempt" = 3 ] && { echo "::error::Không kéo được $image — giữ nguyên bản đang chạy"; exit 1; }
    sleep 5
  done
done

# Thay lần lượt từng service. Thay cả loạt thì 2 vCPU phải khởi động 8 JVM cùng lúc, mọi chức năng mất hơn hai phút; từng cái một thì mỗi chức
# năng chỉ mất vài chục giây, và bản hỏng lộ ra ở service đầu tiên, khi các service sau còn chạy bản cũ.
# Xếp theo tên vì compose liệt kê mỗi lần một thứ tự: cố định thì đọc log biết ngay đã thay tới đâu.
# Compose tự bật PostgreSQL và Kafka trước nếu chưa chạy. Lệnh cuối gỡ service đã bị bỏ khỏi compose và chờ tất cả healthy.
release() {
  export IMAGE_TAG="$1"
  for service in $(docker compose config --services | sort); do
    docker compose up -d --wait --wait-timeout 300 "$service" || return 1
  done
  docker compose up -d --remove-orphans --wait --wait-timeout 300 && bash ./smoke-test.sh
}
log_release() { echo "$(date '+%F %T') $*" >> releases.log; }

# --- Thay bản.
use_files_of "$FROM"
if release "$TAG"; then
  mkdir -p ".releases/$TAG" && cp docker-compose.yml smoke-test.sh ".releases/$TAG/"
  echo "$TAG" > .release.new && mv .release.new .release      # ghi sau cùng: có trong .release là chắc chắn có đủ file để lùi về
  log_release "$TAG OK"
  # Giữ 3 bản gần nhất của mỗi service (và bản vừa thay) để rollback không phải tải lại.
  docker images --format '{{.Repository}}:{{.Tag}}' | grep '/hospital-' | grep -v "${PREV:-khong-co}" \
    | awk -F: '++seen[$1] > 3' | xargs -r docker rmi >/dev/null 2>&1 || true
  echo "TRIỂN KHAI THÀNH CÔNG $TAG"
  exit 0
fi

# --- Quay về. Từ đây một lệnh phụ lỗi (in trạng thái, ghi nhật ký khi đầy đĩa…) không được chặn việc quay về.
set +e
log_release "$TAG FAILED"
echo "::group::Service không khỏe của bản $TAG"
docker compose ps -a
docker compose ps -a --format '{{.Service}} {{.Health}}' | awk '$2 != "healthy" {print $1}' \
  | xargs -r docker compose logs --no-color --tail=80
echo "::endgroup::"

if [ -z "$PREV" ] || [ "$PREV" = "$TAG" ]; then
  echo "::error::Triển khai $TAG thất bại và không có bản trước để quay về"
  exit 1
fi
echo "Quay về $PREV"
use_files_of "$PWD/.releases/$PREV"
if release "$PREV"; then
  log_release "$PREV ROLLBACK"
  echo "::error::Bản $TAG hỏng, đã quay về $PREV. Hệ thống đang chạy bình thường."
else
  log_release "$PREV ROLLBACK FAILED"
  echo "::error::Bản $TAG hỏng VÀ quay về $PREV cũng thất bại — cần xử lý tay ngay"
fi
exit 1
