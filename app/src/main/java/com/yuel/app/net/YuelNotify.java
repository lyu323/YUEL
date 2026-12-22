package com.yuel.app.net;

import android.app.NotificationChannel;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Vibrator;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

import androidx.core.app.NotificationCompat;

import com.yuel.app.R;
import com.yuel.app.ui.ChatActivity;

/** 真实消息通知：后台收包也能看到新消息，点击进入对应会话。 */
public final class YuelNotify {
    private static final String CH = "yuel_lan_msg";
    private static final String CH_CALL = "yuel_lan_call";
    public static final int CALL_NOTIFY_ID = 20260101;
    private static volatile Ringtone ringtone;
    private static volatile Vibrator vibrator;
    private static volatile PowerManager.WakeLock wake;
    private YuelNotify() {}

    /** 3.3.0 来电：全屏意图 + 铃声/振动 + 通知栏接听/拒绝按钮。
     *  Android 10+ 限制后台启动 Activity，锁屏/后台必须靠 USE_FULL_SCREEN_INTENT 与通知动作。 */
    public static void showCall(Context c, String callId, String name, String kind) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(CH_CALL, "YUEL 来电",
                        NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("局域网语音/视频/共享屏幕来电");
                Uri ring = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                ch.setSound(ring, new android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
                ch.enableVibration(true);
                ch.setVibrationPattern(new long[]{0, 500, 300, 500});
                ch.setLockscreenVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC);
                nm.createNotificationChannel(ch);
            }
            Intent full = new Intent(c, com.yuel.app.ui.CallActivity.class);
            full.putExtra("mode", "incoming"); full.putExtra("kind", kind); full.putExtra("call", callId);
            full.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int f = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) f |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(c, CALL_NOTIFY_ID, full, f);

            Intent acc = new Intent(c, YuelCallActionReceiver.class);
            acc.setAction(YuelCallActionReceiver.A_ACCEPT);
            acc.putExtra(YuelCallActionReceiver.EXTRA_CALL, callId);
            acc.putExtra(YuelCallActionReceiver.EXTRA_KIND, kind);
            PendingIntent pa = PendingIntent.getBroadcast(c, CALL_NOTIFY_ID + 1, acc, f);
            Intent rej = new Intent(c, YuelCallActionReceiver.class);
            rej.setAction(YuelCallActionReceiver.A_REJECT);
            rej.putExtra(YuelCallActionReceiver.EXTRA_CALL, callId);
            PendingIntent pr = PendingIntent.getBroadcast(c, CALL_NOTIFY_ID + 2, rej, f);

            String label = "screen".equals(kind) ? "共享屏幕邀请" : "video".equals(kind) ? "视频通话" : "语音通话";
            NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_CALL)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(name + " 邀请你" + label)
                    .setContentText("点击接听或拒绝 · YUEL 局域网实时通话")
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_CALL)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setShowWhen(true).setWhen(System.currentTimeMillis())
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setTimeoutAfter(30000L)
                    .setFullScreenIntent(pi, true)
                    .setContentIntent(pi)
                    .addAction(R.mipmap.ic_launcher, "接听", pa)
                    .addAction(R.mipmap.ic_launcher, "拒绝", pr);
            nm.notify(CALL_NOTIFY_ID, b.build());
            // 3.8.0 锁屏来电点不亮屏幕等于看不见：短暂唤醒屏幕并持有唤醒锁 35 秒
            try {
                PowerManager pm = (PowerManager) c.getApplicationContext().getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wake = pm.newWakeLock(PowerManager.FULL_WAKE_LOCK
                            | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE,
                            "yuel:incoming-call");
                    wake.setReferenceCounted(false); wake.acquire(35000L);
                }
            } catch (Throwable ignored) {}
            startRing(c);
        } catch (Throwable ignored) {}
    }
    /** 通知渠道创建后音量不可再改，额外起一层真实铃声+振动保证国产 ROM 上响得起来 */
    public static synchronized void startRing(Context c) {
        stopRing(c);
        try {
            Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            Ringtone r = RingtoneManager.getRingtone(c.getApplicationContext(), u);
            if (r != null) { r.setLooping(true); r.play(); ringtone = r; }
        } catch (Throwable ignored) {}
        try {
            Vibrator v = (Vibrator) c.getApplicationContext().getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= 26)
                    v.vibrate(android.os.VibrationEffect.createWaveform(
                            new long[]{0, 500, 300, 500}, 0));
                else v.vibrate(new long[]{0, 500, 300, 500}, 0);
                vibrator = v;
            }
        } catch (Throwable ignored) {}
    }
    public static synchronized void stopRing(Context c) {
        try { if (ringtone != null) ringtone.stop(); } catch (Throwable ignored) {}
        ringtone = null;
        try { if (vibrator != null) vibrator.cancel(); } catch (Throwable ignored) {}
        vibrator = null;
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Throwable ignored) {}
        wake = null;
    }
    public static void clearCall(Context c) {
        stopRing(c);
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(CALL_NOTIFY_ID);
        } catch (Throwable ignored) {}
    }

    public static void show(Context c, String convId, String name, String text) {
        try {
            // 设置页「消息通知」开关真实生效；关闭时消息仍照常落库，只是不弹通知
            if ("0".equals(com.yuel.app.data.YuelDb.get(c).setting("notify", "1"))) return;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(CH, "YUEL 局域网消息",
                        NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("收到局域网好友消息时提醒");
                nm.createNotificationChannel(ch);
            }
            Intent i = new Intent(c, ChatActivity.class);
            i.putExtra("conv", convId);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(c, convId.hashCode(), i, flags);
            String body = text == null ? "" : (text.length() > 60 ? text.substring(0, 60) + "…" : text);
            NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(name == null ? "YUEL 新消息" : name)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(pi);
            nm.notify(convId.hashCode(), b.build());
        } catch (Throwable ignored) { /* 未授予通知权限不影响消息落库 */ }
    }
}
