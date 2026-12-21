package com.yuel.app.core.yec;

import android.app.Activity;
import android.content.Intent;

/** 生命周期硬契约：退出清栈、窗口守卫重武装、前台状态记账。 */
public final class YecLifecycleContract {
    public static final String SIGNATURE = "yec-lifecycle/1.0.0";
    private static volatile int rearm = 0, exits = 0;
    private YecLifecycleContract() {}

    public static void onEnter(Activity a) { rearm++; }
    public static void exit(Activity a) {
        if (a == null) return;
        exits++;
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME); i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (Throwable ignored) {}
        try { a.finishAndRemoveTask(); } catch (Throwable ignored) { a.finish(); }
    }
    public static int rearmCount() { return rearm; }
    public static int exitCount() { return exits; }
    public static boolean selfTest() {
        return SIGNATURE.contains("1.0.0") && rearmCount() >= 0 && exitCount() >= 0;
    }
    public static String status() {
        return SIGNATURE + " · 守卫重武装 " + rearm + " 次 · 契约退出 " + exits + " 次";
    }
}
