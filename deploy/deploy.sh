#!/usr/bin/env bash
# Chạy TRÊN server, thư mục ~/hospital:
#   printf '%s' "$GHCR_TOKEN" | ./deploy.sh <commit-sha> <ghcr-user>    CI gọi qua SSH, token đi qua stdin
#   ./deploy.sh <commit-sha>                                            chạy tay, với image còn trên máy hoặc image công khai
# Bản mới không qua healthcheck hoặc smoke test thì tự quay về bản trước và thoát mã 1.
set -euo pipefail
cd "$(dirname "$0")"

TAG="${1:?thiếu commit SHA}"
GHCR_USER="${2:-}"
[[ "$TAG" =~ ^[0-9a-f]{40}$ ]] || { echo "Tag phải là commit SHA đủ 40 ký tự: $TAG"; exit 2; }

exec 9>.deploy.lock
flock -n 9 || { echo "Đang có lần triển khai khác chạy"; exit 3; }

PREV="$(cat .release 2>/dev/null || true)"
echo "Đang chạy: ${PREV:-chưa có} → triển khai: $TAG"

if [ -n "$GHCR_USER" ]; then
  # Token nằm trong thư mục tạm, xong việc là xóa; không đụng tới đăng nhập Docker của project khác trên máy này.
  DOCKER_CONFIG="$(mktemp -d)"; export DOCKER_CONFIG
  trap 'rm -rf "$DOCKER_CONFIG"' EXIT
  docker login ghcr.io -u "$GHCR_USER" --password-stdin >/dev/null 2>&1 || { echo "Không đăng nhập được GHCR"; exit 1; }
fi

# File đi cùng bản chạy tốt gần nhất. Compose và smoke test phải cùng bản với image: bản mới thêm một service thì smoke test mới
# đòi service đó, đem kiểm bản cũ sẽ luôn hỏng.
keep_release_files()    { mkdir -p .release-files && cp docker-compose.yml smoke-test.sh .release-files/; }
restore_release_files() { [ ! -d .release-files ] || cp .release-files/* .; }

# Kéo hết image trước; hỏng ở đây thì chưa container nào bị đụng tới.
images="$(IMAGE_TAG="$TAG" docker compose config --images)" \
  || { echo "::error::docker-compose.yml hoặc .env không hợp lệ — giữ nguyên bản đang chạy"; restore_release_files; exit 1; }
for image in $(grep '/hospital-' <<<"$images" | sort -u); do
  docker image inspect "$image" >/dev/null 2>&1 && continue
  for attempt in 1 2 3; do
    docker pull --quiet "$image" && break
    if [ "$attempt" = 3 ]; then
      echo "::error::Không kéo được $image — giữ nguyên bản đang chạy"
      restore_release_files
      exit 1
    fi
    sleep 5
  done
done

release() {
  export IMAGE_TAG="$1"
  docker compose up -d --remove-orphans --wait --wait-timeout 300 && bash ./smoke-test.sh
}

log_release() { echo "$(date '+%F %T') $*" >> releases.log; }

if release "$TAG"; then
  echo "$TAG" > .release
  keep_release_files
  log_release "$TAG OK"
  # Giữ 3 bản gần nhất của mỗi service (và bản vừa thay) để rollback không phải tải lại.
  docker images --format '{{.Repository}}:{{.Tag}}' | grep '/hospital-' | grep -v "${PREV:-khong-co}" \
    | awk -F: '++seen[$1] > 3' | xargs -r docker rmi >/dev/null 2>&1 || true
  echo "TRIỂN KHAI THÀNH CÔNG $TAG"
  exit 0
fi

log_release "$TAG FAILED"
echo "::group::Service không khỏe của bản $TAG"
docker compose ps -a
docker compose ps -a --format '{{.Service}} {{.Health}}' | awk '$2 != "healthy" {print $1}' \
  | xargs -r docker compose logs --no-color --tail=80 || true
echo "::endgroup::"

if [ -z "$PREV" ] || [ "$PREV" = "$TAG" ]; then
  echo "::error::Triển khai $TAG thất bại và không có bản trước để quay về"
  exit 1
fi
echo "Quay về $PREV"
restore_release_files
if release "$PREV"; then
  log_release "$PREV ROLLBACK"
  echo "::error::Bản $TAG hỏng, đã quay về $PREV. Hệ thống đang chạy bình thường."
else
  log_release "$PREV ROLLBACK FAILED"
  echo "::error::Bản $TAG hỏng VÀ quay về $PREV cũng thất bại — cần xử lý tay ngay"
fi
exit 1
