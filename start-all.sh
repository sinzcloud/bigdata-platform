#!/bin/bash
echo "=========================================="
echo "    Big Data Platform Build & Run Script  "
echo "=========================================="

echo "0. Cleaning previous Docker state…"
docker-compose down -v --remove-orphans >/dev/null 2>&1 || true
docker compose -f docker-compose-offline.yml down -v --remove-orphans >/dev/null 2>&1 || true
docker network rm bigdata_bigdata-network bigdata-network >/dev/null 2>&1 || true

# Force Java 17 for Maven and Run execution
export JAVA_HOME="/c/Program Files/Java/jdk-17"
export PATH="$JAVA_HOME/bin:$PATH"

echo "1. Building Maven Projects..."
mvn clean package -DskipTests

echo "2. Starting Infrastructure (Kafka, Zookeeper, Redis, Flink)..."
docker-compose up -d

echo "3. Waiting for components to initialize (15s)..."
sleep 15

echo "3.5 Creating Kafka Topic automatically..."
docker exec kafka kafka-topics --create --topic user_behavior_logs --bootstrap-server localhost:9092 --partitions 1 --replication-factor 1 --if-not-exists

echo "4. Starting offline ecosystem (HDFS/Hive/Flume)..."
docker network create bigdata_bigdata-network >/dev/null 2>&1 || true
docker network create bigdata-network >/dev/null 2>&1 || true
docker-compose -f docker-compose-offline.yml up -d
echo "Waiting for Hive/HDFS services to stabilize (20s)..."
sleep 20
echo "4.5 Initializing Hive catalogue and ETL..."
./init-hive.sh

echo "5. Spring Boot Data Collector starting in background on port 8080..."
nohup java -jar data-collector/target/data-collector-1.0.0-SNAPSHOT.jar > collector.log 2>&1 &
echo "Data Collector is running! Push logs to http://localhost:8080/api/logs/collect"

echo "6. Spring Boot Data Service starting in background on port 9090..."
nohup java --add-opens java.base/java.nio=ALL-UNNAMED -jar data-service/target/data-service-1.0.0-SNAPSHOT.jar > service.log 2>&1 &
echo "Data Service is running! Check metrics at http://localhost:9090/api/dashboard/realtime-metrics?timestamp=xxx"

echo "=========================================="
echo "7. Flink Realtime Compute Job starting in background..."
nohup java --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.util=ALL-UNNAMED --add-opens java.base/java.lang.reflect=ALL-UNNAMED -cp realtime-compute/target/realtime-compute-1.0.0-SNAPSHOT.jar com.bigdata.compute.RealtimeComputeJob > flink.log 2>&1 &
echo "=========================================="
echo "All services started successfully!"
echo "- Data Collector: http://localhost:8080/api/logs/collect"
echo "- Data Service:   http://localhost:9090"
echo "- Flink Web UI:   http://localhost:8081"
echo "- Kafka Web UI:   http://localhost:8082"
echo "=========================================="
