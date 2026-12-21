package com.yuel.app.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import com.yuel.app.data.YuelRepo;

/** 真实 App 图标切换：两个 activity-alias 互切（默认蓝紫 / 图一黑金专属）。 */
public final class YuelIconSwitcher {
    public static final String DEFAULT = "com.yuel.yuel.DefaultIcon";
    public static final String BLACK_GOLD = "com.yuel.yuel.BlackGoldIcon";
    private YuelIconSwitcher() {}

    public static void use(Context c, boolean blackGold) {
        PackageManager pm = c.getPackageManager();
        ComponentName a = new ComponentName(c, DEFAULT), b = new ComponentName(c, BLACK_GOLD);
        pm.setComponentEnabledSetting(a, blackGold ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                : PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        pm.setComponentEnabledSetting(b, blackGold ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        YuelRepo.get(c).setSetting("icon", blackGold ? "black_gold" : "default");
    }
    public static boolean isBlackGold(Context c) {
        return "black_gold".equals(YuelRepo.get(c).setting("icon", "default"));
    }
    public static String label(Context c) {
        return isBlackGold(c) ? "黑金专属（图一）" : "默认蓝紫";
    }
}
