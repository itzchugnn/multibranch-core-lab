#!/usr/bin/env bash
set -euo pipefail

# Extracts recent XML Deadlock Graphs from MS SQL Server's default system_health Extended Events session.
SA_PASSWORD="${MSSQL_SA_PASSWORD:?MSSQL_SA_PASSWORD must be set}"
CONTAINER="${MSSQL_CONTAINER:-lab1-mssql}"
OUT_FILE="docs/artifacts/plans/deadlock_graphs_$(date -u +%Y%m%dT%H%M%SZ).xml"

mkdir -p "$(dirname "${OUT_FILE}")"

docker exec "${CONTAINER}" /opt/mssql-tools18/bin/sqlcmd \
  -S localhost -U sa -P "${SA_PASSWORD}" -C -b -y 0 \
  -Q "
  SET NOCOUNT ON;
  SELECT TOP 5
      CAST(event_data AS XML).value('(event/@timestamp)[1]', 'datetime2') AS event_time_utc,
      CAST(event_data AS XML).query('(event/data[@name=\"xml_report\"]/value/deadlock)[1]') AS deadlock_graph
  FROM sys.fn_xe_file_target_read_file('system_health*.xel', NULL, NULL, NULL)
  WHERE object_name = 'xml_deadlock_report'
  ORDER BY event_time_utc DESC;
  " > "${OUT_FILE}"

echo "[bench] Deadlock report exported to ${OUT_FILE}"
