package com.yuel.app.net;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机/应用更新后自动恢复局域网链路，属于前台服务启动豁免场景。 */
public final class YuelBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (i == null || i.getAction() == null) return;
        String a = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)
                || Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(a))
            YuelService.ensure(c);
    }
}
