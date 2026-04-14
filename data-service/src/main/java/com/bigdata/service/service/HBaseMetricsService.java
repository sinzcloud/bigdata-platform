package com.bigdata.service.service;

import org.apache.hadoop.hbase.TableName;
import org.apache.hadoop.hbase.client.Connection;
import org.apache.hadoop.hbase.client.Get;
import org.apache.hadoop.hbase.client.Result;
import org.apache.hadoop.hbase.client.Table;
import org.apache.hadoop.hbase.util.Bytes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class HBaseMetricsService implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(HBaseMetricsService.class);
    private static final ExecutorService HBASE_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "hbase-metrics-retriever");
        thread.setDaemon(true);
        return thread;
    });
    @Value("${hbase.metrics.fetch-timeout-ms:4000}")
    private long fetchTimeoutMs;

    private final Connection hbaseConnection;
    private final String metricsTable;

    public HBaseMetricsService(@Nullable Connection hbaseConnection,
                               @Value("${hbase.table.metrics}") String metricsTable) {
        this.hbaseConnection = hbaseConnection;
        this.metricsTable = metricsTable;
    }

    public Map<String, Object> fetchMetrics(String date) {
        if (hbaseConnection == null) {
            return createUnavailableResponse(date, "HBase connection is unavailable");
        }
        try {
            Future<Map<String, Object>> future = HBASE_EXECUTOR.submit(() -> readFromHBase(date));
            return future.get(fetchTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException ex) {
            log.warn("Timed out waiting for HBase metrics for date {} after {}ms", date, fetchTimeoutMs);
            return createUnavailableResponse(date, "HBase metrics timeout");
        } catch (ExecutionException ex) {
            log.error("Failed to execute HBase fetch task", ex.getCause());
            return createUnavailableResponse(date, "Unable to read metrics from HBase");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Interrupted while fetching HBase metrics for {}", date, ex);
            return createUnavailableResponse(date, "HBase metrics interrupted");
        }
    }

    private Map<String, Object> readFromHBase(String date) throws IOException {
        Map<String, Object> resultMap = new HashMap<>();
        resultMap.put("date", date);
        try (Table table = hbaseConnection.getTable(TableName.valueOf(metricsTable))) {
            Get get = new Get(Bytes.toBytes(date));
            Result result = table.get(get);
            if (result.isEmpty()) {
                resultMap.put("message", "No HBase metrics found for " + date);
                return resultMap;
            }
            resultMap.put("pv", toLong(result, "pv"));
            resultMap.put("uv", toLong(result, "uv"));
            resultMap.put("buy_count", toLong(result, "buy_count"));
            resultMap.put("cart_count", toLong(result, "cart_count"));
            return resultMap;
        }
    }

    private long toLong(Result result, String qualifier) {
        byte[] value = result.getValue(Bytes.toBytes("cf"), Bytes.toBytes(qualifier));
        if (value == null) {
            return 0L;
        }
        try {
            return Bytes.toLong(value);
        } catch (IllegalArgumentException ex) {
            return 0L;
        }
    }

    private Map<String, Object> createUnavailableResponse(String date, String note) {
        Map<String, Object> placeholder = new HashMap<>();
        placeholder.put("date", date);
        placeholder.put("message", note + " for " + date);
        placeholder.put("pv", 0);
        placeholder.put("uv", 0);
        placeholder.put("buy_count", 0);
        placeholder.put("cart_count", 0);
        return placeholder;
    }

    @Override
    public void destroy() {
        HBASE_EXECUTOR.shutdownNow();
    }
}
