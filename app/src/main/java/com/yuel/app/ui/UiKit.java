package com.yuel.app.ui;

import android.content.Context;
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
import com.yuel.app.data.YuelModels;

/** YUEL 2.0.0 UI 组件工厂：语义色随夜间模式切换，组件直接绑定真实 DB 模型。 */
public final class UiKit {
    public static final int BRAND = 0xFF2D7DFF, GREEN = 0xFF07C160, RED = 0xFFFA5151;
    public static final int TEXT = 0xFF1A1C22, SUB = 0xFF8A909C, LINE = 0xFFEDEFF4;
    public static volatile boolean dark = false;

    private UiKit() {}
    public static int dp(Context c, int v) {
        return Math.round(c.getResources().getDisplayMetrics().density * v);
    }
    public static int bg() { return dark ? 0xFF10141C : 0xFFF4F6FA; }
    public static int surface() { return dark ? 0xFF1A2130 : 0xFFFFFFFF; }
    public static int surface2() { return dark ? 0xFF222B3C : 0xFFF8F9FC; }
    public static int text() { return dark ? 0xFFE9EDF5 : TEXT; }
    public static int sub() { return dark ? 0xFF8A93A5 : SUB; }
    public static int line() { return dark ? 0xFF2A3345 : LINE; }
    /** 3.7.0 主题装扮真实生效：全局按钮/链接/强调色随「主题」槽切换 */
    public static int brand() {
        int t = YuelDress.themeColor();
        return t != 0 ? t : (dark ? 0xFF5B9BFF : BRAND);
    }
    public static int green() { return GREEN; }
    public static int red() { return RED; }
    /** 把裁剪图标缩放成可放入输入框的小 drawable */
    public static android.graphics.drawable.Drawable smallIcon(Context c, int res, int sizeDp) {
        android.graphics.drawable.Drawable d = androidx.core.content.ContextCompat.getDrawable(c, res);
        if (d == null) return null;
        d.setBounds(0, 0, dp(c, sizeDp), dp(c, sizeDp));
        return d;
    }
    public static GradientDrawable round(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color);
        d.setCornerRadius(dpR(r)); return d;
    }
    /** 3.14.0 圆角此前写死 r*3 像素：在 2x 屏上等于 24dp、3x 屏才等于 16dp，
     *  卡片/按钮/chip 在不同密度设备上大小不一致；改为按真实 density 计算。 */
    private static float dpR(int r) {
        return r * android.content.res.Resources.getSystem().getDisplayMetrics().density;
    }
    /** 3.14.0 语义胶囊：用于状态/质量/诊断等短标签，圆角与描边统一 */
    public static TextView pill(Context c, String s, int fg, int bg) {
        TextView t = text(c, s, 12, fg, true);
        GradientDrawable d = round(bg, 999);
        d.setStroke(Math.max(1, dp(c, 1)), line());
        t.setBackground(d); t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        return t;
    }

    public static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    public static TextView title(Context c, String s) { return text(c, s, 15, text(), true); }
    public static View divider(Context c) {
        View v = new View(c); v.setBackgroundColor(line());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1)));
        p.leftMargin = dp(c, 60); v.setLayoutParams(p);
        return v;
    }
    public static View gap(Context c, int h) {
        View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(c, h)));
        return v;
    }
    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = round(surface(), 16);
        d.setStroke(Math.max(1, dp(c, 1)), line());
        l.setBackground(d);
        l.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(c, 10); l.setLayoutParams(p);
        return l;
    }
    public static TextView chip(Context c, String s) {
        TextView t = text(c, s, 12, text(), false);
        GradientDrawable d = round(surface2(), 999);
        d.setStroke(Math.max(1, dp(c, 1)), line());
        t.setBackground(d);
        t.setPadding(dp(c, 12), dp(c, 5), dp(c, 12), dp(c, 5));
        return t;
    }
    public static TextView button(Context c, String s, int color) {
        TextView t = text(c, s, 14, 0xFFFFFFFF, true);
        t.setBackground(round(color, 14));
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        return t;
    }

    public static FrameLayout avatar(Context c, String letter, int variant, int dot) {
        int size = dp(c, 46);
        FrameLayout f = new FrameLayout(c);
        f.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        int[] res = {R.drawable.bg_avatar_0, R.drawable.bg_avatar_1, R.drawable.bg_avatar_2,
                R.drawable.bg_avatar_3, R.drawable.bg_avatar_4, R.drawable.bg_avatar_5};
        View bg = new View(c); bg.setBackgroundResource(res[Math.abs(variant) % res.length]);
        f.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        TextView t = text(c, letter, 19, dark ? 0xFF9FC2FF : 0xFF2D5FA8, true); t.setGravity(Gravity.CENTER);
        f.addView(t, new FrameLayout.LayoutParams(-1, -1));
        if (dot != 0) {
            View d = new View(c);
            d.setBackgroundResource(dot == 1 ? R.drawable.bg_dot_green : dot == 2 ? R.drawable.bg_dot_blue : R.drawable.bg_dot_yellow);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(dp(c, 12), dp(c, 12));
            p.gravity = Gravity.END | Gravity.BOTTOM; f.addView(d, p);
        }
        return f;
    }

    /** 会话行（真实 Conv 模型） */
    public static LinearLayout conversationRow(Context c, YuelModels.Conv x, View.OnClickListener click) {
        return conversationRow(c, x.name, x.summary, x.time, x.avatar, 0, x.badge, true, click);
    }
    public static LinearLayout conversationRow(Context c, String name, String summary, String time,
                                               int variant, int dot, int badge, boolean arrow,
                                               View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 70));
        row.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        row.setBackgroundColor(surface());
        row.addView(avatar(c, name.isEmpty() ? "Y" : name.substring(0, 1), variant, dot));
        LinearLayout mid = new LinearLayout(c); mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
        mp.leftMargin = dp(c, 12); mp.rightMargin = dp(c, 8); mid.setLayoutParams(mp);
        mid.addView(text(c, name, 16, text(), true));
        TextView s = text(c, summary == null ? "" : summary, 12, sub(), false);
        s.setSingleLine(true); s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(c, 4); s.setLayoutParams(sp); mid.addView(s);
        row.addView(mid);
        LinearLayout right = new LinearLayout(c);
        right.setOrientation(LinearLayout.VERTICAL); right.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        right.addView(text(c, time == null ? "" : time, 11, sub(), false));
        if (badge > 0) {
            TextView b = text(c, badge > 99 ? "99+" : String.valueOf(badge), 10, 0xFFFFFFFF, true);
            b.setBackground(round(red(), 999)); b.setGravity(Gravity.CENTER);
            b.setMinWidth(dp(c, 18)); b.setMinHeight(dp(c, 18));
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

    /** 使用图二图三裁剪图标的功能行（版式与 emoji 版完全一致） */
    public static LinearLayout iconRowIcon(Context c, int iconRes, String title, int iconSize,
                                          View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 52)); row.setPadding(0, dp(c, 8), 0, dp(c, 8));
        int s = dp(c, iconSize);
        if (iconRes != 0) {
            ImageView ic = new ImageView(c); ic.setImageResource(iconRes);
            ic.setLayoutParams(new LinearLayout.LayoutParams(s, s));
            ic.setScaleType(ImageView.ScaleType.FIT_CENTER); row.addView(ic);
        } else {
            // 3.14.0 无裁剪图标时不再 setImageResource(0)，改用语义色圆角字母块
            TextView ic = text(c, title.isEmpty() ? "Y" : title.substring(0, 1), 14, brand(), true);
            ic.setGravity(Gravity.CENTER); ic.setBackground(round(brandSoft(), 10));
            ic.setLayoutParams(new LinearLayout.LayoutParams(s, s)); row.addView(ic);
        }
        TextView t = text(c, title, 15, text(), false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = dp(c, 14); t.setLayoutParams(tp); row.addView(t);
        ImageView a = new ImageView(c); a.setImageResource(R.drawable.ic_chevron);
        row.addView(a, new LinearLayout.LayoutParams(dp(c, 14), dp(c, 14)));
        if (click != null) row.setOnClickListener(click);
        return row;
    }

    public static LinearLayout iconRow(Context c, String emoji, String title, int iconSize,
                                       View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 52)); row.setPadding(0, dp(c, 8), 0, dp(c, 8));
        TextView ic = text(c, emoji, 20, text(), false);
        ic.setGravity(Gravity.CENTER); ic.setBackground(round(brandSoft(), 10));
        int s = dp(c, iconSize); ic.setLayoutParams(new LinearLayout.LayoutParams(s, s)); row.addView(ic);
        TextView t = text(c, title, 15, text(), false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = dp(c, 14); t.setLayoutParams(tp); row.addView(t);
        ImageView a = new ImageView(c); a.setImageResource(R.drawable.ic_chevron);
        row.addView(a, new LinearLayout.LayoutParams(dp(c, 14), dp(c, 14)));
        if (click != null) row.setOnClickListener(click);
        return row;
    }
    private static int brandSoft() { return dark ? 0xFF26334A : 0xFFEAF2FF; }

    /** 聊天气泡：mine 右蓝 / peer 左主题色；type 0=文字 1=图片 2=语音 3=文件
     *  气泡放进 weight=1 的横向容器里，长 URL 只在容器内换行，不会被挤出屏幕；
     *  链接自动可点；图片消息显示真实降采样缩略图；送达标志在气泡下方右对齐。 */
    public static LinearLayout bubble(Context c, boolean mine, int type, String s, int variant) {
        return bubble(c, mine, type, s, variant, false);
    }
    public static LinearLayout bubble(Context c, boolean mine, int type, String s, int variant, boolean delivered) {
        return bubble(c, mine, type, s, variant, delivered, "", 0L);
    }
    /** 3.1.0 带消息 id 与时间：未送达超过 10 秒显示真实状态并提供「重封装 + 补发」入口，不再干等 */
    public static LinearLayout bubble(Context c, boolean mine, int type, String s, int variant,
                                      boolean delivered, final String mid, long ts) {
        return bubble(c, mine, type, s, variant, delivered, mid, ts, false);
    }
    /** 3.4.0 localOnly：本机账本通知/控制回执不显示"发送中/未送达"，也不提供网络化重试入口 */
    public static LinearLayout bubble(Context c, boolean mine, int type, String s, int variant,
                                      boolean delivered, final String mid, long ts,
                                      final boolean localOnly) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(mine ? Gravity.END : Gravity.START);
        row.setPadding(0, dp(c, 5), 0, dp(c, 5));
        if (!mine) {
            FrameLayout a = dressAvatar(c, avatar(c, "友", variant, 0));
            a.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36))); row.addView(a);
        }
        LinearLayout holder = new LinearLayout(c);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setGravity(mine ? Gravity.END : Gravity.START);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, -2, 1f);
        hp.leftMargin = dp(c, 8); hp.rightMargin = dp(c, 8);
        holder.setLayoutParams(hp);

        if (type == 1) {
            // 图片消息：body 形如 "🖼 名称 | 路径"，真实缩略图由降采样解码得到
            String path = s == null ? "" : s;
            int bar = path.lastIndexOf('|');
            if (bar >= 0) path = path.substring(bar + 1).trim();
            android.graphics.Bitmap bm = com.yuel.app.core.yec.YecStabilityGuard.guardBitmap(path, dp(c, 420));
            String disp = mediaDisplay(s);
            if (bm != null) {
                ImageView im = new ImageView(c);
                im.setImageBitmap(bm); im.setScaleType(ImageView.ScaleType.CENTER_CROP);
                final String previewPath = path, previewName = disp;
                im.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { YuelPreview.show(c, previewPath, previewName); }
                });
                GradientDrawable bg = YuelDress.bubble(c, mine, 16);
                im.setBackground(bg);
                holder.addView(im, new LinearLayout.LayoutParams(dp(c, 170), dp(c, 170)));
            } else {
                TextView ph = textBubble(c, mine, "🖼 " + disp + "\n（文件传输中或本机无此文件）");
                holder.addView(ph);
            }
        } else if (type == 3) {
            holder.addView(mediaCard(c, mine, s));
        } else if (type == 4) {
            holder.addView(locationCard(c, mine, s));
        } else if (type == 5 || type == 6) {
            holder.addView(transferCard(c, mine, s, type == 6));
        } else if (type == 7) {
            holder.addView(receiptCard(c, mine, s));
        } else if (type == 2) {
            // 3.6.0 语音气泡：解析 YUELF|key|显示名|真实路径，点击用 MediaPlayer 播放，不再显示索引串
            String[] seg = (s == null ? "" : s).split("\\|", 4);
            final String path = seg.length > 3 ? seg[3] : "";
            String disp = seg.length > 2 ? seg[2] : "语音消息";
            boolean exists = !path.isEmpty() && new java.io.File(path).exists();
            LinearLayout v = new LinearLayout(c);
            v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL);
            v.setBackground(YuelDress.bubble(c, true, 16));
            v.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
            ImageView sp = new ImageView(c); sp.setImageResource(R.drawable.ic_speaker);
            sp.setColorFilter(mine ? 0xFFFFFFFF : brand());
            v.addView(sp, new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)));
            TextView t = text(c, (exists ? "▶ " : "") + disp
                    + (exists ? "" : "（语音传输中）"), 13,
                    mine ? 0xFFFFFFFF : text(), true);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.leftMargin = dp(c, 8); t.setLayoutParams(tp); v.addView(t);
            if (exists) v.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View w) { playAudio(c, path); }
            });
            holder.addView(v, new LinearLayout.LayoutParams(-2, -2));
        } else {
            holder.addView(textBubble(c, mine, s == null ? "" : s));
        }
        if (mine) {
            final boolean stale = !localOnly && !delivered && ts > 0
                    && System.currentTimeMillis() - ts > 10000L;
            TextView flag = text(c, localOnly ? "本地记录" : delivered ? "已送达"
                    : (stale ? "未送达 · 点按重试" : "发送中"),
                    10, stale ? 0xFFFF7A45 : sub(), false);
            if (stale) flag.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        com.yuel.app.data.YuelRepo r = com.yuel.app.data.YuelRepo.get(c);
                        r.wakeLink();
                        if (mid != null && !mid.isEmpty()) r.resendPacket(mid, "");
                        r.retryUndelivered();
                        android.widget.Toast.makeText(c, "已重新封装并补发，等待对端确认",
                                android.widget.Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {}
                }
            });
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-2, -2);
            fp.topMargin = dp(c, 3); fp.rightMargin = dp(c, 2);
            fp.gravity = Gravity.END;
            holder.addView(flag, fp);  // 送达标志不再放在气泡与头像之间
        }
        row.addView(holder, hp);
        if (mine) {
            FrameLayout a = dressAvatar(c, avatar(c, "我", 0, 0));
            a.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36))); row.addView(a);
        }
        return row;
    }
    /** 装扮生效：头像框描边 + 猫爪挂件，全部叠在真实头像之上 */
    private static FrameLayout dressAvatar(Context c, FrameLayout base) {
        FrameLayout wrap = new FrameLayout(c);
        wrap.addView(base, new FrameLayout.LayoutParams(-1, -1));
        GradientDrawable fr = YuelDress.frame(c);
        if (fr != null) {
            View ring = new View(c); ring.setBackground(fr);
            wrap.addView(ring, new FrameLayout.LayoutParams(-1, -1));
        }
        if (YuelDress.hasPendant(c)) {
            TextView paw = text(c, "🐾", 10, 0xFFFFFFFF, false);
            paw.setGravity(Gravity.CENTER);
            paw.setBackground(round(YuelDress.accent(c), 999));
            FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(dp(c, 16), dp(c, 16));
            pp.gravity = Gravity.END | Gravity.BOTTOM; wrap.addView(paw, pp);
        }
        return wrap;
    }
    /** body 形如 YUELF|key|display|path；最后一段是真实本地路径 */
    private static String mediaPath(String s) {
        if (s == null) return "";
        int bar = s.lastIndexOf('|');
        return bar >= 0 ? s.substring(bar + 1).trim() : "";
    }
    private static String mediaDisplay(String s) {
        if (s == null) return "媒体文件";
        String[] p = s.split("\\|", 4);
        return p.length > 2 ? p[2] : "媒体文件";
    }
    private static String mimeOf(String name) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".mov") || n.endsWith(".3gp")) return "video/*";
        if (n.endsWith(".mp3") || n.endsWith(".m4a") || n.endsWith(".aac") || n.endsWith(".wav")) return "audio/*";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")) return "image/*";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".txt") || n.endsWith(".log")) return "text/plain";
        return "*/*";
    }
    /** 用 FileProvider 把真实收到的文件交给系统 App 打开（视频/音频/文档都可用） */
    private static void openFile(Context c, String path, String name) {
        if (path == null || path.isEmpty() || !new java.io.File(path).exists()) return;
        try {
            android.net.Uri u = androidx.core.content.FileProvider.getUriForFile(
                    c, "com.yuel.yuel.fileprovider", new java.io.File(path));
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            i.setDataAndType(u, mimeOf(name));
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable ignored) {}
    }
    private static LinearLayout mediaCard(Context c, boolean mine, String s) {
        final String path = mediaPath(s), name = mediaDisplay(s);
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL);
        v.setBackground(YuelDress.bubble(c, mine, 16));
        v.setPadding(dp(c, 13), dp(c, 11), dp(c, 13), dp(c, 11));
        TextView ic = text(c, "📎", 22, YuelDress.bubbleText(c, mine), false);
        v.addView(ic);
        LinearLayout mid = new LinearLayout(c); mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
        mp.leftMargin = dp(c, 10); mid.setLayoutParams(mp);
        mid.addView(text(c, name, 14, YuelDress.bubbleText(c, mine), true));
        java.io.File f = new java.io.File(path);
        String sub = f.exists() ? (path.isEmpty() ? "" : String.format(java.util.Locale.CHINA,
                "%.1f KB · 点击打开", f.length() / 1024.0)) : "文件传输中…";
        mid.addView(text(c, sub, 11, YuelDress.bubbleText(c, mine), false));
        v.addView(mid);
        if (f.exists()) v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                int k = com.yuel.app.data.YuelStorage.kindOf(name);
                if (k == com.yuel.app.data.YuelStorage.IMG || k == com.yuel.app.data.YuelStorage.VID)
                    YuelPreview.show(c, path, name);
                else openFile(c, path, name);
            }
        });
        return v;
    }
    /** 位置卡片：真实经纬度 + 精度，点击交给系统地图 App */
    private static LinearLayout locationCard(Context c, boolean mine, String s) {
        double lat = 0, lng = 0, acc = 0;
        try {
            org.json.JSONObject o = new org.json.JSONObject(s == null ? "" : s);
            lat = o.optDouble("lat", 0); lng = o.optDouble("lng", 0); acc = o.optDouble("acc", 0);
        } catch (Exception ignored) {}
        final double fl = lat, fg = lng;
        LinearLayout v = new LinearLayout(c); v.setOrientation(LinearLayout.VERTICAL);
        v.setBackground(YuelDress.bubble(c, mine, 16));
        v.setPadding(dp(c, 13), dp(c, 11), dp(c, 13), dp(c, 11));
        v.addView(text(c, "📍 位置", 13, YuelDress.bubbleText(c, mine), true));
        TextView t = text(c, String.format(java.util.Locale.CHINA, "%.6f, %.6f", lat, lng)
                + "\n精度 " + (int) acc + "m · 点击用地图打开", 12,
                YuelDress.bubbleText(c, mine), false);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dp(c, 5); t.setLayoutParams(tp); v.addView(t);
        t.setMaxWidth(dp(c, 230));
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                try {
                    android.content.Intent i = new android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("geo:" + fl + "," + fg + "?z=16"));
                    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(i);
                } catch (Throwable ignored) {}
            }
        });
        return v;
    }
    /** 3.5.0 转账/红包卡片：对齐参考图 —— 宽橙金气泡、左侧圆环勾、¥金额 + 状态、
     *  底部「转账/红包」标签与气泡尖角。状态全部取自真实 purses 单据，
     *  对端领取后由 claim 控制包回送，发出方自动变成「已被接收」。 */
    private static View transferCard(final Context c, boolean mine, final String s, boolean gift) {
        double amt = 0; String note = "", tid = "";
        try {
            org.json.JSONObject o = new org.json.JSONObject(s == null ? "" : s);
            amt = o.optDouble("amt", 0); note = o.optString("note", ""); tid = o.optString("tid", "");
        } catch (Exception ignored) {}
        final com.yuel.app.data.YuelModels.Purse p = tid.isEmpty() ? null
                : com.yuel.app.data.YuelDb.get(c).purse(tid);
        String state = p == null ? "" : p.state;
        boolean claimed = com.yuel.app.data.YuelDb.P_CLAIMED.equals(state);
        boolean in = p != null && "in".equals(p.direction);
        boolean dim = com.yuel.app.data.YuelDb.P_REFUNDED.equals(state)
                || com.yuel.app.data.YuelDb.P_EXPIRED.equals(state);
        String tag;
        if (claimed) tag = in ? "已收款" : "已被接收";
        else if (com.yuel.app.data.YuelDb.P_REFUNDED.equals(state)) tag = "已退还";
        else if (com.yuel.app.data.YuelDb.P_EXPIRED.equals(state)) tag = "已过期 · 未入账";
        else if (com.yuel.app.data.YuelDb.P_PENDING.equals(state)) {
            long left = Math.max(0, p.expire - System.currentTimeMillis());
            // 3.5.0：对面发给我显示「未收款」；我发出去显示「等待对方领取」
            tag = (in ? "未收款 · 点击领取" : "等待对方领取") + " · " + (left / 3600000L) + "小时";
        } else tag = in ? "未收款" : "待领取";

        int[] colors = dim ? new int[]{0xFFB6A89B, 0xFF9E8E80}
                : new int[]{0xFFD9953E, 0xFFC07A28};
        LinearLayout wrap = new LinearLayout(c); wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(mine ? Gravity.END : Gravity.START);
        wrap.setClipChildren(false); wrap.setClipToPadding(false);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));

        LinearLayout v = new LinearLayout(c); v.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        gd.setCornerRadius(dp(c, 10)); v.setBackground(gd);
        v.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 10));
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, -2, 1f);
        v.setLayoutParams(vp);

        LinearLayout head = new LinearLayout(c); head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout ring = new FrameLayout(c);
        GradientDrawable rd = new GradientDrawable(); rd.setShape(GradientDrawable.OVAL);
        rd.setColor(0x00000000); rd.setStroke(Math.max(2, dp(c, 3)),
                claimed ? 0xAAFFFFFF : 0x66FFFFFF);
        ring.setBackground(rd);
        ring.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 54), dp(c, 54)));
        TextView check = text(c, "✓", 30, claimed ? 0xEEFFFFFF : 0xAAFFFFFF, true);
        check.setGravity(Gravity.CENTER);
        ring.addView(check, new FrameLayout.LayoutParams(-1, -1));
        head.addView(ring);
        LinearLayout info = new LinearLayout(c); info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(0, -2, 1f);
        ip.leftMargin = dp(c, 14); info.setLayoutParams(ip);
        info.addView(text(c, "¥" + String.format(java.util.Locale.CHINA, "%.2f", amt),
                24, 0xFFFFFFFF, true));
        TextView st = text(c, tag, 14, 0xEEFFFFFF, false);
        st.setSingleLine(true); st.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(c, 3); st.setLayoutParams(sp); info.addView(st);
        if (!note.isEmpty()) {
            TextView nt = text(c, note, 11, 0xBBFFFFFF, false);
            nt.setSingleLine(true); nt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(nt);
        }
        head.addView(info);
        v.addView(head, new LinearLayout.LayoutParams(-1, -2));

        View sep = new View(c); sep.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams sepP = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1)));
        sepP.topMargin = dp(c, 12); sep.setLayoutParams(sepP); v.addView(sep);
        TextView label = text(c, gift ? "红包" : "转账", 12, 0xDDFFFFFF, false);
        LinearLayout.LayoutParams lpp = new LinearLayout.LayoutParams(-1, -2);
        lpp.topMargin = dp(c, 7); label.setLayoutParams(lpp); v.addView(label);

        // 气泡尖角：同色小方块旋转 45° 压在卡片边缘
        View tail = new View(c);
        GradientDrawable td = new GradientDrawable(); td.setColor(colors[1]);
        tail.setBackground(td); tail.setRotation(45f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(c, 13), dp(c, 13));
        tlp.topMargin = dp(c, 24);
        if (mine) tlp.leftMargin = -dp(c, 7); else tlp.rightMargin = -dp(c, 7);
        tail.setLayoutParams(tlp);

        if (mine) { wrap.addView(v); wrap.addView(tail); }
        else { wrap.addView(tail); wrap.addView(v); }

        if (p != null && com.yuel.app.data.YuelDb.P_PENDING.equals(state)) {
            final boolean receivable = in;
            final String fTid = tid;
            wrap.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    if (receivable) {
                        new androidx.appcompat.app.AlertDialog.Builder(c).setTitle("领取")
                            .setMessage("领取后将记入本机钱包账本，并自动回送「已领取」给对方，确认领取？")
                            .setPositiveButton("领取", new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    boolean ok = com.yuel.app.data.YuelRepo.get(c).claimTransfer(fTid);
                                    android.widget.Toast.makeText(c, ok ? "领取成功，已收款，已回送对方" : "已过期或已领取",
                                            android.widget.Toast.LENGTH_SHORT).show();
                                }
                            }).setNegativeButton("取消", null).show();
                    } else {
                        new androidx.appcompat.app.AlertDialog.Builder(c).setTitle("等待对方领取")
                            .setMessage("对方领取后会自动回送「已领取」，此卡片变为「已被接收」。24 小时未领自动退还。")
                            .setPositiveButton("撤回并退还", new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    boolean ok = com.yuel.app.data.YuelRepo.get(c).cancelTransfer(fTid);
                                    android.widget.Toast.makeText(c, ok ? "已退还" : "状态已变化",
                                            android.widget.Toast.LENGTH_SHORT).show();
                                }
                            }).setNegativeButton("关闭", null).show();
                    }
                }
            });
        }
        return wrap;
    }

    /** 3.8.0 对方领取后真实回送的「已收款」卡片：橙金气泡 + 圆环勾 + 金额 + 状态 + 类型标签 */
    private static View receiptCard(Context c, boolean mine, String s) {
        double amt = 0; int gift = 0;
        try {
            org.json.JSONObject o = new org.json.JSONObject(s == null ? "" : s);
            amt = o.optDouble("amt", 0); gift = o.optInt("gift", 0);
        } catch (Exception ignored) {}
        LinearLayout wrap = new LinearLayout(c); wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(mine ? Gravity.END : Gravity.START);
        wrap.setClipChildren(false); wrap.setClipToPadding(false);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        LinearLayout v = new LinearLayout(c); v.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFD9953E, 0xFFC07A28});
        gd.setCornerRadius(dp(c, 10)); v.setBackground(gd);
        v.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 10));
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout head = new LinearLayout(c); head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout ring = new FrameLayout(c);
        GradientDrawable rd = new GradientDrawable(); rd.setShape(GradientDrawable.OVAL);
        rd.setColor(0x00000000); rd.setStroke(Math.max(2, dp(c, 3)), 0xAAFFFFFF);
        ring.setBackground(rd);
        ring.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 54), dp(c, 54)));
        TextView check = text(c, "✓", 30, 0xEEFFFFFF, true); check.setGravity(Gravity.CENTER);
        ring.addView(check, new FrameLayout.LayoutParams(-1, -1)); head.addView(ring);
        LinearLayout info = new LinearLayout(c); info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(0, -2, 1f);
        ip.leftMargin = dp(c, 14); info.setLayoutParams(ip);
        info.addView(text(c, "¥" + String.format(java.util.Locale.CHINA, "%.2f", amt),
                24, 0xFFFFFFFF, true));
        info.addView(text(c, "已收款", 14, 0xEEFFFFFF, false));
        head.addView(info);
        v.addView(head, new LinearLayout.LayoutParams(-1, -2));
        View sep = new View(c); sep.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1)));
        sp.topMargin = dp(c, 12); sep.setLayoutParams(sp); v.addView(sep);
        TextView label = text(c, gift == 1 ? "红包" : "转账", 12, 0xDDFFFFFF, false);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
        lp2.topMargin = dp(c, 7); label.setLayoutParams(lp2); v.addView(label);
        View tail = new View(c);
        GradientDrawable td = new GradientDrawable(); td.setColor(0xFFC07A28);
        tail.setBackground(td); tail.setRotation(45f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(c, 13), dp(c, 13));
        tlp.topMargin = dp(c, 24);
        if (mine) tlp.leftMargin = -dp(c, 7); else tlp.rightMargin = -dp(c, 7);
        tail.setLayoutParams(tlp);
        if (mine) { wrap.addView(v); wrap.addView(tail); }
        else { wrap.addView(tail); wrap.addView(v); }
        return wrap;
    }

    /** 3.6.0 语音消息真实播放：同一时刻只放一个，点第二下停止，退出页面自动释放 */
    private static android.media.MediaPlayer voicePlayer;
    private static volatile String voicePlaying = "";
    public static synchronized void playAudio(Context c, String path) {
        if (path == null || path.isEmpty()) return;
        if (path.equals(voicePlaying)) { stopAudio(); return; }
        stopAudio();
        android.media.MediaPlayer mp = null;
        try {
            mp = new android.media.MediaPlayer();
            mp.setAudioStreamType(android.media.AudioManager.STREAM_MUSIC);
            mp.setDataSource(path); mp.prepare(); mp.start();
            mp.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(android.media.MediaPlayer m) { stopAudio(); }
            });
            mp.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
                @Override public boolean onError(android.media.MediaPlayer m, int what, int extra) {
                    stopAudio(); return true;
                }
            });
            voicePlayer = mp; voicePlaying = path;
        } catch (Throwable ignored) {
            // 3.9.0 播放失败必须释放解码器，否则连续点几条语音后会耗尽 MediaPlayer 资源
            try { if (mp != null) mp.release(); } catch (Throwable ignored2) {}
            android.widget.Toast.makeText(c,
                    new java.io.File(path).exists()
                            ? "该语音文件编码不完整或仍在传输中" : "语音文件不存在或仍在传输中",
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }
    public static synchronized void stopAudio() {
        try { if (voicePlayer != null) { voicePlayer.stop(); voicePlayer.release(); } }
        catch (Throwable ignored) {}
        voicePlayer = null; voicePlaying = "";
    }

    private static TextView textBubble(Context c, boolean mine, String s) {
        TextView t = text(c, s, 15, YuelDress.bubbleText(c, mine), false);
        t.setBackground(YuelDress.bubble(c, mine, 16));
        t.setPadding(dp(c, 13), dp(c, 10), dp(c, 13), dp(c, 10));
        t.setMaxWidth(dp(c, 250));
        t.setLineSpacing(dp(c, 2), 1f);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
            t.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        }
        t.setLinkTextColor(mine ? 0xFFDCE9FF : brand());
        try { android.text.util.Linkify.addLinks(t, android.text.util.Linkify.WEB_URLS); }
        catch (Throwable ignored) {}
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        t.setLayoutParams(p);
        return t;
    }

    public static LinearLayout reportCard(Context c, String title, String detail, int levelColor) {
        LinearLayout card = card(c);
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(c); bar.setBackgroundColor(levelColor);
        head.addView(bar, new LinearLayout.LayoutParams(dp(c, 3), dp(c, 16)));
        TextView t = text(c, title, 15, text(), true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = dp(c, 10); t.setLayoutParams(tp); head.addView(t);
        card.addView(head);
        if (detail != null && !detail.isEmpty()) {
            TextView d = text(c, detail, 12, sub(), false);
            LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(-1, -2);
            dp2.topMargin = dp(c, 8); d.setLayoutParams(dp2); card.addView(d);
        }
        return card;
    }
}
