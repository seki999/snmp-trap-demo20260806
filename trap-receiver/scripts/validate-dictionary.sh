#!/bin/sh
set -eu

trap_dictionary="${TRAP_DICTIONARY:-/etc/snmp-trap-demo/dictionary/trap-definitions.tsv}"
varbind_dictionary="${VARBIND_DICTIONARY:-/etc/snmp-trap-demo/dictionary/varbind-definitions.tsv}"

fail() {
  echo "辞書検証失敗: $*" >&2
  exit 1
}

[ -r "$trap_dictionary" ] || fail "Trap 定義を読み込めません: $trap_dictionary"
[ -r "$varbind_dictionary" ] || fail "VB 定義を読み込めません: $varbind_dictionary"

# 空行とコメントを除外した上で、列数、OID、列挙値、重複キーを検査する。
awk -F '|' '
  /^[[:space:]]*($|#)/ { next }
  NF != 4 { printf "Trap 定義の列数が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $1 !~ /^[0-9]+(\.[0-9]+)+$/ { printf "Trap OID が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $2 !~ /^[A-Za-z][A-Za-z0-9]*$/ { printf "Trap 名が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $3 !~ /^[A-Z][A-Z0-9_]*$/ { printf "eventType が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $4 !~ /^(INFO|WARNING|CRITICAL)$/ { printf "severity が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  seen_oid[$1]++ { printf "Trap OID が重複しています: %s\n", $1 > "/dev/stderr"; exit 1 }
  seen_name[$2]++ { printf "Trap 名が重複しています: %s\n", $2 > "/dev/stderr"; exit 1 }
  seen_event[$3]++ { printf "eventType が重複しています: %s\n", $3 > "/dev/stderr"; exit 1 }
  { count++ }
  END { if (count == 0) { print "Trap 定義が空です" > "/dev/stderr"; exit 1 } }
' "$trap_dictionary" || fail "Trap 定義の形式または一意性が不正です"

awk -F '|' '
  /^[[:space:]]*($|#)/ { next }
  NF != 6 { printf "VB 定義の列数が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $1 !~ /^[0-9]+(\.[0-9]+)+$/ { printf "VB OID が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $2 !~ /^[A-Za-z][A-Za-z0-9]*$/ { printf "VB シンボルが不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $3 !~ /^[A-Za-z][A-Za-z0-9]*$/ { printf "JSON 項目名が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $3 !~ /^(deviceId|deviceName|eventType|severity|temperature|message|eventTime|eventId)$/ { printf "未実装の JSON 項目です（行 %d）: %s\n", NR, $3 > "/dev/stderr"; exit 1 }
  $4 !~ /^(true|false)$/ { printf "required が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $5 !~ /^(string|number|datetime|uuid)$/ { printf "valueType が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  $6 !~ /^[1-9][0-9]*$/ { printf "maxLength が不正です（行 %d）\n", NR > "/dev/stderr"; exit 1 }
  seen_oid[$1]++ { printf "VB OID が重複しています: %s\n", $1 > "/dev/stderr"; exit 1 }
  seen_symbol[$2]++ { printf "VB シンボルが重複しています: %s\n", $2 > "/dev/stderr"; exit 1 }
  seen_json[$3]++ { printf "JSON 項目名が重複しています: %s\n", $3 > "/dev/stderr"; exit 1 }
  { count++ }
  END { if (count == 0) { print "VB 定義が空です" > "/dev/stderr"; exit 1 } }
' "$varbind_dictionary" || fail "VB 定義の形式または一意性が不正です"

# 辞書の OID と MIB を相互検証し、片方だけが更新されたイメージを作らせない。
while IFS='|' read -r oid trap_name event_type severity; do
  case "$oid" in ''|'#'*) continue ;; esac
  translated=$(snmptranslate -On "SNMP-TRAP-PRODUCTION-MIB::$trap_name") \
    || fail "MIB に Trap 名がありません: $trap_name"
  [ "${translated#.}" = "${oid#.}" ] \
    || fail "Trap 定義と MIB の OID が不一致です: $trap_name ($oid / $translated)"
done < "$trap_dictionary"

while IFS='|' read -r oid symbol json_field required value_type max_length; do
  case "$oid" in ''|'#'*) continue ;; esac
  translated=$(snmptranslate -On "SNMP-TRAP-PRODUCTION-MIB::$symbol") \
    || fail "MIB に VB シンボルがありません: $symbol"
  [ "${translated#.}" = "${oid#.}" ] \
    || fail "VB 定義と MIB の OID が不一致です: $symbol ($oid / $translated)"
done < "$varbind_dictionary"

echo "辞書検証成功: Trap 定義と VB 定義は MIB と整合しています"
