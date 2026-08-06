#!/bin/sh
set -u

API_URL="${TRAP_API_URL:-http://monitoring-app:8080/api/traps}"
TRAP_DICTIONARY="${TRAP_DICTIONARY:-/etc/snmp-trap-demo/dictionary/trap-definitions.tsv}"
VARBIND_DICTIONARY="${VARBIND_DICTIONARY:-/etc/snmp-trap-demo/dictionary/varbind-definitions.tsv}"
trap_oid=""
device_id=""
device_name=""
event_type=""
severity=""
temperature=""
message=""
event_time=""

fail() {
  echo "$*" >&2
  exit 1
}

[ -r "$TRAP_DICTIONARY" ] || fail "Trap名変換失敗: 辞書を読み込めません: $TRAP_DICTIONARY"
[ -r "$VARBIND_DICTIONARY" ] || fail "VB変換失敗: 辞書を読み込めません: $VARBIND_DICTIONARY"

# snmptrapd は先頭2行に受信元、その後に Variable Binding を渡す。
IFS= read -r source_host || source_host="unknown"
IFS= read -r source_address || source_address="unknown"
echo "Trap の受信: 受信元=${source_host} (${source_address})"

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

  # VB 辞書に登録された OID だけを受理し、jsonField を内部変数へ対応付ける。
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
      # Debian の awk を含む POSIX 実装で動くよう、区間量指定子を使用しない。
      echo "$value" | awk '/^[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T[0-9][0-9]:[0-9][0-9]:[0-9][0-9]/ { ok=1 } END { exit !ok }' \
        || fail "VB変換失敗: ${json_field} は ISO-8601 日時ではありません: $value"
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
[ -n "$trap_name" ] \
  || fail "Trap名変換失敗: 未登録の通知 OID=${trap_oid:-未設定}"
echo "Trap名変換: OID=${trap_oid}, trapName=${trap_name}"

# required 列を実際の必須判定に使用し、辞書変更と入力検証を一致させる。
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
    *) fail "VB変換失敗: 未実装の JSON 項目です: $dictionary_json_field" ;;
  esac
  [ -n "$current_value" ] \
    || fail "Trap の解析失敗: 必須 VB が不足しています: ${dictionary_json_field} (${dictionary_oid})"
done < "$VARBIND_DICTIONARY"

[ "$event_type" = "$expected_event_type" ] \
  || fail "Trap の整合性エラー: trapName=${trap_name}, eventType=${event_type}, expected=${expected_event_type}"
[ "$severity" = "$expected_severity" ] \
  || fail "Trap の整合性エラー: trapName=${trap_name}, severity=${severity}, expected=${expected_severity}"

# シミュレーターの固定文言のみを扱う構成なので、外部 JSON ライブラリは使用しない。
json=$(printf '{"trapOid":"%s","trapName":"%s","deviceId":"%s","deviceName":"%s","eventType":"%s","severity":"%s","temperature":%s,"message":"%s","eventTime":"%s"}' \
  "$trap_oid" "$trap_name" "$device_id" "$device_name" "$event_type" "$severity" "$temperature" "$message" "$event_time")

if curl --fail --silent --show-error -H 'Content-Type: application/json' -d "$json" "$API_URL" >/dev/null; then
  echo "Spring Boot への転送成功: trapName=${trap_name}, eventType=${event_type}"
else
  fail "Spring Boot への転送失敗: ${API_URL}"
fi
