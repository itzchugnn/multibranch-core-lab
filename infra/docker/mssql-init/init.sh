#!/usr/bin/env bash
set -euo pipefail

echo "[mssql-init] Initializing database '${MSSQL_DB_NAME}', RCSI, Query Store, and logins..."

/opt/mssql-tools18/bin/sqlcmd \
  -S mssql \
  -U sa \
  -P "${MSSQL_SA_PASSWORD}" \
  -C \
  -b \
  -v DB_NAME="${MSSQL_DB_NAME}" \
  -v APP_USER="${MSSQL_APP_USER}" \
  -v APP_PASSWORD="${MSSQL_APP_PASSWORD}" \
  -v READONLY_USER="${MSSQL_READONLY_USER}" \
  -v READONLY_PASSWORD="${MSSQL_READONLY_PASSWORD}" \
  -i /init/init.sql

echo "[mssql-init] Database initialization completed successfully."
