package com.bigdata.collector.service;

import com.bigdata.collector.model.UserBehavior;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class KafkaProducerService {

    private static final String TOPIC = "user_behavior_logs";

    @Autowired
    private KafkaTemplate<String, UserBehavior> kafkaTemplate;

    public void sendLog(UserBehavior userBehavior) {
        kafkaTemplate.send(TOPIC, userBehavior.getUserId(), userBehavior);
    }
}
