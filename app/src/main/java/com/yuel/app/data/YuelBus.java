package com.yuel.app.data;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/** 真实数据变更事件总线：网络收包 / 落库后通知前台页面刷新。 */
public final class YuelBus {
    public interface Listener { void onDataChanged(String reason); }
    private static final YuelBus I = new YuelBus();
    public static YuelBus get() { return I; }
    private final List<Listener> ls = new ArrayList<>();
    private final Handler h = new Handler(Looper.getMainLooper());
    private volatile long events = 0;
    private YuelBus() {}

    public void register(Listener l) {
        synchronized (ls) { if (!ls.contains(l)) ls.add(l); }
    }
    public void unregister(Listener l) {
        synchronized (ls) { ls.remove(l); }
    }
    public void post(final String reason) {
        events++;
        final List<Listener> copy;
        synchronized (ls) { copy = new ArrayList<>(ls); }
        h.post(new Runnable() {
            @Override public void run() {
                for (Listener l : copy) {
                    try { l.onDataChanged(reason); } catch (Throwable ignored) {}
                }
            }
        });
    }
    public long events() { return events; }
}
