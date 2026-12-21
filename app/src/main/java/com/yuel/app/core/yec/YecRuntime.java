package com.yuel.app.core.yec;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** YEC 组件串行注册器：init 只做纯状态/能力探测，杜绝冷启动并发风暴。 */
public final class YecRuntime {
    public static final int TOTAL_COMPONENTS = 8;
    private static final YecRuntime I = new YecRuntime();
    public static YecRuntime get() { return I; }
    private final List<String> installed = new ArrayList<>();
    private volatile boolean ready = false;
    private YecRuntime() {}

    public static synchronized void init(Context c) {
        if (I.ready) return;
        Context app = c.getApplicationContext();
        step(app, "YecStabilityGuard", new Runnable() { @Override public void run() { YecStabilityGuard.install(); }});
        step(app, "YecKeyVault", new Runnable() { @Override public void run() { YecKeyVault.contentKey(app); }});
        step(app, "YecCipher", new Runnable() { @Override public void run() { YecCipher.kat(); }});
        step(app, "YecReplayWindow", new Runnable() { @Override public void run() { YecCrypto.window().accept(1); }});
        step(app, "YecCrypto", new Runnable() { @Override public void run() { YecCrypto.loopback(app, "init"); }});
        step(app, "YecIntegrity", new Runnable() { @Override public void run() { YecIntegrity.kat(); }});
        step(app, "YecMetrics", new Runnable() { @Override public void run() { YecMetrics.get().event(); }});
        step(app, "YecLifecycleContract", new Runnable() { @Override public void run() { YecLifecycleContract.selfTest(); }});
        I.ready = true;
    }
    private static void step(Context app, String name, Runnable r) {
        try { r.run(); I.installed.add(name); }
        catch (Throwable t) { try { android.util.Log.e("YUEL", "YEC init " + name, t); } catch (Throwable ignored) {} }
    }
    public int installedCount() { return installed.size(); }
    public List<String> installed() { return new ArrayList<>(installed); }
    public boolean ready() { return ready; }
    public static boolean selfTest() {
        return I.ready && I.installedCount() == TOTAL_COMPONENTS && TOTAL_COMPONENTS == 8;
    }
    public static String status() {
        return "YecRuntime/1.0.0 · " + I.installedCount() + "/" + TOTAL_COMPONENTS + " 组件"
                + " · " + (I.ready ? "就绪" : "未就绪");
    }
}
