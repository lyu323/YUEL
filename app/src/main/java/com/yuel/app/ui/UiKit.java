package com.yuel.app.ui;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.yuel.app.R;

/** YUEL UI 组件工厂：按设计图重制的浅色卡片 / 头像 / 气泡 / 行 / 角标，纯代码零第三方素材。 */
public final class UiKit {
    public static final int BRAND = 0xFF2D7DFF, GREEN = 0xFF07C160, RED = 0xFFFA5151;
    public static final int TEXT = 0xFF1A1C22, SUB = 0xFF8A909C, LINE = 0xFFEDEFF4;

    private UiKit() {}

    public static int dp(Context c, int v) {
        return Math.round(c.getResources().getDisplayMetrics().density * v);
    }
    public static GradientDrawable round(int color, int r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dpR(r)); return d;
    }
    private static float dpR(int r) { return r * 3f; }

    public static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    public static View divider(Context c) {
        View v = new View(c); v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, 1);
        p.leftMargin = dp(c, 76); v.setLayoutParams(p);
        return v;
    }
    public static View gap(Context c, int h) {
        View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(c, h)));
        return v;
    }

    /** 渐变头像 + 首字 + 可选在线小点 */
    public static FrameLayout avatar(Context c, String letter, int variant, int dot) {
        int size = dp(c, 46);
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        int[] res = {R.drawable.bg_avatar_0, R.drawable.bg_avatar_1, R.drawable.bg_avatar_2,
                R.drawable.bg_avatar_3, R.drawable.bg_avatar_4, R.drawable.bg_avatar_5};
        View bg = new View(c); bg.setBackgroundResource(res[Math.abs(variant) % res.length]);
        f.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        TextView t = text(c, letter, 19, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        if (dot != 0) {
            View d = new View(c);
            int dr = dot == 1 ? R.drawable.bg_dot_green : dot == 2 ? R.drawable.bg_dot_blue : R.drawable.bg_dot_yellow;
            d.setBackgroundResource(dr);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(c, 12), dp(c, 12));
            p.gravity = Gravity.END | Gravity.BOTTOM;
            f.addView(d, p);
        }
        return f;
    }

    /** 会话行：头像 + 标题/摘要 + 时间/角标/箭头 */
    public static LinearLayout conversationRow(Context c, String name, String summary, String time,
                                               int variant, int dot, int badge, boolean arrow,
                                               View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 70));
        row.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        row.setBackgroundColor(0xFFFFFFFF);
        String first = name.isEmpty() ? "Y" : name.substring(0, 1);
        row.addView(avatar(c, first, variant, dot));
        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
        mp.leftMargin = dp(c, 12); mp.rightMargin = dp(c, 8);
        mid.setLayoutParams(mp);
        mid.addView(text(c, name, 16, TEXT, true));
        TextView s = text(c, summary, 12, SUB, false);
        s.setSingleLine(true); s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(c, 4); s.setLayoutParams(sp);
        mid.addView(s);
        row.addView(mid);
        LinearLayout right = new LinearLayout(c);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        right.addView(text(c, time, 11, SUB, false));
        if (badge > 0) {
            TextView b = text(c, badge > 99 ? "99+" : String.valueOf(badge), 10, 0xFFFFFFFF, true);
            b.setBackgroundResource(R.drawable.bg_badge);
            b.setGravity(Gravity.CENTER); b.setMinWidth(dp(c, 18)); b.setMinHeight(dp(c, 18));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, dp(c, 18));
            bp.topMargin = dp(c, 6); bp.gravity = Gravity.END; b.setLayoutParams(bp);
            right.addView(b);
        }
        row.addView(right);
        if (arrow) {
            ImageView a = new ImageView(c); a.setImageResource(R.drawable.ic_chevron);
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(dp(c, 14), dp(c, 14));
            ap.leftMargin = dp(c, 4); a.setLayoutParams(ap); row.addView(a);
        }
        if (click != null) row.setOnClickListener(click);
        return row;
    }

    /** 功能行：emoji 彩色图标 + 标题 + 箭头 */
    public static LinearLayout iconRow(Context c, String emoji, String title, int iconSize,
                                       View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 52));
        row.setPadding(0, dp(c, 8), 0, dp(c, 8));
        TextView ic = text(c, emoji, 20, TEXT, false);
        ic.setGravity(Gravity.CENTER); ic.setBackgroundResource(R.drawable.bg_icon_soft);
        int s = dp(c, iconSize);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(s, s);
        ic.setLayoutParams(ip); row.addView(ic);
        TextView t = text(c, title, 15, TEXT, false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = dp(c, 14); t.setLayoutParams(tp); row.addView(t);
        ImageView a = new ImageView(c); a.setImageResource(R.drawable.ic_chevron);
        row.addView(a, new LinearLayout.LayoutParams(dp(c, 14), dp(c, 14)));
        if (click != null) row.setOnClickListener(click);
        return row;
    }

    /** 聊天气泡：mine 右蓝 / peer 左白；type 0=文字 1=图片 2=语音 */
    public static LinearLayout bubble(Context c, boolean mine, int type, String s, int variant) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(mine ? Gravity.END : Gravity.START);
        row.setPadding(0, dp(c, 7), 0, dp(c, 7));
        String av = mine ? "我" : "友";
        if (!mine) {
            FrameLayout a = avatar(c, av, variant, 0);
            a.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
            row.addView(a);
        }
        View body;
        if (type == 1) {
            body = new View(c); body.setBackgroundResource(R.drawable.bg_photo);
            body.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 116), dp(c, 150)));
        } else if (type == 2) {
            LinearLayout v = new LinearLayout(c);
            v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL);
            v.setBackgroundResource(R.drawable.bubble_mine);
            v.setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9));
            ImageView sp = new ImageView(c); sp.setImageResource(R.drawable.ic_speaker);
            v.addView(sp, new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)));
            TextView t = text(c, s, 13, 0xFFFFFFFF, true);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.leftMargin = dp(c, 8); t.setLayoutParams(tp); v.addView(t);
            body = v;
        } else {
            TextView t = text(c, s, 15, mine ? 0xFFFFFFFF : TEXT, false);
            t.setBackgroundResource(mine ? R.drawable.bubble_mine : R.drawable.bubble_peer);
            t.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
            t.setMaxWidth(dp(c, 240));
            body = t;
        }
        LinearLayout.LayoutParams bp = body.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) body.getLayoutParams()
                : new LinearLayout.LayoutParams(-2, -2);
        bp.leftMargin = dp(c, 8); bp.rightMargin = dp(c, 8);
        row.addView(body, bp);
        if (mine) {
            FrameLayout a = avatar(c, av, 0, 0);
            a.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
            row.addView(a);
        }
        return row;
    }

    /** 安全中心报告卡片 */
    public static LinearLayout reportCard(Context c, String title, String detail, int levelColor) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(c, 10); card.setLayoutParams(p);
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL);
        View barV = new View(c); barV.setBackgroundColor(levelColor);
        head.addView(barV, new LinearLayout.LayoutParams(dp(c, 3), dp(c, 16)));
        TextView t = text(c, title, 15, TEXT, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = dp(c, 10); t.setLayoutParams(tp); head.addView(t);
        card.addView(head);
        if (detail != null && !detail.isEmpty()) {
            TextView d = text(c, detail, 12, SUB, false);
            LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(-1, -2);
            dp2.topMargin = dp(c, 8); d.setLayoutParams(dp2); card.addView(d);
        }
        return card;
    }
}
