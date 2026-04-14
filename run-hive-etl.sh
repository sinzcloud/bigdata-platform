#!/bin/bash
set -euo pipefail

TARGET_DATE="${1:-$(date -d 'yesterday' +%F)}"

echo "Running Hive ETL pipeline for ${TARGET_DATE}..."
docker exec -i hive-server /opt/hive/bin/beeline \
  -u jdbc:hive2://localhost:10000 \
  -n root \
  --hivevar etl_date="${TARGET_DATE}" \
  -f /opt/hive/scripts/daily_etl.sql
