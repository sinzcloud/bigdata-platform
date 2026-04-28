# 大数据实时/离线一体化分析平台

本项目是一个基于 **Spring Boot + Kafka + Flink + HDFS + Hive** 构建的尚硅谷企业级**实时/离线一体化大数据平台**，用于用户行为日志采集、实时计算及离线数仓分析。

## 项目结构

```
bigdata/
├── docker-compose.yml                 # 基础组件环境 (Kafka, Zookeeper, Redis, Flink)
├── docker-compose-offline.yml         # 离线数仓环境 (HDFS, Hive, Flume)
├── pom.xml                            # Maven 父工程
├── data-collector/                    # [子模块] Spring Boot 数据采集 API (发送到 Kafka)
├── realtime-compute/                  # [子模块] Flink 实时计算任务 (Kafka -> Flink -> Redis)
├── data-service/                      # [子模块] Spring Boot 数据服务 API (查询 Redis / Hive)
├── hive-warehouse/                    # [目录] 离线数仓 Hive 建表 SQL + Flume 配置文件
├── run-hive-etl.bat/sh                # 脚本: 执行每日 Hive ETL 任务
└── start-all.bat/sh                   # 脚本: 一键启动所有服务
```

## 环境依赖
* Java 17+
* Maven 3.8+
* Docker & docker-compose

## 运行与部署指南

### 1. 启动基础基础设施
启动 Kafka, Zookeeper, Redis, Flink (JobManager/TaskManager), Kafka UI等组件。
确保先创建网络：
```bash
docker network create bigdata-network
docker-compose up -d
```

### 2. 启动数据采集服务 (Data Collector)
该服务负责接收前端日志并发送至 Kafka。

```bash
cd data-collector
mvn clean package -DskipTests
java -jar target/data-collector-1.0.0-SNAPSHOT.jar
# 或者直接使用 Maven 运行: mvn spring-boot:run
```

**测试接口:**
`POST http://localhost:8080/api/logs/collect`
Body: `{ "userId": "1001", "itemId": "2001", "behavior": "click" }`

### 3. 部署 Flink 实时计算任务
将编译后的 Jar 包提交到 Flink 集群，或在 IDE 中直接运行。

```bash
cd realtime-compute
mvn clean package -DskipTests
```

**提交方式:**
1. **IDE 运行**: 直接运行 [RealtimeComputeJob.main()](file://d:\Workspace\sinzcloud\bigdata\realtime-compute\src\main\java\com\bigdata\compute\RealtimeComputeJob.java#L30-L99)
2. **集群提交**: 将 `target/realtime-compute-1.0.0-SNAPSHOT.jar` 上传至 Flink Web UI 或使用命令行提交。

### 4. 离线数据仓库 (Hive Warehouse)
使用 Flume 消费 Kafka 数据写入 HDFS，并通过 Hive 进行 ETL 处理。

1. 启动离线环境:
   ```bash
   docker-compose -f docker-compose-offline.yml up -d
   ```
2. 配置 Flume:
   确保 [flume-kafka-to-hdfs.conf](file://d:\Workspace\sinzcloud\bigdata\hive-warehouse\flume-kafka-to-hdfs.conf) 正确配置了 Kafka Source 和 HDFS Sink。
3. 执行 ETL:
   运行 [run-hive-etl.bat](file://d:\Workspace\sinzcloud\bigdata\run-hive-etl.bat) (Windows) 或 [run-hive-etl.sh](file://d:\Workspace\sinzcloud\bigdata\run-hive-etl.sh) (Linux/Mac)，该脚本会调用 [daily_etl.sql](file://d:\Workspace\sinzcloud\bigdata\hive-warehouse\daily_etl.sql) 生成 DWD/DWS 层数据。

### 5. 启动数据查询服务 (Data Service)
该服务提供 API 供前端大屏展示，数据来源于 Redis (实时) 和 Hive (离线)。

```bash
cd data-service
mvn clean package -DskipTests
java -jar target/data-service-1.0.0-SNAPSHOT.jar
# 或者直接使用 Maven 运行: mvn spring-boot:run
```

**查询接口:**
`GET http://localhost:9090/api/dashboard/realtime-metrics?timestamp=xxx`

## ⚠️ 避坑与部署关键提示 (Troubleshooting)

1. **Docker 网络问题**: 
   如果容器间无法通信，请先执行 `docker network create bigdata-network`，并确保所有 [docker-compose.yml](file://d:\Workspace\sinzcloud\bigdata\docker-compose.yml) 中的服务都加入该网络。

2. **Hive ETL 报错**: 
   如果出现 `MoveTask rename returned false` 错误，通常是因为 HDFS 权限问题或分区已存在。
   * 解决方案: 删除 HDFS 目标分区目录 `/user/hive/warehouse/.../dt=YYYY-MM-DD`，或者执行 `hdfs dfs -chmod -R 777 /user/hive/warehouse`。

3. **Flume 无法写入**: 
   * 检查 `docker logs flume` 查看是否有连接 Kafka 失败或 HDFS 权限错误的日志。
   * 确保 Kafka Topic 已创建且 Flume 配置中的 Broker 地址正确。

4. **端口冲突**: 
   确保本地机器未占用 8080, 9090, 8081 (Flink UI), 9092 (Kafka) 等端口。
```