package com.bigdata.collector.controller;

import com.bigdata.collector.model.UserBehavior;
import com.bigdata.collector.service.KafkaProducerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.CrossOrigin;

@CrossOrigin("*")
@RestController
@RequestMapping("/api/logs")
public class LogCollectorController {

    @Autowired
    private KafkaProducerService kafkaProducerService;

    @PostMapping("/collect")
    public ResponseEntity<String> collectLog(@RequestBody UserBehavior userBehavior) {
        // Set timestamp if not provided by client
        if (userBehavior.getTimestamp() == 0) {
            userBehavior.setTimestamp(System.currentTimeMillis());
        }
        
        kafkaProducerService.sendLog(userBehavior);
        
        return ResponseEntity.ok("Success");
    }
}
