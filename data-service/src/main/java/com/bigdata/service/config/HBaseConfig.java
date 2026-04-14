package com.bigdata.service.config;

import org.apache.hadoop.hbase.HBaseConfiguration;
import org.apache.hadoop.hbase.client.Connection;
import org.apache.hadoop.hbase.client.ConnectionFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.io.IOException;

@Configuration
public class HBaseConfig {

    @Value("${hbase.zookeeper.quorum}")
    private String quorum;

    @Value("${hbase.zookeeper.client-port}")
    private String clientPort;

    @Value("${hadoop.home-dir:}")
    private String hadoopHomeDir;

    private static final Logger log = LoggerFactory.getLogger(HBaseConfig.class);

    @Bean
    public org.apache.hadoop.conf.Configuration hbaseConfiguration() {
        if (StringUtils.hasText(hadoopHomeDir)) {
            System.setProperty("hadoop.home.dir", hadoopHomeDir);
        }
        org.apache.hadoop.conf.Configuration configuration = HBaseConfiguration.create();
        configuration.set("hbase.zookeeper.quorum", quorum);
        configuration.set("hbase.zookeeper.property.clientPort", clientPort);
        return configuration;
    }

    @Bean(destroyMethod = "close")
    public Connection hbaseConnection(org.apache.hadoop.conf.Configuration configuration) {
        try {
            return ConnectionFactory.createConnection(configuration);
        } catch (IOException ex) {
            log.error("Unable to establish HBase connection ({}:{})", quorum, clientPort, ex);
            return null;
        }
    }
}
