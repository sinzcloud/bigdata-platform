@echo off
setlocal
chcp 65001 >nul

if "%~1"=="" (
  for /f "delims=" %%D in ('powershell -NoProfile -Command "Write-Output ((Get-Date).AddDays(-1).ToString('yyyy-MM-dd'))"') do set "TARGET_DATE=%%D"
) else (
  set "TARGET_DATE=%~1"
)

if "%TARGET_DATE%"=="" (
  echo Cannot determine the target date; please provide YYYY-MM-DD.
  exit /b 1
)

echo Running Hive ETL for %TARGET_DATE%...
docker exec -i hive-server /opt/hive/bin/beeline -u jdbc:hive2://localhost:10000 -n root --hivevar etl_date=%TARGET_DATE% -f /opt/hive/scripts/daily_etl.sql

endlocal
