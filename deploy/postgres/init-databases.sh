#!/usr/bin/env bash
# Mỗi service một database + một user chỉ vào được database của mình.
# Image postgres CHỈ chạy file này khi volume dữ liệu còn trống.
set -euo pipefail
for svc in identity patient doctor appointment examination billing notification; do
  var="$(printf '%s' "$svc" | tr '[:lower:]' '[:upper:]')_DB_PASSWORD"
  psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d postgres \
    -v u="$svc" -v d="${svc}_db" -v p="${!var:?thiếu $var}" <<'SQL'
create user :"u" password :'p';
create database :"d" owner :"u";
revoke connect on database :"d" from public;
SQL
done
