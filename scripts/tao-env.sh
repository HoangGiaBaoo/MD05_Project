#!/usr/bin/env bash
# Tạo .env từ .env.example, sinh ngẫu nhiên mọi giá trị còn trống. Đã có .env thì không đụng tới.
set -euo pipefail
cd "$(dirname "$0")/.."
[ -e .env ] && { echo ".env đã có, giữ nguyên"; exit 0; }
umask 077
while IFS= read -r line; do
  case "$line" in
    DISCORD_WEBHOOK_URL=) echo "$line" ;;                      # địa chỉ thật, phải tự điền
    [A-Z]*=) echo "$line$(openssl rand -hex 24)" ;;
    *) echo "$line" ;;
  esac
done < .env.example > .env
echo "Đã tạo .env. Mật khẩu tài khoản demo nằm ở dòng DEMO_PASSWORD."
