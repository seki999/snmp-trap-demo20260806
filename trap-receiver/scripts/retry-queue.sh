#!/bin/sh
set -u

api_url="${TRAP_API_URL:-http://gateway:8080/api/traps}"
token_file="${TRAP_API_TOKEN_FILE:-/run/secrets/trap_api_token}"
queue_directory="${TRAP_QUEUE_DIRECTORY:-/var/spool/snmp-trap-demo/queue}"
retry_interval="${TRAP_RETRY_INTERVAL_SECONDS:-5}"

mkdir -p "$queue_directory"
umask 077

while true; do
  if [ ! -r "$token_file" ]; then
    echo "再送キュー待機: API Token Secret を読み込めません" >&2
    sleep "$retry_interval"
    continue
  fi
  api_token=$(cat "$token_file")

  for queued_file in "$queue_directory"/*.json; do
    [ -f "$queued_file" ] || continue
    processing_file="${queued_file}.processing.$$"
    mv "$queued_file" "$processing_file" 2>/dev/null || continue
    if curl --fail --silent --show-error --connect-timeout 3 --max-time 10 \
        -H 'Content-Type: application/json' \
        -H "Authorization: Bearer ${api_token}" \
        --data-binary "@${processing_file}" "$api_url" >/dev/null; then
      echo "再送キュー転送成功: $(basename "$queued_file")"
      rm -f "$processing_file"
    else
      echo "再送キュー転送失敗: $(basename "$queued_file")" >&2
      mv "$processing_file" "$queued_file"
    fi
  done
  sleep "$retry_interval"
done
