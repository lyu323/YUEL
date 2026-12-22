package com.yuel.app.net;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecRuntime;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.ui.MainActivity;

/** 2.9.0 链路常驻服务：UDP/TCP/蓝牙监听与未送达补发放进前台服务，
 *  App 退到后台、被系统回收或从最近任务滑掉后仍能收包与补发。 */
public final class YuelService extends Service {
    private static final String CH = "yuel_link";
    public static final int NOTIFY_ID = 1001;
    private static volatile boolean up = false;
    public static boolean up() { return up; }

    public static void ensure(Context c) {
        try {
            Intent i = new Intent(c.getApplicationContext(), YuelService.class);
            if (Build.VERSION.SDK_INT >= 26) c.getApplicationContext().startForegroundService(i);
            else c.getApplicationContext().startService(i);
        } catch (Throwable ignored) { /* FGS 启动受限时退回 Application 内的守护线程 */ }
    }

    @Override public void onCreate() {
        super.onCreate();
        up = true;
        try { YecRuntime.init(getApplicationContext()); } catch (Throwable ignored) {}
        try { YuelTransport.get().start(getApplicationContext()); } catch (Throwable ignored) {}
        try { YuelBt.get().start(getApplicationContext()); } catch (Throwable ignored) {}
        startForeground(NOTIFY_ID, buildNotification());
    }
    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "YUEL 局域网链路",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("保持局域网消息接收与未送达消息补发");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 1, open, flags);
        int pending = 0;
        try { pending = YuelRepo.get(this).db().pendingCount(); } catch (Throwable ignored) {}
        return new NotificationCompat.Builder(this, CH)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("YUEL 局域网在线")
                .setContentText("后台保持消息接收 · 待送达 " + pending + " 包")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(pi)
                .build();
    }
    @Override public int onStartCommand(Intent i, int flags, int startId) {
        try { startForeground(NOTIFY_ID, buildNotification()); } catch (Throwable ignored) {}
        try { YuelTransport.get().wake(); } catch (Throwable ignored) {}
        return START_STICKY;
    }
    /** 从最近任务滑掉时服务不随任务销毁；再兜一层定时重启，避免部分 ROM 直接杀进程 */
    @Override public void onTaskRemoved(Intent rootIntent) {
        try { YuelTransport.get().wake(); } catch (Throwable ignored) {}
        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            Intent i = new Intent(getApplicationContext(), YuelService.class);
            int f = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) f |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi;
            if (Build.VERSION.SDK_INT >= 26) pi = PendingIntent.getForegroundService(this, 2, i, f);
            else pi = PendingIntent.getService(this, 2, i, f);
            am.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 1500L, pi);
        } catch (Throwable ignored) {}
        super.onTaskRemoved(rootIntent);
    }
    @Override public void onDestroy() { up = false; super.onDestroy(); }
    @Override public IBinder onBind(Intent i) { return null; }
}
