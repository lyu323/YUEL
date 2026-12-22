package com.yuel.app.net;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.yuel.app.R;
import com.yuel.app.ui.CallActivity;

/** 3.0.0 屏幕共享专用前台服务：Android 14+ 要求 mediaProjection 类型的前台服务才能持续采集。
 *  只在用户授权屏幕采集后启动，挂断即停止，不常驻、不影响链路服务。 */
public final class YuelProjectionService extends Service {
    private static final String CH = "yuel_share";
    public static final int NOTIFY_ID = 1002;
    private static volatile boolean up = false;
    public static boolean up() { return up; }

    public static void ensure(Context c) {
        try {
            Intent i = new Intent(c.getApplicationContext(), YuelProjectionService.class);
            if (Build.VERSION.SDK_INT >= 26) c.getApplicationContext().startForegroundService(i);
            else c.getApplicationContext().startService(i);
        } catch (Throwable ignored) {}
    }

    @Override public void onCreate() { super.onCreate(); up = true; }
    private Notification build() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "YUEL 屏幕共享",
                    NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, CallActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= android.app.PendingIntent.FLAG_IMMUTABLE;
        android.app.PendingIntent pi = android.app.PendingIntent.getActivity(this, 2, open, flags);
        return new NotificationCompat.Builder(this, CH)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("YUEL 正在共享屏幕")
                .setContentText("点击返回通话页 · 挂断后自动停止采集")
                .setOngoing(true)
                .setContentIntent(pi)
                .build();
    }
    @Override public int onStartCommand(Intent i, int flags, int startId) {
        try {
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(NOTIFY_ID, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(NOTIFY_ID, build());
        } catch (Throwable ignored) {}
        return START_STICKY;
    }
    @Override public void onDestroy() { up = false; super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
