#!/bin/sh
set -eu

secret_file="${ORACLE_APP_PASSWORD_FILE:-/run/secrets/oracle_app_password}"
app_user="${ORACLE_APP_USER:-snmpuser}"
pdb_name="${ORACLE_PDB_NAME:-FREEPDB1}"

if [ ! -r "$secret_file" ]; then
  echo "Oracle app password secret is not readable: $secret_file" >&2
  exit 1
fi

app_password=$(cat "$secret_file")
case "$app_password" in
  *[!A-Za-z0-9_-]*|'')
    echo "Oracle app password must be a non-empty base64url value." >&2
    exit 1
    ;;
esac

sqlplus -s "/ as sysdba" <<SQL
WHENEVER SQLERROR EXIT SQL.SQLCODE
ALTER SESSION SET CONTAINER=$pdb_name;
ALTER USER $app_user IDENTIFIED BY "$app_password";
EXIT;
SQL

echo "Oracle application account password rotation completed."
