package com.yuel.app.core.yus;

import java.io.File;
import java.util.Arrays;
import java.util.List;

/** YU盾 能力边界：su 通道关闭、危险命令黑名单、不申请 root 授权（只读探测）。 */
public final class YuShieldBoundary {
    public static final String SIGNATURE = "yus-boundary/1.0.0";
    public static final List<String> DANGER = Arrays.asList(
            "rm -rf /", "setenforce 0", "mount -o remount", "insmod", "rmmod",
            "dd if=", "su -c", "chmod 777", "am force-stop", "pm uninstall",
            "reboot");
    private YuShieldBoundary() {}

    public static boolean rootChannelClosed() {
        for (String p : new String[]{"/system/bin/su", "/system/xbin/su", "/sbin/su"}) {
            try { if (new File(p).canExecute()) return false; } catch (Throwable ignored) {}
        }
        return true;
    }
    public static boolean blocks(String cmd) {
        if (cmd == null) return true;
        String c = cmd.toLowerCase();
        for (String d : DANGER) if (c.contains(d)) return true;
        return false;
    }
    public static int dangerCount() { return DANGER.size(); }
    public static boolean selfTest() {
        return SIGNATURE.contains("1.0.0") && dangerCount() == 11
                && blocks("SU -C id") && blocks("rm -rf /") && !blocks("echo hello")
                && YuShieldPolicy.selfTest();
    }
    public static String status() {
        return SIGNATURE + " · su 通道 " + (rootChannelClosed() ? "关闭" : "检测到可执行 su")
                + " · 危险命令黑名单 " + dangerCount() + " 条 · 不申请 root 授权";
    }
}
