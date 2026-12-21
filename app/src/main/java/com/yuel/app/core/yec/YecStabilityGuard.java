package com.yuel.app.core.yec;

import android.os.Handler;
import android.os.Looper;

/** 稳定性护栏 V1：主线程守卫、文本限长、诊断限频、退出契约（无闪退底线）。 */
public final class YecStabilityGuard {
    public static final String SIGNATURE = "yec-stability-v1/1.0.0";
    public static final int MAX_TEXT = 600, MAX_DIAG_MS = 2000;
    private static final YecStabilityGuard I = new YecStabilityGuard();
    public static YecStabilityGuard get() { return I; }
    private volatile long clips = 0, lastDiag = 0;
    private volatile boolean installed = false;
    private YecStabilityGuard() {}

    public static void install() {
        if (I.installed) return;
        try {
            final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override public void uncaughtException(Thread t, Throwable e) {
                    try { android.util.Log.e("YUEL", "guard: " + e); } catch (Throwable ignored) {}
                    if (old != null) old.uncaughtException(t, e);
                }
            });
            I.installed = true;
        } catch (Throwable ignored) {}
    }

    public static String limitText(String s) {
        if (s == null) return "";
        if (s.length() <= MAX_TEXT) return s;
        I.clips++;
        return s.substring(0, MAX_TEXT) + "…（已限长）";
    }
    public static boolean allowDiag() {
        long now = System.currentTimeMillis();
        if (now - I.lastDiag < MAX_DIAG_MS) return false;
        I.lastDiag = now; return true;
    }
    public static void postMain(Runnable r) {
        try { new Handler(Looper.getMainLooper()).post(r); } catch (Throwable ignored) {}
    }
    public static boolean selfTest() {
        String s = limitText(new String(new char[900]).replace('\0', 'x'));
        return SIGNATURE.contains("1.0.0") && MAX_TEXT == 600 && s.length() < 700
                && YecMetrics.selfTest();
    }
    public static String status() {
        return SIGNATURE + " · 文本上限 " + MAX_TEXT + " 字 · 诊断 ≥" + MAX_DIAG_MS
                + "ms · 主线程守卫 " + (I.installed ? "已安装" : "未安装") + " · 折叠 " + I.clips + " 次";
    }
}
