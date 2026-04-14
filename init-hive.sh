#!/bin/bash
set -euo pipefail

TARGET_DATE=${1:-}

echo "执行 1_ods_user_behavior.sql..."
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root -f /opt/hive/scripts/1_ods_user_behavior.sql

echo "执行 2_dwd_user_behavior.sql..."
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root -f /opt/hive/scripts/2_dwd_user_behavior.sql

echo "执行 3_dws_user_metrics.sql..."
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root -f /opt/hive/scripts/3_dws_user_metrics.sql

echo "执行 4_dws_offline_sample.sql..."
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root -f /opt/hive/scripts/4_dws_offline_sample.sql

echo "Offline Data Warehouse initialization complete!"
if [[ -n "${TARGET_DATE}" ]]; then
  ./run-hive-etl.sh "${TARGET_DATE}"
else
  ./run-hive-etl.sh
fi
