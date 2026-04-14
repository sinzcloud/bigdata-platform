package com.bigdata.service.service;

import com.bigdata.service.model.OfflineMetric;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class OfflineSampleDataService {

    private static final Logger log = LoggerFactory.getLogger(OfflineSampleDataService.class);

    private final List<OfflineMetric> samples;
    private final Map<String, OfflineMetric> metricsByDate;

    public OfflineSampleDataService(@Value("classpath:offline-sample.json") Resource resource, ObjectMapper mapper) {
        List<OfflineMetric> loaded = new ArrayList<>();
        try (InputStream in = resource.getInputStream()) {
            OfflineMetric[] array = mapper.readValue(in, OfflineMetric[].class);
            Collections.addAll(loaded, array);
        } catch (IOException ex) {
            log.warn("无法加载离线样例数据 {}", ex.getMessage());
        }

        this.samples = Collections.unmodifiableList(loaded);
        this.metricsByDate = this.samples.stream()
                .collect(Collectors.toMap(OfflineMetric::getDt, metric -> metric, (first, second) -> first));
    }

    public List<OfflineMetric> allSamples() {
        return samples;
    }

    public OfflineMetric findByDate(String date) {
        return metricsByDate.get(date);
    }
}
