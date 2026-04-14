package com.bigdata.compute.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserBehavior {
    private String userId;
    private String itemId;
    private String categoryId;
    private String behavior;
    private long timestamp;
}
