package com.bigdata.compute.sink;

import org.apache.flink.api.java.tuple.Tuple2;
import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.sink.RichSinkFunction;
import redis.clients.jedis.Jedis;

public class RedisSinkFunction extends RichSinkFunction<Tuple2<String, Long>> {

    private transient Jedis jedis;
    private final String redisHost;
    private final int redisPort;

    public RedisSinkFunction(String redisHost, int redisPort) {
        this.redisHost = redisHost;
        this.redisPort = redisPort;
    }

    @Override
    public void open(Configuration parameters) throws Exception {
        super.open(parameters);
        jedis = new Jedis(redisHost, redisPort);
    }

    @Override
    public void invoke(Tuple2<String, Long> value, Context context) throws Exception {
        // Value format: Tuple2<metric_name, count>
        // Example: Tuple2<"pv_20231023", 1000>
        String key = value.f0;
        Long count = value.f1;
        jedis.set(key, String.valueOf(count));
    }

    @Override
    public void close() throws Exception {
        if (jedis != null) {
            jedis.close();
        }
        super.close();
    }
}
