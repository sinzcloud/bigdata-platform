package com.bigdata.service.controller;

import com.bigdata.service.service.HBaseMetricsService;
import com.bigdata.service.service.OfflineSampleDataService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.dao.DataAccessException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

@CrossOrigin("*")
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);

    @Autowired
    private StringRedisTemplate redisTemplate;

    private final JdbcTemplate hiveJdbcTemplate;
    private final OfflineSampleDataService offlineSampleDataService;
    private final HBaseMetricsService hbaseMetricsService;

    public DashboardController(@Qualifier("hiveJdbcTemplate") JdbcTemplate hiveJdbcTemplate,
                               OfflineSampleDataService offlineSampleDataService,
                               HBaseMetricsService hbaseMetricsService) {
        this.hiveJdbcTemplate = hiveJdbcTemplate;
        this.offlineSampleDataService = offlineSampleDataService;
        this.hbaseMetricsService = hbaseMetricsService;
    }

    @GetMapping("/realtime-metrics")
    public Map<String, Object> getRealtimeMetrics(@RequestParam String timestamp) {
        String pvKey = "pv_" + timestamp;
        String uvKey = "uv_" + timestamp;

        String pvVal = redisTemplate.opsForValue().get(pvKey);
        String uvVal = redisTemplate.opsForValue().get(uvKey);

        Map<String, Object> metrics = new HashMap<>();
        metrics.put("timestamp", timestamp);
        metrics.put("realtime_pv", pvVal != null ? Long.parseLong(pvVal) : 0L);
        metrics.put("realtime_uv", uvVal != null ? Long.parseLong(uvVal) : 0L);
        return metrics;
    }

    @GetMapping("/offline-metrics")
    public Map<String, Object> getOfflineMetrics(@RequestParam(value = "date", required = false) String date) {
        if (date == null || date.isEmpty()) {
            date = LocalDate.now().minusDays(1).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        }
        if (hiveJdbcTemplate == null) {
            return createFallbackMetrics(date, "Hive JDBC not configured, serving mock data for " + date);
        }

        String sql = "SELECT pv, uv, buy_count, cart_count FROM dws_traffic_summary_1d WHERE dt = ?";
        try {
            List<Map<String, Object>> results = hiveJdbcTemplate.queryForList(sql, date);
            if (results.isEmpty()) {
                return createFallbackMetrics(date, "没有找到 " + date + " 的离线数据");
            }
            return results.get(0);
        } catch (DataAccessException ex) {
            log.error("Unable to query offline metrics for date {}: {}", date, ex.getMessage());
            return createFallbackMetrics(date, "查询离线数据失败，正在返回默认值");
        }
    }

    private Map<String, Object> createFallbackMetrics(String date, String message) {
        Map<String, Object> fallback = new HashMap<>();
        fallback.put("message", message);
        fallback.put("pv", 150000);
        fallback.put("uv", 45000);
        fallback.put("buy_count", 4500);
        fallback.put("cart_count", 2800);
        if (offlineSampleDataService != null) {
            var sample = offlineSampleDataService.findByDate(date);
            if (sample != null) {
                fallback.put("pv", sample.getPv());
                fallback.put("uv", sample.getUv());
                fallback.put("buy_count", sample.getBuy_count());
                fallback.put("cart_count", sample.getCart_count());
            }
        }
        return fallback;
    }

    @GetMapping("/offline-sample")
    public List<Map<String, Object>> getOfflineSampleList() {
        return offlineSampleDataService.allSamples().stream()
                .map(metric -> {
                    Map<String, Object> row = new HashMap<>();
                    row.put("dt", metric.getDt());
                    row.put("pv", metric.getPv());
                    row.put("uv", metric.getUv());
                    row.put("cart_count", metric.getCart_count());
                    row.put("buy_count", metric.getBuy_count());
                    return row;
                })
                .collect(Collectors.toList());
    }

    @GetMapping("/hbase-metrics")
    public Map<String, Object> getHBaseMetrics(@RequestParam(value = "date", required = false) String date) {
        if (!StringUtils.hasText(date)) {
            date = LocalDate.now().minusDays(1).format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        }
        return hbaseMetricsService.fetchMetrics(date);
    }
}
