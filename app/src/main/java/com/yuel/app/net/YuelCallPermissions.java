package com.yuel.app.net;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

/** YUEL 3.8.0 来电权限自检：Android 13+ 通知权限、Android 14+ 全屏来电权限、
 *  通知渠道与电池优化都会直接决定「对面来电本机看不看得见」。
 *  集中给出真实状态与系统设置直达入口，不再把原因藏在系统限制里。 */
public final class YuelCallPermissions {
    private YuelCallPermissions() {}

    public static boolean notifyGranted(Context c) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }
    /** Android 14 (API34) 起 USE_FULL_SCREEN_INTENT 默认不授予，需用户在系统设置里开启 */
    public static boolean fullScreenGranted(Context c) {
        if (Build.VERSION.SDK_INT < 34) return true;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.canUseFullScreenIntent();
        } catch (Throwable ignored) { return false; }
    }
    public static boolean channelEnabled(Context c) {
        if (Build.VERSION.SDK_INT < 26) return true;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return false;
            android.app.NotificationChannel ch = nm.getNotificationChannel("yuel_lan_call");
            return ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE;
        } catch (Throwable ignored) { return true; }
    }
    public static boolean batteryOk(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Throwable ignored) { return true; }
    }
    public static boolean allOk(Context c) {
        return notifyGranted(c) && fullScreenGranted(c) && channelEnabled(c) && batteryOk(c);
    }
    /** 逐项真实状态，供安全中心 / 链路诊断 / 通话页展示 */
    public static String report(Context c) {
        return "通知权限 " + (notifyGranted(c) ? "已开" : "未开")
                + " · 全屏来电 " + (fullScreenGranted(c) ? "已允许" : "未允许")
                + " · 来电渠道 " + (channelEnabled(c) ? "正常" : "被关闭")
                + " · 后台保活 " + (batteryOk(c) ? "已忽略电池优化" : "受电池优化限制（请在系统设置允许后台运行）")
                + "\n" + YuelTransport.get().callSigStatus();
    }
    /** 打不开全屏来电时优先直达「全屏通知」设置页，否则回落到应用通知设置 */
    public static void openSettings(Context c) {
        try {
            Intent i;
            if (!fullScreenGranted(c) && Build.VERSION.SDK_INT >= 34) {
                i = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:" + c.getPackageName()));
            } else if (Build.VERSION.SDK_INT >= 26) {
                i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                i.putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName());
            } else {
                i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + c.getPackageName()));
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable ignored) {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + c.getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i);
            } catch (Throwable ignored2) {}
        }
    }
}
