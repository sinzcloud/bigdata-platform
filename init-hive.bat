@echo off
echo Waiting for HiveServer2 to fully initialize (this may take a few minutes)...
timeout /t 30

echo Executing 1_ods_user_behavior.sql...
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root -f /opt/hive/scripts/1_ods_user_behavior.sql

echo Executing 2_dwd_user_behavior.sql...
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root -f /opt/hive/scripts/2_dwd_user_behavior.sql

echo Executing 3_dws_user_metrics.sql...
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root -f /opt/hive/scripts/3_dws_user_metrics.sql

echo Executing 4_dws_offline_sample.sql...
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root -f /opt/hive/scripts/4_dws_offline_sample.sql

echo ====================================
echo Offline Data Warehouse initialization complete!
call run-hive-etl.bat %1
pause
