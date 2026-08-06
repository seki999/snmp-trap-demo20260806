#!/bin/sh
set -eu

bundle_directory="${MIB_BUNDLE_DIRECTORY:-/opt/snmp/mibs}"
[ -d "$bundle_directory" ] || { echo "MIB Bundle がありません: $bundle_directory" >&2; exit 1; }
[ -f "$bundle_directory/manifest.sha256" ] || { echo "MIB Manifest がありません" >&2; exit 1; }

(cd "$bundle_directory" && sha256sum -c manifest.sha256)
MIBDIRS="$bundle_directory:$bundle_directory/ietf:$bundle_directory/vendor" \
MIBS=ALL snmptranslate -Tz >/dev/null
validate-dictionary.sh
echo "MIB Bundle 検証成功: $bundle_directory"
