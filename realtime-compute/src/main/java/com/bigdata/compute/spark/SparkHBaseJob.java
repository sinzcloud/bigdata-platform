package com.bigdata.compute.spark;

import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.client.Connection;
import org.apache.hadoop.hbase.client.ConnectionFactory;
import org.apache.hadoop.hbase.client.Put;
import org.apache.hadoop.hbase.client.Result;
import org.apache.hadoop.hbase.client.Table;
import org.apache.hadoop.hbase.util.Bytes;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.SparkSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public class SparkHBaseJob {
    private static final Logger log = LoggerFactory.getLogger(SparkHBaseJob.class);

    public static void main(String[] args) {
        Map<String, String> params = parseArgs(args);
        String targetDate = params.getOrDefault("date", LocalDate.now().minusDays(1).format(DateTimeFormatter.ISO_DATE));
        String masterUrl = params.getOrDefault("spark.master", "spark://spark-master:7077");
        String hiveUrl = params.getOrDefault("hive.url", "jdbc:hive2://hive-server:10000/bigdata_warehouse");
        String hiveUser = params.getOrDefault("hive.user", "root");
        String hivePassword = params.getOrDefault("hive.password", "");
        String hiveDriver = params.getOrDefault("hive.driver", "org.apache.hive.jdbc.HiveDriver");
        String hbaseQuorum = params.getOrDefault("hbase.quorum", "hbase-zookeeper");
        String hbaseClientPort = params.getOrDefault("hbase.client.port", "2181");
        String hbaseTable = params.getOrDefault("hbase.table", "dws_metrics");

        log.info("Starting Spark job for dt={} (master={})", targetDate, masterUrl);

        SparkSession spark = SparkSession.builder()
                .appName("SparkHBaseWideTableJob")
                .master(masterUrl)
                .config("spark.hadoop.fs.defaultFS", "hdfs://namenode:9000")
                .config("spark.sql.catalogImplementation", "in-memory")
                .getOrCreate();

        String query = String.format("(SELECT dt, pv, uv, buy_count, cart_count FROM dws_traffic_summary_1d WHERE dt = '%s') tmp", targetDate);
        Dataset<Row> metrics = spark.read()
                .format("jdbc")
                .option("url", hiveUrl)
                .option("dbtable", query)
                .option("user", hiveUser)
                .option("password", hivePassword)
                .option("driver", hiveDriver)
                .load();

        metrics.foreachPartition(partition -> {
            Configuration hbaseConf = HBaseConfiguration.create();
            hbaseConf.set("hbase.zookeeper.quorum", hbaseQuorum);
            hbaseConf.set("hbase.zookeeper.property.clientPort", hbaseClientPort);
            try (Connection connection = ConnectionFactory.createConnection(hbaseConf);
                 Table table = connection.getTable(TableName.valueOf(hbaseTable))) {
                partition.forEachRemaining(row -> writeRow(row, table));
            } catch (IOException ex) {
                log.error("Failed to write partition to HBase for date {}: {}", targetDate, ex.getMessage(), ex);
            }
        });

        spark.close();
        log.info("Spark HBase job finished for {}", targetDate);
    }

    private static void writeRow(Row row, Table table) {
        try {
            String dt = row.getAs("dt");
            Put put = new Put(Bytes.toBytes(dt));
            put.addColumn(Bytes.toBytes("cf"), Bytes.toBytes("pv"), Bytes.toBytes(toLong(row, "pv")));
            put.addColumn(Bytes.toBytes("cf"), Bytes.toBytes("uv"), Bytes.toBytes(toLong(row, "uv")));
            put.addColumn(Bytes.toBytes("cf"), Bytes.toBytes("buy_count"), Bytes.toBytes(toLong(row, "buy_count")));
            put.addColumn(Bytes.toBytes("cf"), Bytes.toBytes("cart_count"), Bytes.toBytes(toLong(row, "cart_count")));
            table.put(put);
        } catch (IOException ex) {
            log.error("Error writing row {} to HBase: {}", row, ex.getMessage(), ex);
        }
    }

    private static long toLong(Row row, String fieldName) {
        if (!Arrays.asList(row.schema().fieldNames()).contains(fieldName)) {
            return 0L;
        }
        Object value = row.getAs(fieldName);
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private static Map<String, String> parseArgs(String[] args) {
        Map<String, String> params = new HashMap<>();
        Arrays.stream(args)
                .filter(arg -> arg != null && arg.contains("="))
                .forEach(arg -> {
                    String[] split = arg.split("=", 2);
                    params.put(split[0].replaceFirst("^--?", ""), split[1]);
                });
        return params;
    }
}
