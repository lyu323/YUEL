package com.yuel.app.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;

import com.yuel.app.data.YuelRepo;

/** 2.9.0 个性装扮生效层：把 dress_active 从"只写不读"变成真正作用于聊天气泡、
 *  头像框、挂件与主题强调色。所有取值来自 settings 表真实记录。 */
public final class YuelDress {
    public static final String[] IDS = {"d_ocean", "d_star", "d_minimal", "d_paw", "d_night", "d_gold"};
    public static final String[] LABELS = {"海洋气泡", "星野头像框", "极简主题", "猫爪挂件", "夜色气泡", "金边头像框"};
    private YuelDress() {}

    public static String active(Context c) { return YuelRepo.get(c).setting("dress_active", ""); }
    public static String label(Context c) {
        String a = active(c);
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(a)) return LABELS[i];
        return a.isEmpty() ? "默认装扮" : a;
    }
    public static int accent(Context c) {
        String a = active(c);
        if ("d_minimal".equals(a)) return 0xFF334155;
        if ("d_gold".equals(a) || "d_star".equals(a)) return 0xFFE4A11B;
        if ("d_night".equals(a)) return 0xFF5B6BE8;
        if ("d_paw".equals(a)) return 0xFF4AA3F0;
        if ("d_ocean".equals(a)) return 0xFF27B3C9;
        return UiKit.brand();
    }
    /** 我方气泡：不同装扮真实改变渐变色与圆角，对方气泡始终跟随表面色 */
    public static GradientDrawable bubble(Context c, boolean mine, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        String a = active(c);
        int r = UiKit.dp(c, radiusDp);
        if (mine && "d_ocean".equals(a)) {
            d.setOrientation(GradientDrawable.Orientation.TL_BR);
            d.setColors(new int[]{0xFF74C9FF, 0xFF9BE9D2}); d.setCornerRadius(UiKit.dp(c, 20));
        } else if (mine && "d_night".equals(a)) {
            d.setOrientation(GradientDrawable.Orientation.TL_BR);
            d.setColors(new int[]{0xFF4B65D6, 0xFF8A5CE6}); d.setCornerRadius(UiKit.dp(c, 20));
        } else if (mine && "d_minimal".equals(a)) {
            d.setColor(0xFF334155); d.setCornerRadius(UiKit.dp(c, 6));
        } else if (mine && "d_gold".equals(a)) {
            d.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            d.setColors(new int[]{0xFFE9B64C, 0xFFD98A2B}); d.setCornerRadius(r);
        } else if (mine && "d_paw".equals(a)) {
            d.setOrientation(GradientDrawable.Orientation.TL_BR);
            d.setColors(new int[]{0xFF7EC8F5, 0xFFBDE9D0}); d.setCornerRadius(UiKit.dp(c, 24));
        } else {
            d.setColor(mine ? UiKit.brand() : UiKit.surface()); d.setCornerRadius(r);
            if (!mine) d.setStroke(Math.max(1, UiKit.dp(c, 1)), UiKit.line());
        }
        return d;
    }
    public static int bubbleText(Context c, boolean mine) { return mine ? 0xFFFFFFFF : UiKit.text(); }
    /** 头像框：星野 / 金边真实加环形描边；其余返回 null */
    public static GradientDrawable frame(Context c) {
        String a = active(c);
        if (!"d_star".equals(a) && !"d_gold".equals(a)) return null;
        GradientDrawable d = new GradientDrawable(); d.setShape(GradientDrawable.OVAL);
        d.setColor(0x00000000);
        d.setStroke(Math.max(2, UiKit.dp(c, "d_gold".equals(a) ? 3 : 2)),
                "d_gold".equals(a) ? 0xFFE4A11B : 0xFF6FB7FF);
        return d;
    }
    public static boolean hasPendant(Context c) { return "d_paw".equals(active(c)); }
    /** 供 YEC 自检：映射闭合、气泡/头像框可构造、未设置时走默认 */
    public static boolean selfTest(Context c) {
        try {
            String old = active(c);
            boolean ok = IDS.length == LABELS.length && IDS.length == 6;
            for (String id : IDS) {
                YuelRepo.get(c).setSetting("dress_active", id);
                ok = ok && bubble(c, true, 16) != null && bubble(c, false, 16) != null
                        && accent(c) != 0 && label(c) != null;
            }
            YuelRepo.get(c).setSetting("dress_active", "");
            ok = ok && "默认装扮".equals(label(c)) && frame(c) == null && !hasPendant(c);
            YuelRepo.get(c).setSetting("dress_active", "d_star");
            ok = ok && frame(c) != null;
            YuelRepo.get(c).setSetting("dress_active", "d_paw");
            ok = ok && hasPendant(c);
            YuelRepo.get(c).setSetting("dress_active", old);
            return ok;
        } catch (Throwable t) { return false; }
    }
    public static String status(Context c) {
        return "装扮 " + label(c) + " · 强调色 #" + Integer.toHexString(accent(c) & 0xFFFFFF)
                + " · 头像框 " + (frame(c) == null ? "无" : "有")
                + " · 挂件 " + (hasPendant(c) ? "猫爪" : "无");
    }
}
