# 项目架构概览

本工程通过 Docker 构建了一个 Kafka→Flink/Redis 与 Kafka→Flume→HDFS→Hive 的 Lambda 架构，最近已将 Spark 和 HBase 同步集成用于业务数据处理。下面用中文逐项说明：

## 核心链路
1. **数据采集 + Kafka**：`data-collector` 提供 POST 接口，将 `userId/itemId/behavior` 写入 Kafka 主题 `user_behavior_logs`，Kafka/Zookeeper 由 `docker-compose.yml` 启动并加入 `bigdata-network`。
2. **实时计算（Flink + Redis）**：`realtime-compute` 运行在 Flink JobManager/TaskManager 上，消费 Kafka，计算 PV/UV，并写入 Redis 为实时 Dashboard 提供数据。
3. **日志入湖（Flume + HDFS）**：`docker-compose-offline.yml` 拉起 HDFS、Hive 和 Flume Agent（`hive-warehouse/flume-kafka-to-hdfs.conf`），将 Kafka 日志写到 `/warehouse/ods/user_behavior/%Y-%m-%d`。
4. **Hive 批 ETL**：`hive-warehouse/daily_etl.sql` 负责 ODS→DWD→DWS 聚合，`run-hive-etl.bat`/`.sh` 通过 Beeline 带入 `etl_date` 执行，每晚完成一次批处理。
5. **Spark 批处理 + HBase 存储**：现在在 `docker-compose.yml` 增加 Spark master/worker，`docker-compose-offline.yml` 增加 HBase master/regionserver 及 zookeeper。Spark 可通过 `spark-submit --master spark://spark-master:7077` 读取 Kafka/HDFS 数据，计算宽表并写入 HBase（可用 Phoenix 或 spark-hbase-connector）。HBase 表由 `data-service` 通过 Spring Data HBase 或 Phoenix 读取，实现低延迟查询，同时 Hive 仍旧保留历史报表。

## 启动步骤
1. `docker network create bigdata-network`（仅需执行一次）。  
2. `docker compose -f docker-compose.yml up -d`：启动 Kafka、Redis、Flink、Spark 等流处理/批处理组件。  
3. `mvn -pl data-collector,data-service clean package -DskipTests`，运行两个 Spring Boot 服务，或 `mvn spring-boot:run` 直接启动。  
4. `docker compose -f docker-compose-offline.yml up -d`：启动 HDFS/Hive/Flume 和 HBase（含 zookeeper）。  
5. `run-hive-etl.bat YYYY-MM-DD` / `./run-hive-etl.sh YYYY-MM-DD`，按日期执行 Hive ETL，并可在 ETL 结束后触发 Spark 作业同步 HBase（通过 shell 脚本或调度平台）。

## 监控与排查
* Kafka UI（`localhost:8082`）、Flink UI（`localhost:8081`）、Spark UI（`localhost:8083`）、Hive UI（`localhost:9870`）。  
* `docker logs flume`、`docker exec -it namenode hdfs dfs -ls /warehouse/ods/...` 检查 HDFS 写入；`hbase shell` 可验证 HBase 表数据。  
* 手动触发 ETL：`docker exec -it hive-server beeline -u jdbc:hive2://localhost:10000 -n root -f hive-warehouse/daily_etl.sql`，查看详细错误。

## 已完成
- 项目文档补充了 Spark/HBase 集成及整体数据流程。  
- `run-hive-etl.bat` 现在提示友好，支持参数并自动推断昨天的日期。  
- Spark master/worker 与 HBase master/regionserver 服务均已加入 Compose，Kafka→Flume→Hive 以及 Spark/HBase 之间的数据通道已经就绪。

## 待推进
1. 修复 Docker 访问权限（`C:\Users\Administrator\.docker\config.json`）以便运行 `docker exec hive-server`/`flume` 等命令。  
2. 每晚 ETL 后通过 Spark 作业生成宽表并写入 HBase，`data-service` 调用 HBase API（Spring Data HBase、Phoenix）以支持低延迟业务查询，同时保留 Hive 接口作为历史查询。  
3. 清理 Hive 旧分区或放宽 `/user/hive/warehouse/.../dws_traffic_summary_1d` 权限，避免 `MoveTask rename returned false`。  
4. 保障 Spark 作业能访问 Kafka/HDFS：`spark-submit` 命令中需把 `--conf spark.hadoop.fs.defaultFS=hdfs://namenode:9000` 与 Kafka 连接参数传进去。
