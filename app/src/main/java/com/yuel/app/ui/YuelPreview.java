package com.yuel.app.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.MediaStore;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.data.YuelStorage;

import java.io.File;
import java.util.List;

/** YUEL 3.0.0 统一媒体预览：真实图片可双指/双击放大拖拽，视频显示首帧并可播放，
 *  文件交给系统 App 打开；聊天气泡、文件页、相册页共用同一套真实缩略图与预览能力。 */
public final class YuelPreview {
    private YuelPreview() {}

    /** 真实缩略图：图片降采样解码，视频取首帧，其他类型返回 null 由调用方画类型图标 */
    public static Bitmap thumb(Context c, YuelStorage.Item it, int maxPx) {
        if (it == null || it.path == null) return null;
        if (it.kind == YuelStorage.IMG) return YecStabilityGuard.guardBitmap(it.path, maxPx);
        if (it.kind == YuelStorage.VID) return videoThumb(c, it.path, maxPx);
        return null;
    }
    public static Bitmap videoThumb(Context c, String path, int maxPx) {
        try {
            Bitmap b = android.media.ThumbnailUtils.createVideoThumbnail(path,
                    MediaStore.Video.Thumbnails.MINI_KIND);
            if (b == null) return null;
            float k = Math.min(1f, maxPx / (float) Math.max(b.getWidth(), b.getHeight()));
            if (k >= 1f) return b;
            Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, (int) (b.getWidth() * k)),
                    Math.max(1, (int) (b.getHeight() * k)), true);
            if (s != b) b.recycle();
            return s;
        } catch (Throwable ignored) { return null; }
    }
    public static String mime(String name) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
        if (n.matches(".*\\.(jpg|jpeg|png|gif|webp|bmp)")) return "image/*";
        if (n.matches(".*\\.(mp4|mkv|mov|3gp|webm|avi)")) return "video/*";
        if (n.matches(".*\\.(mp3|wav|m4a|aac|flac|ogg)")) return "audio/*";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.matches(".*\\.(txt|log|md|json|xml|csv)")) return "text/plain";
        if (n.endsWith(".zip") || n.endsWith(".rar") || n.endsWith(".7z")) return "application/zip";
        return "*/*";
    }
    public static void open(Context c, String path, String name) {
        if (path == null || !new File(path).exists()) return;
        try {
            Uri u = FileProvider.getUriForFile(c, "com.yuel.yuel.fileprovider", new File(path));
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, mime(name));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable ignored) {}
    }
    /** 统一预览入口：按真实文件类型给画面，不再只显示「图片 1 个 / 388.9KB」这种抽象条目 */
    public static void show(Context c, String path, String name) {
        if (path == null || !new File(path).exists()) {
            android.widget.Toast.makeText(c, "文件不存在或仍在传输中", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        YuelStorage.Item it = new YuelStorage.Item(name, path, "预览", new File(path).length(),
                new File(path).lastModified(), YuelStorage.kindOf(name));
        show(c, it);
    }
    public static void show(final Context c, final YuelStorage.Item it) {
        final Dialog d = new Dialog(c, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(c); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0B0E14);

        LinearLayout top = new LinearLayout(c); top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(UiKit.dp(c, 14), UiKit.dp(c, 12), UiKit.dp(c, 14), UiKit.dp(c, 12));
        TextView t = UiKit.text(c, it.name, 14, 0xFFFFFFFF, true);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); top.addView(t);
        TextView close = UiKit.text(c, "✕", 20, 0xFFFFFFFF, true);
        close.setPadding(UiKit.dp(c, 10), 0, 0, 0);
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); } });
        top.addView(close); root.addView(top);

        LinearLayout stage = new LinearLayout(c); stage.setOrientation(LinearLayout.VERTICAL);
        stage.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1f);
        stage.setLayoutParams(sp);

        if (it.kind == YuelStorage.IMG) {
            ZoomImageView z = new ZoomImageView(c);
            Bitmap bm = YecStabilityGuard.guardBitmap(it.path, 2200);
            if (bm != null) z.setImageBitmap(bm);
            z.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));
            stage.addView(z);
        } else if (it.kind == YuelStorage.VID) {
            ImageView im = new ImageView(c); im.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Bitmap bm = videoThumb(c, it.path, 1200);
            if (bm != null) im.setImageBitmap(bm);
            im.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));
            stage.addView(im);
            TextView play = UiKit.text(c, "▶  点击播放视频", 16, 0xFFFFFFFF, true);
            play.setGravity(Gravity.CENTER);
            GradientDrawable pd = new GradientDrawable(); pd.setColor(0x99000000);
            pd.setCornerRadius(UiKit.dp(c, 20)); play.setBackground(pd);
            play.setPadding(UiKit.dp(c, 18), UiKit.dp(c, 10), UiKit.dp(c, 18), UiKit.dp(c, 10));
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
            pp.topMargin = UiKit.dp(c, 12); play.setLayoutParams(pp);
            play.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(c, it.path, it.name); }
            });
            stage.addView(play);
        } else {
            TextView big = UiKit.text(c, kindIcon(it.kind), 64, 0xFF8FA6D0, true);
            big.setGravity(Gravity.CENTER); stage.addView(big);
            TextView nm = UiKit.text(c, it.name, 15, 0xFFE6EEFF, true);
            nm.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
            np.topMargin = UiKit.dp(c, 14); nm.setLayoutParams(np); stage.addView(nm);
        }
        root.addView(stage);

        TextView info = UiKit.text(c, YuelStorage.fmt(it.size) + " · " + YuelStorage.kindName(it.kind)
                + " · " + new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
                .format(new java.util.Date(it.ts)), 12, 0xFF93A4C4, false);
        info.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.topMargin = UiKit.dp(c, 8); ip.bottomMargin = UiKit.dp(c, 8); info.setLayoutParams(ip);
        root.addView(info);

        LinearLayout bar = new LinearLayout(c); bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER); bar.setPadding(UiKit.dp(c, 12), UiKit.dp(c, 10), UiKit.dp(c, 12), UiKit.dp(c, 20));
        bar.addView(action(c, "发送到会话", new View.OnClickListener() {
            @Override public void onClick(View v) { sendToConv(c, it); }
        }));
        bar.addView(action(c, "用系统打开", new View.OnClickListener() {
            @Override public void onClick(View v) { open(c, it.path, it.name); }
        }));
        bar.addView(action(c, "加入收藏", new View.OnClickListener() {
            @Override public void onClick(View v) {
                YuelRepo.get(c).addFavorite(it.kind == YuelStorage.IMG ? "image" : "file",
                        it.path, it.name, it.path);
                android.widget.Toast.makeText(c, "已加入收藏", android.widget.Toast.LENGTH_SHORT).show();
            }
        }));
        root.addView(bar);
        d.setContentView(root);
        try { if (d.getWindow() != null) d.getWindow().setLayout(-1, -1); } catch (Throwable ignored) {}
        d.show();
    }
    private static String kindIcon(int k) {
        return k == YuelStorage.VID ? "▶" : k == YuelStorage.AUD ? "♪" : k == YuelStorage.ZIP ? "⊞"
                : k == YuelStorage.DOC ? "▤" : "▧";
    }
    private static TextView action(Context c, String label, View.OnClickListener l) {
        TextView t = UiKit.text(c, label, 13, 0xFFFFFFFF, true);
        GradientDrawable g = new GradientDrawable(); g.setColor(0xFF24334E);
        g.setCornerRadius(UiKit.dp(c, 22)); t.setBackground(g);
        t.setGravity(Gravity.CENTER);
        t.setPadding(UiKit.dp(c, 16), UiKit.dp(c, 10), UiKit.dp(c, 16), UiKit.dp(c, 10));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
        p.leftMargin = UiKit.dp(c, 4); p.rightMargin = UiKit.dp(c, 4); t.setLayoutParams(p);
        t.setOnClickListener(l); return t;
    }
    private static void sendToConv(final Context c, final YuelStorage.Item it) {
        final YuelRepo r = YuelRepo.get(c);
        final List<YuelModels.Conv> cs = r.db().convs(0);
        if (cs.isEmpty()) { android.widget.Toast.makeText(c, "暂无会话", android.widget.Toast.LENGTH_SHORT).show(); return; }
        String[] names = new String[cs.size()];
        for (int i = 0; i < cs.size(); i++) names[i] = cs.get(i).name;
        new androidx.appcompat.app.AlertDialog.Builder(c).setTitle("发送到会话")
            .setItems(names, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    boolean ok = r.sendMedia(cs.get(w).id, new File(it.path),
                            it.kind == YuelStorage.IMG ? 1 : 3, it.name);
                    android.widget.Toast.makeText(c, ok ? "已发送真实文件" : "发送失败",
                            android.widget.Toast.LENGTH_SHORT).show();
                }
            }).show();
    }

    /** 供 YEC 自检：MIME 映射闭合、空输入 fail-closed、缩略图入口不抛异常 */
    public static boolean selfTest(Context c) {
        try {
            return "image/*".equals(mime("a.JPG")) && "video/*".equals(mime("b.mp4"))
                    && "audio/*".equals(mime("c.mp3")) && "application/pdf".equals(mime("d.pdf"))
                    && "*/*".equals(mime("e.bin")) && thumb(c, null, 100) == null
                    && videoThumb(c, "", 100) == null && kindIcon(YuelStorage.IMG).length() > 0;
        } catch (Throwable t) { return false; }
    }

    /** 双指缩放 + 双击放大 + 拖拽查看大图，图片按原始比例自适应铺满 */
    public static final class ZoomImageView extends ImageView {
        private final Matrix m = new Matrix();
        private float base = 1f, scale = 1f, dx = 0, dy = 0;
        private final ScaleGestureDetector sg;
        private final GestureDetector gd;
        public ZoomImageView(Context c) {
            super(c);
            setScaleType(ScaleType.MATRIX);
            sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    scale = Math.max(base * 0.8f, Math.min(base * 6f, scale * d.getScaleFactor()));
                    apply(); return true;
                }
            });
            gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDoubleTap(MotionEvent e) {
                    scale = scale > base * 1.2f ? base : base * 2.5f;
                    if (scale == base) { dx = 0; dy = 0; }
                    apply(); return true;
                }
                @Override public boolean onScroll(MotionEvent a, MotionEvent b, float x, float y) {
                    dx -= x; dy -= y; apply(); return true;
                }
            });
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); fit(); }
        @Override public void setImageBitmap(Bitmap bm) { super.setImageBitmap(bm); fit(); }
        private void fit() {
            if (getDrawable() == null || getWidth() == 0) return;
            int iw = getDrawable().getIntrinsicWidth(), ih = getDrawable().getIntrinsicHeight();
            if (iw <= 0 || ih <= 0) return;
            base = Math.min(getWidth() / (float) iw, getHeight() / (float) ih);
            scale = base; dx = 0; dy = 0; apply();
        }
        private void apply() {
            if (getDrawable() == null) return;
            int iw = getDrawable().getIntrinsicWidth(), ih = getDrawable().getIntrinsicHeight();
            m.reset();
            m.setScale(scale, scale);
            m.postTranslate((getWidth() - iw * scale) / 2f + dx, (getHeight() - ih * scale) / 2f + dy);
            setImageMatrix(m); invalidate();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            sg.onTouchEvent(e);
            if (!sg.isInProgress()) gd.onTouchEvent(e);
            return true;
        }
    }
}
