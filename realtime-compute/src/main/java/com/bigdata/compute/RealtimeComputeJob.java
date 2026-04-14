package com.bigdata.compute;

import com.bigdata.compute.model.UserBehavior;
import com.bigdata.compute.sink.RedisSinkFunction;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.flink.api.common.eventtime.WatermarkStrategy;
import org.apache.flink.api.common.functions.AggregateFunction;
import org.apache.flink.api.common.functions.MapFunction;
import org.apache.flink.api.common.serialization.SimpleStringSchema;
import org.apache.flink.api.java.tuple.Tuple2;
import org.apache.flink.api.java.utils.ParameterTool;
import org.apache.flink.connector.kafka.source.KafkaSource;
import org.apache.flink.connector.kafka.source.enumerator.initializer.OffsetsInitializer;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.functions.windowing.ProcessWindowFunction;
import org.apache.flink.streaming.api.windowing.assigners.TumblingEventTimeWindows;
import org.apache.flink.streaming.api.windowing.triggers.ContinuousEventTimeTrigger;
import org.apache.flink.streaming.api.windowing.time.Time;
import org.apache.flink.streaming.api.windowing.windows.TimeWindow;
import org.apache.flink.util.Collector;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

public class RealtimeComputeJob {

    public static void main(String[] args) throws Exception {
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();

        ParameterTool parameterTool = ParameterTool.fromArgs(args);
        
        // Parse application.yml using SnakeYaml exactly like Spring Boot formats it
        InputStream yamlStream = RealtimeComputeJob.class.getResourceAsStream("/application.yml");
        if (yamlStream != null) {
            Yaml yaml = new Yaml();
            Map<String, Object> yamlMap = yaml.load(yamlStream);
            Map<String, String> flatMap = new HashMap<>();
            flattenYamlMap("", yamlMap, flatMap);
            ParameterTool yamlParams = ParameterTool.fromMap(flatMap);
            parameterTool = yamlParams.mergeWith(parameterTool);
        }
        env.getConfig().setGlobalJobParameters(parameterTool);

        String kafkaServers = parameterTool.get("kafka.bootstrap.servers", "localhost:9092");
        String kafkaTopic = parameterTool.get("kafka.topic", "user_behavior_logs");
        String kafkaGroupId = parameterTool.get("kafka.group.id", "flink-compute-group");
        String redisHost = parameterTool.get("redis.host", "localhost");
        int redisPort = parameterTool.getInt("redis.port", 6379);
        int windowMinutes = parameterTool.getInt("window.size.minutes", 1);

        KafkaSource<String> source = KafkaSource.<String>builder()
                .setBootstrapServers(kafkaServers)
                .setTopics(kafkaTopic)
                .setGroupId(kafkaGroupId)
                .setStartingOffsets(OffsetsInitializer.earliest())
                .setValueOnlyDeserializer(new SimpleStringSchema())
                .build();

        DataStream<String> kafkaStream = env.fromSource(source, WatermarkStrategy.noWatermarks(), "Kafka Source");

        DataStream<UserBehavior> behaviorStream = kafkaStream.map(new MapFunction<String, UserBehavior>() {
            private transient ObjectMapper objectMapper;
            @Override
            public UserBehavior map(String value) throws Exception {
                if (objectMapper == null) {
                    objectMapper = new ObjectMapper();
                }
                try {
                    return objectMapper.readValue(value, UserBehavior.class);
                } catch (Exception e) {
                    return null;
                }
            }
        }).filter(b -> b != null).assignTimestampsAndWatermarks(WatermarkStrategy.<UserBehavior>forBoundedOutOfOrderness(Duration.ofSeconds(5))
                .withIdleness(Duration.ofSeconds(5))
                .withTimestampAssigner((event, timestamp) -> event.getTimestamp()));

        DataStream<Tuple2<String, Long>> pvStream = behaviorStream
                .filter(behavior -> behavior != null && "pv".equals(behavior.getBehavior()))
                .keyBy(behavior -> "pv_total")
                .window(TumblingEventTimeWindows.of(Time.minutes(windowMinutes)))
                .trigger(ContinuousEventTimeTrigger.of(Time.seconds(2)))
                .aggregate(new CountAgg(), new WindowResultFunction("pv"));

        DataStream<Tuple2<String, Long>> uvStream = behaviorStream
                .filter(behavior -> behavior != null && "pv".equals(behavior.getBehavior()))
                .keyBy(behavior -> "uv_total")
                .window(TumblingEventTimeWindows.of(Time.minutes(windowMinutes)))
                .trigger(ContinuousEventTimeTrigger.of(Time.seconds(2)))
                .aggregate(new UvAgg(), new WindowResultFunction("uv"));

        pvStream.addSink(new RedisSinkFunction(redisHost, redisPort));
        uvStream.addSink(new RedisSinkFunction(redisHost, redisPort));

        env.execute("Realtime Compute PV/UV Job");
    }

    @SuppressWarnings("unchecked")
    private static void flattenYamlMap(String prefix, Map<String, Object> map, Map<String, String> flatMap) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            if (entry.getValue() instanceof Map) {
                flattenYamlMap(key, (Map<String, Object>) entry.getValue(), flatMap);
            } else if (entry.getValue() != null) {
                flatMap.put(key, entry.getValue().toString());
            }
        }
    }

    // --- Helper Classes ---

    public static class CountAgg implements AggregateFunction<UserBehavior, Long, Long> {
        @Override
        public Long createAccumulator() { return 0L; }
        @Override
        public Long add(UserBehavior value, Long accumulator) { return accumulator + 1; }
        @Override
        public Long getResult(Long accumulator) { return accumulator; }
        @Override
        public Long merge(Long a, Long b) { return a + b; }
    }

    public static class UvAgg implements AggregateFunction<UserBehavior, java.util.HashSet<String>, Long> {
        @Override
        public java.util.HashSet<String> createAccumulator() { return new java.util.HashSet<>(); }
        @Override
        public java.util.HashSet<String> add(UserBehavior value, java.util.HashSet<String> accumulator) {
            accumulator.add(value.getUserId());
            return accumulator;
        }
        @Override
        public Long getResult(java.util.HashSet<String> accumulator) { return (long) accumulator.size(); }
        @Override
        public java.util.HashSet<String> merge(java.util.HashSet<String> a, java.util.HashSet<String> b) {
            a.addAll(b);
            return a;
        }
    }

    public static class WindowResultFunction extends ProcessWindowFunction<Long, Tuple2<String, Long>, String, TimeWindow> {
        private final String metricPrefix;
        public WindowResultFunction(String metricPrefix) {
            this.metricPrefix = metricPrefix;
        }
        @Override
        public void process(String key, Context context, java.lang.Iterable<Long> elements, Collector<Tuple2<String, Long>> out) {
            Long count = elements.iterator().next();
            out.collect(new Tuple2<>(metricPrefix + "_" + String.valueOf(context.window().getEnd()), count));
        }
    }
}
