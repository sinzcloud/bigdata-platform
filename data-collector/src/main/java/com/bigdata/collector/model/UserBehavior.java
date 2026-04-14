package com.bigdata.collector.model;

import lombok.Data;

@Data
public class UserBehavior {
    private String userId;
    private String itemId;
    private String categoryId;
    private String behavior; // e.g., pv, buy, cart, fav
    private long timestamp;
}
