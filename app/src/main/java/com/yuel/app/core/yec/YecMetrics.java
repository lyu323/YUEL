package com.yuel.app.core.yec;

/** 全局轻量指标（纯计数，不开线程、不碰 UI）。 */
public final class YecMetrics {
    private static final YecMetrics I = new YecMetrics();
    public static YecMetrics get() { return I; }
    private volatile long events = 0;
    private volatile long startedAt = System.currentTimeMillis();
    private YecMetrics() {}
    public void event() { events++; }
    public long events() { return events; }
    public String snapshot() {
        return "{\"events\":" + events + ",\"uptimeMs\":" + (System.currentTimeMillis() - startedAt) + "}";
    }
    public static boolean selfTest() {
        long b = I.events(); I.event();
        return I.events() == b + 1 && I.snapshot().contains("events");
    }
}
