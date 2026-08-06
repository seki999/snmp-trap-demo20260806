#!/bin/sh
set -u

API_URL="${TRAP_API_URL:-http://gateway:8080/api/traps}"
TRAP_DICTIONARY="${TRAP_DICTIONARY:-/etc/snmp-trap-demo/dictionary/trap-definitions.tsv}"
VARBIND_DICTIONARY="${VARBIND_DICTIONARY:-/etc/snmp-trap-demo/dictionary/varbind-definitions.tsv}"
TOKEN_FILE="${TRAP_API_TOKEN_FILE:-/run/secrets/trap_api_token}"
QUEUE_DIRECTORY="${TRAP_QUEUE_DIRECTORY:-/var/spool/snmp-trap-demo/queue}"
receiver_node="${RECEIVER_NODE:-unknown}"
trap_oid=""
device_id=""
device_name=""
event_type=""
severity=""
temperature=""
message=""
event_time=""
event_id=""

fail() {
  echo "$*" >&2
  exit 1
}

[ -r "$TRAP_DICTIONARY" ] || fail "Trap名変換失敗: 辞書を読み込めません: $TRAP_DICTIONARY"
[ -r "$VARBIND_DICTIONARY" ] || fail "VB変換失敗: 辞書を読み込めません: $VARBIND_DICTIONARY"
[ -r "$TOKEN_FILE" ] || fail "API認証失敗: Token Secret を読み込めません: $TOKEN_FILE"

IFS= read -r source_host || source_host="unknown"
IFS= read -r source_address || source_address="unknown"
echo "Trap の受信: node=${receiver_node}, 受信元=${source_host} (${source_address})"

while IFS= read -r line; do
  oid=${line%% *}
  value=${line#* }
  value=${value#\"}
  value=${value%\"}
  oid=${oid#.}

  if [ "$oid" = "1.3.6.1.6.3.1.1.4.1.0" ]; then
    trap_oid=${value#.}
    continue
  fi

  json_field=""
  value_type=""
  max_length=""
  while IFS='|' read -r dictionary_oid symbol dictionary_json_field required dictionary_value_type dictionary_max_length; do
    case "$dictionary_oid" in ''|'#'*) continue ;; esac
    if [ "${dictionary_oid#.}" = "$oid" ]; then
      json_field=$dictionary_json_field
      value_type=$dictionary_value_type
      max_length=$dictionary_max_length
      break
    fi
  done < "$VARBIND_DICTIONARY"
  [ -n "$json_field" ] || continue
  [ "${#value}" -le "$max_length" ] \
    || fail "VB変換失敗: ${json_field} が最大長 ${max_length} を超えています"

  case "$value_type" in
    number)
      echo "$value" | awk '/^-?[0-9]+([.][0-9]+)?$/ { ok=1 } END { exit !ok }' \
        || fail "VB変換失敗: ${json_field} は数値ではありません: $value"
      ;;
    datetime)
      echo "$value" | awk '/^[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T[0-9][0-9]:[0-9][0-9]:[0-9][0-9]/ { ok=1 } END { exit !ok }' \
        || fail "VB変換失敗: ${json_field} は ISO-8601 日時ではありません: $value"
      ;;
    uuid)
      echo "$value" | awk '/^[0-9a-fA-F][0-9a-fA-F]*-[0-9a-fA-F-]*$/ && length($0) == 36 { ok=1 } END { exit !ok }' \
        || fail "VB変換失敗: ${json_field} は UUID ではありません: $value"
      ;;
  esac

  case "$json_field" in
    deviceId) device_id=$value ;;
    deviceName) device_name=$value ;;
    eventType) event_type=$value ;;
    severity) severity=$value ;;
    temperature) temperature=$value ;;
    message) message=$value ;;
    eventTime) event_time=$value ;;
    eventId) event_id=$value ;;
    *) fail "VB変換失敗: 未実装の JSON 項目です: $json_field" ;;
  esac
done

trap_name=""
expected_event_type=""
expected_severity=""
while IFS='|' read -r dictionary_oid dictionary_name dictionary_event_type dictionary_severity; do
  case "$dictionary_oid" in ''|'#'*) continue ;; esac
  if [ "${dictionary_oid#.}" = "${trap_oid#.}" ]; then
    trap_name=$dictionary_name
    expected_event_type=$dictionary_event_type
    expected_severity=$dictionary_severity
    break
  fi
done < "$TRAP_DICTIONARY"
[ -n "$trap_name" ] || fail "Trap名変換失敗: 未登録の通知 OID=${trap_oid:-未設定}"

while IFS='|' read -r dictionary_oid symbol dictionary_json_field required value_type max_length; do
  case "$dictionary_oid" in ''|'#'*) continue ;; esac
  [ "$required" = "true" ] || continue
  case "$dictionary_json_field" in
    deviceId) current_value=$device_id ;;
    deviceName) current_value=$device_name ;;
    eventType) current_value=$event_type ;;
    severity) current_value=$severity ;;
    temperature) current_value=$temperature ;;
    message) current_value=$message ;;
    eventTime) current_value=$event_time ;;
    eventId) current_value=$event_id ;;
    *) fail "VB変換失敗: 未実装の JSON 項目です: $dictionary_json_field" ;;
  esac
  [ -n "$current_value" ] || fail "Trap の解析失敗: 必須 VB が不足しています: ${dictionary_json_field} (${dictionary_oid})"
done < "$VARBIND_DICTIONARY"

[ "$event_type" = "$expected_event_type" ] \
  || fail "Trap の整合性エラー: trapName=${trap_name}, eventType=${event_type}, expected=${expected_event_type}"
[ "$severity" = "$expected_severity" ] \
  || fail "Trap の整合性エラー: trapName=${trap_name}, severity=${severity}, expected=${expected_severity}"

# jq で外部入力を安全にエスケープし、文字列連結による JSON 破損を防止する。
json=$(jq -cn \
  --arg eventId "$event_id" --arg receiverNode "$receiver_node" \
  --arg trapOid "$trap_oid" --arg trapName "$trap_name" \
  --arg deviceId "$device_id" --arg deviceName "$device_name" \
  --arg eventType "$event_type" --arg severity "$severity" \
  --argjson temperature "$temperature" --arg message "$message" --arg eventTime "$event_time" \
  '{eventId:$eventId,receiverNode:$receiverNode,trapOid:$trapOid,trapName:$trapName,deviceId:$deviceId,deviceName:$deviceName,eventType:$eventType,severity:$severity,temperature:$temperature,message:$message,eventTime:$eventTime}')

api_token=$(cat "$TOKEN_FILE")
if curl --fail --silent --show-error --connect-timeout 3 --max-time 10 \
    -H 'Content-Type: application/json' -H "Authorization: Bearer ${api_token}" \
    --data-binary "$json" "$API_URL" >/dev/null; then
  echo "Spring Boot への転送成功: eventId=${event_id}, trapName=${trap_name}, node=${receiver_node}"
  exit 0
fi

# API 障害時は共有 Volume へ原子的に保存し、別プロセスが継続再送する。
umask 077
mkdir -p "$QUEUE_DIRECTORY"
temporary_file="$QUEUE_DIRECTORY/.${event_id}.$$"
queue_file="$QUEUE_DIRECTORY/${event_id}.json"
printf '%s' "$json" > "$temporary_file" || fail "再送キュー保存失敗: eventId=${event_id}"
mv "$temporary_file" "$queue_file" || fail "再送キュー確定失敗: eventId=${event_id}"
echo "Spring Boot 転送を永続キューへ退避: eventId=${event_id}, file=${queue_file}" >&2
exit 0
