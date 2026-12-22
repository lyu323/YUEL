package com.yuel.app.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.data.YuelStorage;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** YUEL 2.9.1 文件页：只索引本 App 私有目录里的文件（局域网接收 / App 内图片），
 *  分类筛选 / 分组卡 / 文件明细 / 发送到会话 / App 占用空间，全部来自真实数据。 */
public final class FilesActivity extends AppCompatActivity implements YuelBus.Listener {
    private static final String[] KINDS = {"全部", "图片", "视频", "文档", "音频", "压缩包", "其他"};
    private static final int[] COLORS = {0xFF3F8CFF, 0xFF3F8CFF, 0xFF7A6BFF, 0xFFFF6A5E, 0xFF9B6BFF, 0xFFFFA72B, 0xFF8A909C};
    private static final String[] SYMBOLS = {"", "▧", "▶", "▤", "♪", "⊞", "+"};
    private LinearLayout listBox, storageBox;
    private int filter = 0;
    private String query = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this); sv.setBackgroundColor(UiKit.bg());
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        sv.addView(root, new ScrollView.LayoutParams(-1, -2));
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
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { if ("file".equals(reason)) render(); }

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
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("搜索 App 文件").setView(e)
            .setPositiveButton("搜索", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    query = e.getText().toString().trim(); render();
                }
            }).setNeutralButton("清除", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) { query = ""; render(); }
            }).setNegativeButton("取消", null).show();
    }
    private List<YuelStorage.Item> load() { return YuelStorage.userFiles(this); }
    private static String size(long n) { return YuelStorage.fmt(n); }

    private void render() {
        YecStabilityGuard.guardUi(listBox, new Runnable() {
            @Override public void run() { draw(); }
        });
    }
    private void draw() {
        listBox.removeAllViews(); storageBox.removeAllViews();
        final List<YuelStorage.Item> all = load();
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        if (!query.isEmpty()) {
            List<YuelStorage.Item> hit = new ArrayList<>();
            for (YuelStorage.Item it : all)
                if (it.name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) hit.add(it);
            LinearLayout c = card();
            c.addView(UiKit.text(this, "搜索「" + query + "」· " + hit.size() + " 个结果", 14, UiKit.text(), true));
            for (final YuelStorage.Item it : hit) c.addView(fileRow(it, f));
            if (hit.isEmpty()) c.addView(UiKit.text(this, "无匹配文件", 12, UiKit.sub(), false));
            listBox.addView(c);
        } else {
            for (int k = 0; k <= 5; k++) {
                if (filter != 0 && filter - 1 != k) continue;
                final int kind = k;
                final List<YuelStorage.Item> group = new ArrayList<>();
                for (YuelStorage.Item it : all) if (it.kind == k) group.add(it);
                if (group.isEmpty()) continue;
                LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setBackground(round(UiKit.surface(), 16));
                r.setPadding(dd(16), dd(14), dd(16), dd(14));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.bottomMargin = dd(12); r.setLayoutParams(rp);
                r.addView(groupThumb(group, k));
                LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
                mp.leftMargin = dd(14); mid.setLayoutParams(mp);
                String label = YuelStorage.kindName(k);
                mid.addView(UiKit.text(this, label, 17, UiKit.text(), true));
                long sum = 0; for (YuelStorage.Item it : group) sum += it.size;
                mid.addView(UiKit.text(this, group.size() + " 个 · " + size(sum) + " · "
                        + f.format(new Date(group.get(0).ts)) + " · " + group.get(0).group, 12, UiKit.sub(), false));
                r.addView(mid);
                r.addView(UiKit.text(this, "⋮", 20, UiKit.sub(), false));
                r.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showGroup(YuelStorage.kindName(kind), group, f); }
                });
                listBox.addView(r);
            }
            if (all.isEmpty()) {
                LinearLayout c = card();
                c.addView(UiKit.text(this, "暂无 App 文件", 14, UiKit.text(), true));
                c.addView(UiKit.text(this, "通过「文件传输」接收或在聊天里选图发送后会自动归类", 12, UiKit.sub(), false));
                listBox.addView(c);
            }
        }
        // App 占用空间（真实遍历私有目录，相对 5GB 软配额可视化）
        long used = YuelStorage.appBytes(this);
        float ratio = YuelStorage.quotaRatio(used);
        LinearLayout bar = new LinearLayout(this); bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dd(16), dd(10), dd(16), dd(20));
        bar.addView(UiKit.text(this, "YUEL 占用 " + size(used) + " / " + size(YuelStorage.SOFT_QUOTA), 12, UiKit.sub(), false));
        LinearLayout track = new LinearLayout(this); track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(round(UiKit.surface2(), 999));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dd(80), dd(6));
        tp.leftMargin = dd(10); track.setLayoutParams(tp);
        View fill = new View(this); fill.setBackground(round(UiKit.brand(), 999));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.02f, ratio)));
        track.addView(new View(this), new LinearLayout.LayoutParams(0, -1, Math.max(0f, 1f - ratio)));
        bar.addView(track); storageBox.addView(bar);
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
    /** 文件行：左侧真实缩略图（图片/视频首帧），右侧真实文件名/大小/时间，点击直接看大图或播放 */
    private LinearLayout fileRow(final YuelStorage.Item it, final SimpleDateFormat f) {
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dd(6), 0, dd(6));
        ImageView thumb = new ImageView(this); thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumb.setBackground(round(UiKit.surface2(), 8));
        Bitmap bm = YuelPreview.thumb(this, it, 200);
        if (bm != null) thumb.setImageBitmap(bm);
        else {
            thumb.setImageResource(android.R.drawable.ic_menu_gallery);
            thumb.setColorFilter(COLORS[Math.min(COLORS.length - 1, it.kind + 1)]);
        }
        thumb.setLayoutParams(new LinearLayout.LayoutParams(dd(44), dd(44)));
        row.addView(thumb);
        LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
        mp.leftMargin = dd(10); mid.setLayoutParams(mp);
        mid.addView(UiKit.text(this, it.name, 13, UiKit.text(), true));
        mid.addView(UiKit.text(this, size(it.size) + "  ·  " + f.format(new Date(it.ts))
                + "  ·  " + it.group, 11, UiKit.sub(), false));
        row.addView(mid);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { YuelPreview.show(FilesActivity.this, it); }
        });
        return row;
    }
    /** 分组卡头像：优先用本组前 3 张真实图片/视频缩略图，没有则退回分类色块 */
    private LinearLayout groupThumb(List<YuelStorage.Item> group, int kind) {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(round(COLORS[kind + 1], 12));
        box.setLayoutParams(new LinearLayout.LayoutParams(dd(54), dd(54)));
        int n = 0;
        for (YuelStorage.Item it : group) {
            if (n >= 3) break;
            Bitmap bm = YuelPreview.thumb(this, it, 160);
            if (bm == null) continue;
            ImageView im = new ImageView(this); im.setImageBitmap(bm);
            im.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable g = round(0xFFFFFFFF, 6);
            im.setBackground(g);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dd(28), dd(44));
            p.leftMargin = dd(4); p.rightMargin = dd(4); p.topMargin = dd(4); p.bottomMargin = dd(4);
            im.setLayoutParams(p); box.addView(im); n++;
        }
        if (n == 0) {
            TextView badge = UiKit.text(this, SYMBOLS[kind + 1], 22, 0xFFFFFFFF, true);
            badge.setGravity(Gravity.CENTER); box.addView(badge,
                    new LinearLayout.LayoutParams(-1, -1));
        }
        return box;
    }
    private void showGroup(String label, final List<YuelStorage.Item> group, SimpleDateFormat f) {
        LinearLayout c = card();
        c.addView(UiKit.text(this, label + " · " + group.size() + " 个 App 文件", 14, UiKit.text(), true));
        for (final YuelStorage.Item it : group) c.addView(fileRow(it, f));
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(label).setView(wrapScroll(c))
            .setPositiveButton("关闭", null).show();
    }
    private ScrollView wrapScroll(LinearLayout c) {
        ScrollView s = new ScrollView(this);
        s.addView(c, new ScrollView.LayoutParams(-1, -2)); return s;
    }
    private void fileActions(final YuelStorage.Item it) {
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(it.name)
            .setMessage("大小 " + size(it.size) + " · " + it.group + "\n" + it.path)
            .setItems(new String[]{"查看 / 放大预览", "发送到会话（真实文件）", "加入收藏"},
                new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    final YuelRepo r = YuelRepo.get(FilesActivity.this);
                    if (w == 0) { YuelPreview.show(FilesActivity.this, it); return; }
                    if (w == 1) {
                        final List<YuelModels.Conv> cs = r.db().convs(0);
                        String[] names = new String[cs.size()];
                        for (int i = 0; i < cs.size(); i++) names[i] = cs.get(i).name;
                        new androidx.appcompat.app.AlertDialog.Builder(FilesActivity.this).setTitle("选择会话")
                            .setItems(names, new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d2, int x) {
                                    boolean ok = r.sendMedia(cs.get(x).id, new java.io.File(it.path),
                                            it.kind == YuelStorage.IMG ? 1 : 3, it.name);
                                    toast(ok ? "真实文件已发送（TCP + YEC 索引）" : "发送失败");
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
