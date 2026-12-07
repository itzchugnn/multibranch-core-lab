#!/usr/bin/env bash
set -euo pipefail

# Runs SQL benchmark queries inside the lab1-mssql container and captures:
#   1) STATISTICS IO + STATISTICS TIME metrics (logical reads, CPU ms, elapsed ms)
#   2) Actual Execution Plan XML (.sqlplan) viewable in SSMS / Azure Data Studio
#
# Usage:
#   ./scripts/bench/run_query_benchmark.sh <baseline|optimized> [cold|warm]

STAGE="${1:-baseline}"
CACHE_MODE="${2:-cold}"
DB_NAME="${MSSQL_DB_NAME:-MultiBranchLab}"
SA_PASSWORD="${MSSQL_SA_PASSWORD:?MSSQL_SA_PASSWORD must be set}"
CONTAINER="${MSSQL_CONTAINER:-lab1-mssql}"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_DIR="docs/artifacts/plans/${STAGE}_${CACHE_MODE}_${TIMESTAMP}"

mkdir -p "${OUT_DIR}"

shopt -s nullglob
QUERY_FILES=(scripts/bench/queries/*.sql)
if [ ${#QUERY_FILES[@]} -eq 0 ]; then
  echo "[bench] No .sql files found in scripts/bench/queries/. Add Q1-Q4 query scripts in Phase 2/3."
  exit 0
fi

for qfile in "${QUERY_FILES[@]}"; do
  qname="$(basename "${qfile}" .sql)"
  echo "[bench] Running ${qname} (stage=${STAGE}, cache=${CACHE_MODE})..."

  if [ "${CACHE_MODE}" = "cold" ]; then
    docker exec "${CONTAINER}" /opt/mssql-tools18/bin/sqlcmd \
      -S localhost -U sa -P "${SA_PASSWORD}" -d "${DB_NAME}" -C -b \
      -Q "CHECKPOINT; DBCC DROPCLEANBUFFERS;" > /dev/null
  fi

  # 1. Capture STATISTICS IO and STATISTICS TIME
  docker exec "${CONTAINER}" /opt/mssql-tools18/bin/sqlcmd \
    -S localhost -U sa -P "${SA_PASSWORD}" -d "${DB_NAME}" -C -b \
    -Q "SET NOCOUNT ON; SET STATISTICS IO, TIME ON; :r /workspace/bench/queries/${qname}.sql" \
    > "${OUT_DIR}/${qname}_stats.txt" 2>&1 || true

  # 2. Capture Actual Execution Plan XML (.sqlplan)
  docker exec "${CONTAINER}" /opt/mssql-tools18/bin/sqlcmd \
    -S localhost -U sa -P "${SA_PASSWORD}" -d "${DB_NAME}" -C -b -y 0 \
    -Q "SET NOCOUNT ON; SET STATISTICS XML ON; :r /workspace/bench/queries/${qname}.sql" \
    > "${OUT_DIR}/${qname}_raw_plan.txt" 2>&1 || true

  echo "[bench] Saved output to ${OUT_DIR}/${qname}_stats.txt"
done

echo "[bench] Completed stage='${STAGE}' (${CACHE_MODE}). Review outputs in ${OUT_DIR}."
