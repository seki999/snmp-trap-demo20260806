#!/bin/sh
set -eu

security_name="${SNMPV3_SECURITY_NAME:-trap-ingest}"
auth_file="${SNMPV3_AUTH_FILE:-/run/secrets/snmpv3_auth_passphrase}"
priv_file="${SNMPV3_PRIV_FILE:-/run/secrets/snmpv3_priv_passphrase}"
persistent_config=/var/lib/snmp/snmptrapd.conf
credential_marker=/var/lib/snmp/.trap-user-credential-hash

fail() {
  echo "SNMPv3 初期化失敗: $*" >&2
  exit 1
}

[ -r "$auth_file" ] || fail "認証 Secret を読み込めません: $auth_file"
[ -r "$priv_file" ] || fail "暗号化 Secret を読み込めません: $priv_file"
auth_passphrase=$(cat "$auth_file")
priv_passphrase=$(cat "$priv_file")

case "$security_name" in *[!A-Za-z0-9_.-]*|'') fail "Security Name の形式が不正です" ;; esac
case "$auth_passphrase" in *[!A-Za-z0-9_-]*|'') fail "認証 Secret の形式が不正です" ;; esac
case "$priv_passphrase" in *[!A-Za-z0-9_-]*|'') fail "暗号化 Secret の形式が不正です" ;; esac
[ "${#auth_passphrase}" -ge 16 ] || fail "認証 Secret は16文字以上必要です"
[ "${#priv_passphrase}" -ge 16 ] || fail "暗号化 Secret は16文字以上必要です"

mkdir -p /var/lib/snmp /var/spool/snmp-trap-demo/queue
chmod 700 /var/lib/snmp /var/spool/snmp-trap-demo /var/spool/snmp-trap-demo/queue
touch "$persistent_config"
chmod 600 "$persistent_config"

credential_hash=$(printf '%s\n%s\n%s' "$security_name" "$auth_passphrase" "$priv_passphrase" | sha256sum | awk '{print $1}')
stored_hash=""
[ ! -f "$credential_marker" ] || stored_hash=$(cat "$credential_marker")

if [ -n "$stored_hash" ] && [ "$stored_hash" != "$credential_hash" ]; then
  fail "稼働中 USM Volume の資格情報が変更されています。手順書に従ってユーザーをローテーションしてください"
fi

if [ -z "$stored_hash" ]; then
  # INFORM は受信側 Engine ID、TRAP は送信側 Engine ID に紐づく USM ユーザーを作成する。
  printf 'createUser %s SHA-256 "%s" AES "%s"\n' \
    "$security_name" "$auth_passphrase" "$priv_passphrase" >> "$persistent_config"
  old_ifs=$IFS
  IFS=','
  for engine_id in ${SNMP_TRAP_ENGINE_IDS:-}; do
    [ -z "$engine_id" ] && continue
    case "$engine_id" in 0x[0-9A-Fa-f]*) ;; *) fail "Engine ID の形式が不正です: $engine_id" ;; esac
    printf 'createUser -e %s %s SHA-256 "%s" AES "%s"\n' \
      "$engine_id" "$security_name" "$auth_passphrase" "$priv_passphrase" >> "$persistent_config"
  done
  IFS=$old_ifs
  printf '%s' "$credential_hash" > "$credential_marker"
  chmod 600 "$credential_marker"
fi

retry-queue.sh &
echo "SNMPv3 Trap 受信開始: node=${RECEIVER_NODE:-unknown}, listen=udp:1162, securityLevel=authPriv"
exec snmptrapd -f -Lo -On udp:1162
