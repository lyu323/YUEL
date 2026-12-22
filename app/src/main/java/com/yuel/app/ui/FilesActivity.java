package com.yuel.app.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** YUEL 2.7.0 真实文件系统（对应图3）：本地接收目录 + MediaStore 媒体索引 →
 *  分类筛选 / 分组卡 / 文件明细 / 发送到会话 / 本地存储用量，全部来自真实数据。 */
public final class FilesActivity extends AppCompatActivity implements YuelBus.Listener {
    private static final String[] KINDS = {"全部", "图片", "视频", "文档", "音频", "其他"};
    private static final int[] COLORS = {0, 0xFF3F8CFF, 0xFF7A6BFF, 0xFFFF6A5E, 0xFF9B6BFF, 0xFFFFA72B};
    private static final String[] SYMBOLS = {"", "▧", "▶", "▤", "♪", "+"};
    private static final class FItem {
        String name, path, src; long size, ts; int kind;
    }
    private LinearLayout listBox, storageBox;
    private int filter = 0;
    private String query = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(UiKit.bg());
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root, new ScrollView.LayoutParams(-1, -2));
        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(UiKit.surface()); top.setPadding(dd(16), dd(12), dd(16), dd(12));
        ImageView back = new ImageView(this); back.setImageResource(R.drawable.ic_back);
        back.setLayoutParams(new LinearLayout.LayoutParams(dd(24), dd(24)));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        top.addView(back);
        TextView title = UiKit.text(this, "文件", 18, UiKit.text(), true);
        title.setGravity(Gravity.CENTER); title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(title);
        ImageView search = new ImageView(this); search.setImageResource(R.drawable.ic_search);
        search.setLayoutParams(new LinearLayout.LayoutParams(dd(22), dd(22)));
        search.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { searchDialog(); } });
        top.addView(search);
        ImageView more = new ImageView(this); more.setImageResource(R.drawable.ic_more);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dd(22), dd(22));
        mp.leftMargin = dd(14); more.setLayoutParams(mp);
        more.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { render(); } });
        top.addView(more);
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));
        View line = new View(this); line.setBackgroundColor(UiKit.line());
        root.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, dd(1))));
        // 分类 chips
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout chips = new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(dd(14), dd(14), dd(14), dd(6));
        hs.addView(chips); root.addView(hs, new LinearLayout.LayoutParams(-1, -2));
        buildChips(chips);
        TextView cap = UiKit.text(this, "最近使用 · 按时间 ↓", 13, UiKit.sub(), false);
        LinearLayout.LayoutParams cpp = new LinearLayout.LayoutParams(-2, -2);
        cpp.leftMargin = dd(16); cpp.topMargin = dd(10); cpp.bottomMargin = dd(10); cap.setLayoutParams(cpp);
        root.addView(cap);
        listBox = new LinearLayout(this); listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dd(14), 0, dd(14), dd(16)); root.addView(listBox);
        storageBox = new LinearLayout(this); storageBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(storageBox);
        setContentView(sv);
        askMediaPermission();
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { if ("file".equals(reason)) render(); }

    private void askMediaPermission() {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        java.util.List<String> need = new ArrayList<>();
        for (String p : new String[]{Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO})
            if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) need.add(p);
        if (!need.isEmpty()) ActivityCompat.requestPermissions(this, need.toArray(new String[0]), 94);
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == 94) render();
    }
    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable round(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dd(r)); return d;
    }
    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = round(UiKit.surface(), 16);
        d.setStroke(Math.max(1, dd(1)), UiKit.line()); l.setBackground(d);
        l.setPadding(dd(16), dd(14), dd(16), dd(14));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dd(12); l.setLayoutParams(p); return l;
    }
    private void buildChips(LinearLayout chips) {
        chips.removeAllViews();
        for (int i = 0; i < KINDS.length; i++) {
            final int idx = i;
            TextView t = UiKit.text(this, KINDS[i], 13, i == filter ? 0xFFFFFFFF : UiKit.text(), i == filter);
            t.setBackground(round(i == filter ? UiKit.brand() : UiKit.surface2(), 12));
            t.setGravity(Gravity.CENTER); t.setPadding(dd(16), dd(9), dd(16), dd(9));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.rightMargin = dd(8); t.setLayoutParams(p);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { filter = idx; render(); }
            });
            chips.addView(t);
        }
    }
    private void searchDialog() {
        final EditText e = new EditText(this); e.setHint("文件名关键字");
        e.setTextColor(UiKit.text()); e.setPadding(dd(20), dd(10), dd(20), 0);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("搜索本地文件").setView(e)
            .setPositiveButton("搜索", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    query = e.getText().toString().trim(); render();
                }
            }).setNeutralButton("清除", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) { query = ""; render(); }
            }).setNegativeButton("取消", null).show();
    }

    /** 真实数据源：TCP 接收目录 + MediaStore 图片/视频/音频索引 */
    private List<FItem> load() {
        List<FItem> out = new ArrayList<>();
        try {
            File dir = new File(getFilesDir(), "yuel_files");
            File[] fs = dir.listFiles();
            if (fs != null) for (File f : fs) {
                if (!f.isFile()) continue;
                FItem it = new FItem(); it.name = f.getName(); it.path = f.getAbsolutePath();
                it.size = f.length(); it.ts = f.lastModified(); it.src = "局域网接收";
                it.kind = kindOf(f.getName()); out.add(it);
            }
        } catch (Throwable ignored) {}
        media(out, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, 0, "本机相册");
        media(out, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, 1, "本机视频");
        media(out, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, 3, "本机音频");
        Collections.sort(out, new Comparator<FItem>() {
            @Override public int compare(FItem a, FItem b2) { return Long.compare(b2.ts, a.ts); }
        });
        return out;
    }
    private void media(List<FItem> out, android.net.Uri uri, int kind, String src) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri,
                    new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED,
                            MediaStore.MediaColumns.DATA},
                    null, null, MediaStore.MediaColumns.DATE_MODIFIED + " DESC LIMIT 80");
            if (c == null) return;
            while (c.moveToNext()) {
                FItem it = new FItem();
                it.name = c.getString(1) == null ? "未命名" : c.getString(1);
                it.size = c.getLong(2); it.ts = c.getLong(3) * 1000L;
                it.path = c.getString(4) == null ? "" : c.getString(4);
                it.kind = kindOf(it.name); it.src = src;
                out.add(it);
            }
        } catch (Throwable ignored) {
        } finally { if (c != null) try { c.close(); } catch (Throwable ignored) {} }
    }
    private static int kindOf(String n) {
        String s = n.toLowerCase(Locale.ROOT);
        if (s.matches(".*\\.(jpg|jpeg|png|gif|webp|bmp|heic)")) return 0;
        if (s.matches(".*\\.(mp4|avi|mkv|mov|3gp|webm)")) return 1;
        if (s.matches(".*\\.(mp3|wav|m4a|aac|flac|ogg)")) return 3;
        if (s.matches(".*\\.(zip|rar|7z|tar|gz)")) return 5;
        if (s.matches(".*\\.(pdf|doc|docx|txt|xls|xlsx|ppt|pptx|md|json|xml|csv)")) return 2;
        return 5;
    }
    private static String size(long n) {
        if (n >= 1024L * 1024 * 1024) return String.format(Locale.CHINA, "%.1f GB", n / (1024f * 1024 * 1024));
        if (n >= 1024L * 1024) return String.format(Locale.CHINA, "%.1f MB", n / (1024f * 1024));
        return String.format(Locale.CHINA, "%.1f KB", n / 1024f);
    }

    private void render() {
        YecStabilityGuard.guardUi(listBox, new Runnable() {
            @Override public void run() { draw(); }
        });
    }
    private void draw() {
        listBox.removeAllViews(); storageBox.removeAllViews();
        final List<FItem> all = load();
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        if (!query.isEmpty()) {
            List<FItem> hit = new ArrayList<>();
            for (FItem it : all) if (it.name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) hit.add(it);
            LinearLayout c = card();
            c.addView(UiKit.text(this, "搜索「" + query + "」· " + hit.size() + " 个结果", 14, UiKit.text(), true));
            for (final FItem it : hit) c.addView(fileRow(it, f));
            if (hit.isEmpty()) c.addView(UiKit.text(this, "无匹配文件", 12, UiKit.sub(), false));
            listBox.addView(c);
        } else {
            for (int k = 0; k <= 5; k++) {
                if (filter != 0 && filter - 1 != k) continue;
                final int kind = k;
                final List<FItem> group = new ArrayList<>();
                for (FItem it : all) if (it.kind == k) group.add(it);
                if (group.isEmpty()) continue;
                LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setBackground(round(UiKit.surface(), 16));
                r.setPadding(dd(16), dd(14), dd(16), dd(14));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.bottomMargin = dd(12); r.setLayoutParams(rp);
                TextView badge = UiKit.text(this, SYMBOLS[labelSlot(k)], 22, 0xFFFFFFFF, true);
                badge.setGravity(Gravity.CENTER); badge.setBackground(round(COLORS[labelSlot(k)], 12));
                badge.setLayoutParams(new LinearLayout.LayoutParams(dd(54), dd(54))); r.addView(badge);
                LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
                mp.leftMargin = dd(14); mid.setLayoutParams(mp);
                String label = kind == 0 ? "图片" : kind == 1 ? "视频" : kind == 2 ? "文档"
                        : kind == 3 ? "音频" : "压缩包 / 其他";
                mid.addView(UiKit.text(this, label, 17, UiKit.text(), true));
                long sum = 0; for (FItem it : group) sum += it.size;
                mid.addView(UiKit.text(this, group.size() + " 个 · " + size(sum) + " · "
                        + f.format(new Date(group.get(0).ts)) + " · " + group.get(0).src, 12, UiKit.sub(), false));
                r.addView(mid);
                TextView dots = UiKit.text(this, "⋮", 20, UiKit.sub(), false); r.addView(dots);
                r.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showGroup(labelOf(kind), group, f); }
                });
                listBox.addView(r);
            }
            if (all.isEmpty()) {
                LinearLayout c = card();
                c.addView(UiKit.text(this, "暂无本地文件", 14, UiKit.text(), true));
                c.addView(UiKit.text(this, "通过「文件传输」接收或本机媒体文件出现后会自动归类", 12, UiKit.sub(), false));
                listBox.addView(c);
            }
        }
        // 本地存储（真实 StatFs）
        try {
            android.os.StatFs st = new android.os.StatFs(getFilesDir().getAbsolutePath());
            long total = st.getTotalBytes(), avail = st.getAvailableBytes(), used = total - avail;
            float ratio = total <= 0 ? 0 : Math.min(1f, used / (float) total);
            LinearLayout bar = new LinearLayout(this); bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(dd(16), dd(10), dd(16), dd(20));
            bar.addView(UiKit.text(this, "本地存储 " + size(used) + " / " + size(total), 12, UiKit.sub(), false));
            LinearLayout track = new LinearLayout(this); track.setOrientation(LinearLayout.HORIZONTAL);
            track.setBackground(round(UiKit.surface2(), 999));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dd(80), dd(6));
            tp.leftMargin = dd(10); track.setLayoutParams(tp);
            View fill = new View(this); fill.setBackground(round(UiKit.brand(), 999));
            track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.02f, ratio)));
            track.addView(new View(this), new LinearLayout.LayoutParams(0, -1, Math.max(0f, 1f - ratio)));
            bar.addView(track);
            storageBox.addView(bar);
        } catch (Throwable ignored) {}
        // 传输入口
        TextView send = UiKit.text(this, "选择文件并发送到局域网对端（TCP）", 14, UiKit.brand(), true);
        send.setGravity(Gravity.CENTER); send.setBackground(round(0xFFEAF2FF, 14));
        send.setPadding(dd(14), dd(12), dd(14), dd(12));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.leftMargin = dd(14); sp.rightMargin = dd(14); sp.bottomMargin = dd(20); send.setLayoutParams(sp);
        send.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(FilesActivity.this, TransferActivity.class)); }
        });
        storageBox.addView(send);
    }
    private static int labelSlot(int k) { return Math.min(5, k + 1); }
    private static String labelOf(int k) {
        return k == 0 ? "图片" : k == 1 ? "视频" : k == 2 ? "文档" : k == 3 ? "音频" : "压缩包 / 其他";
    }
    private TextView fileRow(final FItem it, final SimpleDateFormat f) {
        TextView t = UiKit.text(this, it.name + "  ·  " + size(it.size) + "  ·  "
                + f.format(new Date(it.ts)), 12, UiKit.text(), false);
        t.setPadding(0, dd(8), 0, dd(8));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { fileActions(it); }
        });
        return t;
    }
    private void showGroup(String label, final List<FItem> group, SimpleDateFormat f) {
        LinearLayout c = card();
        c.addView(UiKit.text(this, label + " · " + group.size() + " 个真实文件", 14, UiKit.text(), true));
        for (final FItem it : group) c.addView(fileRow(it, f));
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(label).setView(wrapScroll(c))
            .setPositiveButton("关闭", null).show();
    }
    private ScrollView wrapScroll(LinearLayout c) {
        ScrollView s = new ScrollView(this);
        s.addView(c, new ScrollView.LayoutParams(-1, -2)); return s;
    }
    private void fileActions(final FItem it) {
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(it.name)
            .setMessage("大小 " + size(it.size) + " · " + it.src + "\n" + it.path)
            .setItems(new String[]{"发送到会话", "加入收藏"}, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    final YuelRepo r = YuelRepo.get(FilesActivity.this);
                    if (w == 0) {
                        final List<YuelModels.Conv> cs = r.db().convs(0);
                        String[] names = new String[cs.size()];
                        for (int i = 0; i < cs.size(); i++) names[i] = cs.get(i).name;
                        new androidx.appcompat.app.AlertDialog.Builder(FilesActivity.this).setTitle("选择会话")
                            .setItems(names, new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d2, int x) {
                                    r.send(cs.get(x).id, "📎 " + it.name + " | " + it.path, 3);
                                    toast("文件消息已通过 YEC 加密发送");
                                }
                            }).show();
                    } else { r.addFavorite("file", it.path, it.name, it.path); toast("已加入收藏"); }
                }
            }).show();
    }
    private void toast(String s) {
        try { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); }
        catch (Throwable ignored) {}
    }
}
