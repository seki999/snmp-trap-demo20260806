#!/bin/sh
set -eu

project_root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
secret_directory="$project_root/runtime-secrets"
umask 077
mkdir -p "$secret_directory"

for secret_name in oracle_password oracle_app_password trap_api_token web_viewer_password snmpv3_auth_passphrase snmpv3_priv_passphrase; do
  secret_path="$secret_directory/$secret_name"
  rotate_secret=false
  case "$secret_name" in snmpv3_*) [ "${ROTATE_SNMP:-false}" = "true" ] && rotate_secret=true ;; esac
  [ "$secret_name" != "web_viewer_password" ] || [ "${ROTATE_WEB:-false}" != "true" ] || rotate_secret=true
  if [ "$rotate_secret" = "true" ] || [ ! -f "$secret_path" ]; then
    openssl rand -base64 32 | tr '+/' '-_' | tr -d '=\r\n' > "$secret_path"
    echo "Secret を生成またはローテーションしました: runtime-secrets/$secret_name"
  else
    echo "既存 Secret を保持します: runtime-secrets/$secret_name"
  fi
done
