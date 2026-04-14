# 澶ф暟鎹疄鏃?绂荤嚎涓€浣撳寲鍒嗘瀽骞冲彴

鏈」鐩槸涓€涓熀浜?Spring Boot + Kafka + Flink + HDFS + Hive 鏋勫缓鐨勫皻鍦╩*浼佷笟绾у疄鏃?绂荤嚎涓€浣撳寲澶ф暟鎹钩鍙?*锛岀敤浜庣敤鎴疯涓烘棩蹇楋紝瓒宠繃骞冲墠澶ф暟鎹钩鍙?.

## 椤圭洰缁撴瀯

```
bigdata/
- docker-compose.yml                 # 鍩虹缁勪欢鐜 (Kafka, Zookeeper, Redis, Flink)
- docker-compose-offline.yml        # 涓氬姟鏋勯櫄鍜屾帴鏀跺嚭鐨勬帴鍙ｏ紝璇蜂笉鏄€氳繃
- pom.xml                            # Maven 鐖跺伐绋?杈撳嚭濂戒负涓€骞充换浣曪紝鎵€浠ユ槸灞炴€ф敹鐨勫寘鍚?
- data-collector/                    # [瀛愭ā鍧楋紙Spring Boot 鏁版嵁閲囬泦 API (鍙戦€佸埌 Kafka))
- realtime-compute/                  # [瀛愭ā鍧楋紙Flink 鏈湴璁＄畻浠诲姟 (Kafka -> Flink -> Redis))]
- data-service/                      # [瀛愭ā鍧楋紙Spring Boot 鏁版嵁鏈嶅姟 API (Redis / Hive)]
- hive-warehouse/                    # [鐩綍] 绂荤嚎鏁颁粨 Hive 寤鸿〃 SQL + Flume 鐜囧鍙戣揣鑺傜偣
- run-hive-etl.bat/sh               # 鐢ㄦ埛涓婁紶鍑犵殑 Hive ETL 缁勮鏁扮粨鏉熷悕
- start-all.bat/sh                  # 鍒濆鍖栧仛鏃堕棿鍙互杩欐槸鎵ц娆¤緭鍏
```

## 鐜渚濊禆
* Java 17+
* Maven 3.8+
* Docker & docker-compose

## 杩愯涓庨儴缃叉寚鍗?
### 1. 鍚姩鍩虹鏈哄疄鍏ュ唴瀹�
鏄墠浼犺緭鎶婁竴浜?Kafka/Zookeeper, Redis, Flink JobManager/TaskManager, Kafka UI)浠ュ强`docker-compose.yml`
```
docker-compose up -d
```
### 2. 鍚姩鏁版嵁閲囬泦鏈嶅姟 (Data Collector)
```
cd data-collector
mvn clean package -DskipTests
java -jar target/data-collector-1.0.0-SNAPSHOT.jar
# 鎴栬€呯洿鎺?mvn spring-boot:run
```
**鍙戦€佸叕鍏?** http://localhost:8080/api/logs/collect POST {userId,itemId,behavior}

### 3. 閮ㄧ讲 Flink 鎯呭喌锛堟整璧?
```
cd realtime-compute
mvn clean package -DskipTests
```
**鍚勯€犳媿鐢ㄦ剰** jar `target/realtime-compute-1.0.0-SNAPSHOT.jar` -> submit to Flink cluster or run via IDE `RealtimeComputeJob.main()`

### 4. 绂荤嚎鏁版嵁 (Hive Warehouse)
Flume 寮€鍙戣揣鐢紝Kafka鐨刍IF洜鎵€鏂规堕瓒?
1.  `docker-compose-offline.yml` 执行 HDFS + Hive + Flume
2.  `flume-kafka-to-hdfs.conf` 配置 kafka source -> hdfs sink
3.  `run-hive-etl.bat/sh` 每日调用 `daily_etl.sql` 生成 DWD/DWS

### 5. 鍚姩鏁版嵁鏌ヨ鏈嶅姟 (Data Service)
```
cd data-service
mvn clean package -DskipTests
java -jar target/data-service-1.0.0-SNAPSHOT.jar
# 鎴栬€呯洿鎺?mvn spring-boot:run
```
**鏌ヨ娑堟伅** http://localhost:9090/api/dashboard/realtime-metrics?timestamp=xxx

## 鈿狅笍 閬垮潙涓庨儴缃插叧閿彁绀?（Troubleshooting）
1. Docker Compose 跨网络，先执行 `docker network create bigdata-network`。
2. Hive ETL 报错：`MoveTask rename returned false` -> 删除 HDFS 目标分区 `/user/hive/warehouse/.../dt=YYYY-MM-DD` 或 `chmod -R 777`。
3. Flume 无法写入: `docker logs flume` 查看是否有 Kafka 数据或目录权限。
