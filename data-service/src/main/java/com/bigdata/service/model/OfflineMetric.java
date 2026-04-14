package com.bigdata.service.model;

public class OfflineMetric {

    private String dt;
    private long pv;
    private long uv;
    private long cart_count;
    private long buy_count;

    public String getDt() {
        return dt;
    }

    public void setDt(String dt) {
        this.dt = dt;
    }

    public long getPv() {
        return pv;
    }

    public void setPv(long pv) {
        this.pv = pv;
    }

    public long getUv() {
        return uv;
    }

    public void setUv(long uv) {
        this.uv = uv;
    }

    public long getCart_count() {
        return cart_count;
    }

    public void setCart_count(long cart_count) {
        this.cart_count = cart_count;
    }

    public long getBuy_count() {
        return buy_count;
    }

    public void setBuy_count(long buy_count) {
        this.buy_count = buy_count;
    }
}
