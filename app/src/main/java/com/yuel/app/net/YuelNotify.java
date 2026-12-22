package com.yuel.app.net;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.yuel.app.R;
import com.yuel.app.ui.ChatActivity;

/** 真实消息通知：后台收包也能看到新消息，点击进入对应会话。 */
public final class YuelNotify {
    private static final String CH = "yuel_lan_msg";
    private static final String CH_CALL = "yuel_lan_call";
    private YuelNotify() {}

    /** 3.0.0 来电：高优先级全屏意图，锁屏/后台也能拉起通话页 */
    public static void showCall(Context c, String callId, String name, String kind) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(CH_CALL, "YUEL 来电",
                        NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("局域网语音/视频/共享屏幕来电");
                nm.createNotificationChannel(ch);
            }
            Intent i = new Intent(c, com.yuel.app.ui.CallActivity.class);
            i.putExtra("mode", "incoming"); i.putExtra("kind", kind); i.putExtra("call", callId);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(c, 20260101, i, flags);
            String label = "screen".equals(kind) ? "共享屏幕邀请" : "video".equals(kind) ? "视频通话" : "语音通话";
            NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_CALL)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(name + " 邀请你" + label)
                    .setContentText("点击接听或拒绝 · YUEL 局域网实时通话")
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_CALL)
                    .setAutoCancel(true)
                    .setFullScreenIntent(pi, true)
                    .setContentIntent(pi);
            nm.notify(20260101, b.build());
        } catch (Throwable ignored) {}
    }
    public static void clearCall(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(20260101);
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
