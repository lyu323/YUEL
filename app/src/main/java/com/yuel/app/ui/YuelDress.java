package com.yuel.app.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;

import com.yuel.app.data.YuelRepo;

/** YUEL 3.0.0 个性装扮生效层：气泡 / 头像框 / 主题 / 挂件各自独立槽位，
 *  应用某一类绝不覆盖其他类（QQ 式分类）。全部取值来自 settings 表真实记录。 */
public final class YuelDress {
    public static final String[] IDS = {"d_ocean", "d_star", "d_minimal", "d_paw", "d_night", "d_gold"};
    public static final String[] LABELS = {"海洋气泡", "星野头像框", "极简主题", "猫爪挂件", "夜色气泡", "金边头像框"};
    public static final String[] CATS = {"气泡", "头像框", "主题", "挂件"};
    public static final String[] SLOTS = {"dress_bubble", "dress_frame", "dress_theme", "dress_pendant"};
    private static volatile int themeAccent = 0;
    private YuelDress() {}
    /** 3.7.0：主题槽同步到全局静态强调色缓存，UiKit.brand() 据此返回真实主题色 */
    public static void sync(Context c) {
        try { themeAccent = "d_minimal".equals(slot(c, "主题")) ? 0xFF334155 : 0; }
        catch (Throwable ignored) { themeAccent = 0; }
    }
    public static int themeColor() { return themeAccent; }

    public static String slotKey(String cat) {
        for (int i = 0; i < CATS.length; i++) if (CATS[i].equals(cat)) return SLOTS[i];
        return "";
    }
    public static String slot(Context c, String cat) {
        String k = slotKey(cat);
        return k.isEmpty() ? "" : YuelRepo.get(c).setting(k, "");
    }
    public static void setSlot(Context c, String cat, String id) {
        String k = slotKey(cat);
        if (!k.isEmpty()) YuelRepo.get(c).setSetting(k, id == null ? "" : id);
    }
    public static String labelOf(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return LABELS[i];
        return id == null || id.isEmpty() ? "默认" : id;
    }
    /** 最后一次应用项，仅用于状态展示；不再决定任何一类是否生效 */
    public static String active(Context c) { return YuelRepo.get(c).setting("dress_active", ""); }
    public static String label(Context c) { return labelOf(active(c)); }
    /** 主题槽单独决定强调色，其他分类互不干扰 */
    public static int accent(Context c) {
        sync(c);
        return themeAccent != 0 ? themeAccent : UiKit.BRAND;
    }
    /** 我方气泡只由「气泡」槽决定；对方气泡始终跟随表面色 */
    public static GradientDrawable bubble(Context c, boolean mine, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        String a = slot(c, "气泡");
        int r = UiKit.dp(c, radiusDp);
        if (mine && "d_ocean".equals(a)) {
            d.setOrientation(GradientDrawable.Orientation.TL_BR);
            d.setColors(new int[]{0xFF74C9FF, 0xFF9BE9D2}); d.setCornerRadius(UiKit.dp(c, 20));
        } else if (mine && "d_night".equals(a)) {
            d.setOrientation(GradientDrawable.Orientation.TL_BR);
            d.setColors(new int[]{0xFF4B65D6, 0xFF8A5CE6}); d.setCornerRadius(UiKit.dp(c, 20));
        } else {
            d.setColor(mine ? UiKit.brand() : UiKit.surface()); d.setCornerRadius(r);
            if (!mine) d.setStroke(Math.max(1, UiKit.dp(c, 1)), UiKit.line());
        }
        return d;
    }
    public static int bubbleText(Context c, boolean mine) { return mine ? 0xFFFFFFFF : UiKit.text(); }
    /** 头像框只由「头像框」槽决定 */
    public static GradientDrawable frame(Context c) {
        String a = slot(c, "头像框");
        if (!"d_star".equals(a) && !"d_gold".equals(a)) return null;
        GradientDrawable d = new GradientDrawable(); d.setShape(GradientDrawable.OVAL);
        d.setColor(0x00000000);
        d.setStroke(Math.max(2, UiKit.dp(c, "d_gold".equals(a) ? 3 : 2)),
                "d_gold".equals(a) ? 0xFFE4A11B : 0xFF6FB7FF);
        return d;
    }
    /** 挂件只由「挂件」槽决定 */
    public static boolean hasPendant(Context c) { return "d_paw".equals(slot(c, "挂件")); }
    /** 供 YEC 自检：四槽真实往返且互不覆盖 */
    public static boolean selfTest(Context c) {
        try {
            String[] old = new String[SLOTS.length];
            for (int i = 0; i < SLOTS.length; i++) old[i] = YuelRepo.get(c).setting(SLOTS[i], "");
            String oldActive = active(c);
            boolean ok = IDS.length == LABELS.length && CATS.length == SLOTS.length;
            // 1) 单独设气泡，头像框/挂件/主题保持空
            for (int i = 0; i < SLOTS.length; i++) YuelRepo.get(c).setSetting(SLOTS[i], "");
            setSlot(c, "气泡", "d_ocean");
            ok = ok && "d_ocean".equals(slot(c, "气泡")) && frame(c) == null && !hasPendant(c)
                    && accent(c) == UiKit.BRAND && bubble(c, true, 16) != null;
            // 2) 再设头像框，气泡不受影响（核心回归：换头像框不会丢气泡）
            setSlot(c, "头像框", "d_star");
            ok = ok && "d_ocean".equals(slot(c, "气泡")) && frame(c) != null && !hasPendant(c);
            setSlot(c, "挂件", "d_paw");
            ok = ok && hasPendant(c) && "d_ocean".equals(slot(c, "气泡")) && frame(c) != null;
            setSlot(c, "主题", "d_minimal");
            ok = ok && accent(c) == 0xFF334155 && "d_ocean".equals(slot(c, "气泡"))
                    && frame(c) != null && hasPendant(c);
            setSlot(c, "头像框", "d_gold");
            ok = ok && "d_ocean".equals(slot(c, "气泡")) && frame(c) != null;
            // 3) 恢复现场
            for (int i = 0; i < SLOTS.length; i++) YuelRepo.get(c).setSetting(SLOTS[i], old[i]);
            YuelRepo.get(c).setSetting("dress_active", oldActive);
            sync(c);
            return ok;
        } catch (Throwable t) { return false; }
    }
    public static String status(Context c) {
        return "气泡 " + labelOf(slot(c, "气泡")) + " · 头像框 " + labelOf(slot(c, "头像框"))
                + " · 主题 " + labelOf(slot(c, "主题")) + " · 挂件 " + labelOf(slot(c, "挂件"))
                + " · 强调色 #" + Integer.toHexString(accent(c) & 0xFFFFFF);
    }
}
