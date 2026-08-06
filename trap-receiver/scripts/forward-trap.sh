#!/bin/sh
set -u

API_URL="${TRAP_API_URL:-http://monitoring-app:8080/api/traps}"
trap_oid=""
device_id=""
device_name=""
event_type=""
severity=""
temperature=""
message=""
event_time=""

# snmptrapd は先頭2行に受信元、その後に Variable Binding を渡す。
IFS= read -r source_host || source_host="unknown"
IFS= read -r source_address || source_address="unknown"
echo "Trap の受信: 受信元=${source_host} (${source_address})"

while IFS= read -r line; do
  oid=${line%% *}
  # traphandle の「数値 OID 値」形式から既知 OID の値だけを抽出する。
  value=${line#* }
  value=${value#\"}
  value=${value%\"}
  oid=${oid#.}
  case "$oid" in
    1.3.6.1.6.3.1.1.4.1.0) trap_oid=$value ;;
    1.3.6.1.4.1.99999.1.1) device_id=$value ;;
    1.3.6.1.4.1.99999.1.2) device_name=$value ;;
    1.3.6.1.4.1.99999.1.3) event_type=$value ;;
    1.3.6.1.4.1.99999.1.4) severity=$value ;;
    1.3.6.1.4.1.99999.1.5) temperature=$value ;;
    1.3.6.1.4.1.99999.1.6) message=$value ;;
    1.3.6.1.4.1.99999.1.7) event_time=$value ;;
  esac
done

trap_oid=${trap_oid#.}
case "$trap_oid" in
  1.3.6.1.4.1.99999.0.1) trap_name="normalTrap"; expected_event_type="NORMAL" ;;
  1.3.6.1.4.1.99999.0.2) trap_name="temperatureHighTrap"; expected_event_type="TEMPERATURE_HIGH" ;;
  1.3.6.1.4.1.99999.0.3) trap_name="deviceErrorTrap"; expected_event_type="DEVICE_ERROR" ;;
  *)
    echo "Trap名変換失敗: 未登録の通知 OID=${trap_oid:-未設定}" >&2
    exit 1
    ;;
esac
echo "Trap名変換: OID=${trap_oid}, trapName=${trap_name}"

if [ -z "$device_id" ] || [ -z "$device_name" ] || [ -z "$event_type" ] \
    || [ -z "$severity" ] || [ -z "$temperature" ] || [ -z "$message" ] || [ -z "$event_time" ]; then
  echo "Trap の解析失敗: 必須 OID が不足しています" >&2
  exit 1
fi

if [ "$event_type" != "$expected_event_type" ]; then
  echo "Trap の整合性エラー: trapName=${trap_name}, eventType=${event_type}" >&2
  exit 1
fi

# Simulator の固定文言を対象とする最小デモのため、外部 JSON ライブラリは使用しない。
json=$(printf '{"deviceId":"%s","deviceName":"%s","eventType":"%s","severity":"%s","temperature":%s,"message":"%s","eventTime":"%s"}' \
  "$device_id" "$device_name" "$event_type" "$severity" "$temperature" "$message" "$event_time")

if curl --fail --silent --show-error -H 'Content-Type: application/json' -d "$json" "$API_URL" >/dev/null; then
  echo "Spring Boot への転送成功: trapName=${trap_name}, eventType=${event_type}"
else
  echo "Spring Boot への転送失敗: ${API_URL}" >&2
  exit 1
fi
