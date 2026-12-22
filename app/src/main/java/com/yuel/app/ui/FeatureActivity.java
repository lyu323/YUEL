package com.yuel.app.ui;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelDb;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.data.YuelStorage;
import com.yuel.app.net.YuelTransport;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** YUEL 2.9.1 全功能页：所有抽屉/菜单入口都落真实数据或真实系统能力。 */
public final class FeatureActivity extends Activity implements YuelBus.Listener {
    public static final String KEY = "feature";
    private String feature;
    private LinearLayout box;
    private int albumTab = 0, favTab = 0, emojiTab = 0;
    private String albumBucket = "", emojiQuery = "", dressQuery = "";
    private int dressCat = 0;
    private LinearLayout dressBody;
    private final TextView[] dressChipViews = new TextView[5];
    private LinearLayout emojiBody;
    private EditText emojiSearchInput;
    private final TextView[] emojiChipViews = new TextView[EMOJI_CATS.length];

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        feature = getIntent().getStringExtra(KEY);
        if (feature == null) feature = "settings";
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        // 顶栏：返回 + 居中标题 + 搜索/更多（与参考图一致）
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(UiKit.surface());
        top.setPadding(dd(16), dd(10), dd(16), dd(10));
        ImageView back = new ImageView(this); back.setImageResource(R.drawable.ic_back);
        back.setLayoutParams(new LinearLayout.LayoutParams(dd(24), dd(24)));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        top.addView(back);
        boolean emojiPage = "emoji".equals(feature), dressPage = "dress".equals(feature);
        TextView head = UiKit.text(this, title(), emojiPage ? 24 : dressPage ? 20 : 18, UiKit.text(), true);
        head.setGravity(emojiPage ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (emojiPage) hp.leftMargin = dd(12);
        head.setLayoutParams(hp);
        top.addView(head);
        if (emojiPage) {
            TextView manage = UiKit.text(this, "管理", 16, UiKit.text(), false);
            manage.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { emojiManage(); }
            });
            top.addView(manage);
        } else {
            ImageView action = new ImageView(this);
            action.setImageResource(dressPage ? R.drawable.ic_search : R.drawable.ic_more);
            action.setLayoutParams(new LinearLayout.LayoutParams(dd(22), dd(22)));
            action.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if ("dress".equals(feature)) dressSearch(); else render();
                }
            });
            top.addView(action);
        }
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));
        View line = new View(this); line.setBackgroundColor(UiKit.line());
        root.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, dd(1))));
        ScrollView sv = new ScrollView(this); sv.setFillViewport(true);
        box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dd(14), dd(12), dd(14), dd(26));
        sv.addView(box); root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { render(); }

    private String title() {
        switch (feature) {
            case "album": return "相册";
            case "favorites": return "收藏";
            case "cards": return "卡包";
            case "emoji": return "表情";
            case "member": return "会员中心";
            case "dress": return "个性装扮";
            case "search": return "搜索";
            case "status": return "在线状态";
            case "city": return "城市";
            case "accounts": return "切换账号";
            case "qqshow": return "创建 QQ 秀";
            case "feed": return "朋友圈 / 动态流";
            case "diagnostics": return "链路诊断";
            case "scans": return "扫码记录";
            case "settings": return "设置";
            default: return feature;
        }
    }

    private void render() {
        YecStabilityGuard.guardUi(box, new Runnable() {
            @Override public void run() { drawFeature(); }
        });
    }
    private void drawFeature() {
        box.removeAllViews();
        switch (feature) {
            case "album": album(); break;
            case "favorites": favorites(); break;
            case "cards": cards(); break;
            case "emoji": emoji(); break;
            case "member": member(); break;
            case "dress": dress(); break;
            case "search": search(); break;
            case "status": status(); break;
            case "city": city(); break;
            case "accounts": accounts(); break;
            case "qqshow": qqshow(); break;
            case "feed": feed(); break;
            case "diagnostics": diagnostics(); break;
            case "scans": scans(); break;
            case "settings": startActivity(new Intent(this, SettingsActivity.class)); finish(); break;
            default: unknownFeature(); break;
        }
    }

    /** 3.14.0 未知功能不再显示一行死文本，给出真实说明与可用入口 */
    private void unknownFeature() {
        box.addView(UiKit.text(this, "「" + title() + "」暂无对应页面", 15, UiKit.text(), true));
        box.addView(UiKit.text(this, "功能标识：" + feature
                + "\n当前版本未注册该页面，可从下方入口继续。", 13, UiKit.sub(), false));
        TextView b = btn("打开链路诊断", UiKit.brand(), new View.OnClickListener() {
            @Override public void onClick(View v) { open(FeatureActivity.this, "diagnostics"); finish(); }
        });
        box.addView(b);
    }

    private void card(Consumer<LinearLayout> f) {
        LinearLayout c = UiKit.card(this); f.accept(c); box.addView(c);
    }
    private interface Consumer<T> { void accept(T t); }

    private TextView btn(String s, int color, View.OnClickListener l) {
        TextView t = UiKit.button(this, s, color); t.setOnClickListener(l); return t;
    }
    private void row(String s, View.OnClickListener l) {
        LinearLayout r = UiKit.iconRowIcon(this, YuelIcons.of(s) == 0 ? 0 : YuelIcons.of(s), s, 34, l);
        if (YuelIcons.of(s) == 0) {
            // 无裁剪图标时用文字标签，版式保持一致
            r.removeViewAt(0);
            TextView t = UiKit.text(this, "●", 16, UiKit.brand(), true);
            r.addView(t, 0, new LinearLayout.LayoutParams(UiKit.dp(this, 34), UiKit.dp(this, 34)));
        }
        box.addView(r);
    }

    // ---------- 相册：App 私有目录真实图片 / 视频 / 分组（2.8.0 只展示 YUEL 自己的文件） ----------
    private void album() {
        box.addView(segTabs(new String[]{"全部", "图片", "视频"}, albumTab,
                new Consumer<Integer>() { @Override public void accept(Integer i) {
                    albumTab = i; render();
                }}));
        final List<YuelStorage.Item> all = YuelStorage.userFiles(this);
        final List<String> imgPaths = new ArrayList<>();
        final List<String> imgNames = new ArrayList<>();
        final List<String> vNames = new ArrayList<>();
        final List<String> vSub = new ArrayList<>();
        final List<String> vPaths = new ArrayList<>();
        for (YuelStorage.Item it : all) {
            if (!albumBucket.isEmpty() && !albumBucket.equals(it.group)) continue;
            if (it.kind == YuelStorage.IMG) { imgPaths.add(it.path); imgNames.add(it.name); }
            else if (it.kind == YuelStorage.VID) {
                vPaths.add(it.path); vNames.add(it.name); vSub.add(YuelStorage.fmt(it.size));
            }
        }
        boolean showImg = albumTab != 2, showVid = albumTab != 1;
        TextView cap = UiKit.text(this, (albumBucket.isEmpty() ? "App 相册" : albumBucket) + " · 按时间 ↓",
                13, UiKit.sub(), false);
        LinearLayout.LayoutParams capp = new LinearLayout.LayoutParams(-2, -2);
        capp.bottomMargin = dd(10); cap.setLayoutParams(capp); box.addView(cap);
        LinearLayout grid = new LinearLayout(this); grid.setOrientation(LinearLayout.VERTICAL);
        int ni = showImg ? Math.min(imgPaths.size(), 12) : 0;
        int nv = showVid ? Math.min(vNames.size(), 3) : 0;
        int total = ni + nv;
        LinearLayout line = null;
        for (int i = 0; i < total; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            final boolean img = i < ni;
            final int ix = img ? i : i - ni;
            android.widget.FrameLayout cell = new android.widget.FrameLayout(this);
            GradientDrawable bgd = rounded(UiKit.surface2(), 12);
            cell.setBackground(bgd);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, dd(104), 1f);
            cp.setMargins(dd(3), dd(3), dd(3), dd(3)); cell.setLayoutParams(cp);
            if (img) {
                final String path = imgPaths.get(ix);
                ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Bitmap bm = YecStabilityGuard.guardBitmap(path, dd(320));
                if (bm != null) iv.setImageBitmap(bm);
                else iv.setImageResource(R.drawable.ic_qrcode);
                cell.addView(iv, new android.widget.FrameLayout.LayoutParams(-1, -1));
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { YuelPreview.show(FeatureActivity.this, path, imgNames.get(ix)); }
                });
            } else {
                ImageView vthumb = new ImageView(this);
                vthumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Bitmap vbm = YuelPreview.videoThumb(this, vPaths.get(ix), 320);
                if (vbm != null) vthumb.setImageBitmap(vbm);
                cell.addView(vthumb, new android.widget.FrameLayout.LayoutParams(-1, -1));
                TextView play = UiKit.text(this, "▶", 26, 0xFFFFFFFF, true);
                play.setGravity(Gravity.CENTER);
                GradientDrawable pbg = rounded(0x66000000, 999); play.setBackground(pbg);
                cell.addView(play, new android.widget.FrameLayout.LayoutParams(-1, -1));
                TextView dur = UiKit.text(this, vSub.get(ix), 11, 0xFFFFFFFF, true);
                GradientDrawable dg = rounded(0x99000000, 8);
                dur.setBackground(dg); dur.setPadding(dd(6), dd(3), dd(6), dd(3));
                android.widget.FrameLayout.LayoutParams dp2 = new android.widget.FrameLayout.LayoutParams(-2, -2);
                dp2.gravity = Gravity.END | Gravity.BOTTOM; dp2.rightMargin = dd(6); dp2.bottomMargin = dd(6);
                cell.addView(dur, dp2);
                final String vn = vNames.get(ix), vp = vPaths.get(ix);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { YuelPreview.show(FeatureActivity.this, vp, vn); }
                });
            }
            line.addView(cell);
        }
        box.addView(grid);
        if (total == 0) box.addView(UiKit.text(this, "YUEL 暂无图片，聊天里选图发送或接收文件后即可看到", 12, UiKit.sub(), false));
        box.addView(UiKit.gap(this, 8));

        // 相册分组：App 私有目录真实计数（不读 MediaStore）
        LinearLayout albumCard = surfaceCard();
        albumCard.addView(UiKit.text(this, "相册", 15, UiKit.text(), true));
        java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        for (String g : YuelStorage.groups(all)) counts.put(g, YuelStorage.byGroup(all, g).size());
        if (counts.isEmpty()) albumCard.addView(UiKit.text(this, "暂无 App 相册分组", 12, UiKit.sub(), false));
        int shown = 0;
        for (java.util.Map.Entry<String, Integer> e : counts.entrySet()) {
            if (shown++ >= 4) break;
            final String b2 = e.getKey();
            LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, dd(8), 0, dd(8));
            r.addView(colorBadge("▧", 0xFF5B9BFF, 40));
            LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
            mp.leftMargin = dd(12); mid.setLayoutParams(mp);
            mid.addView(UiKit.text(this, b2, 14, UiKit.text(), true));
            mid.addView(UiKit.text(this, e.getValue() + " 个 · App 私有文件", 11, UiKit.sub(), false));
            r.addView(mid);
            r.addView(UiKit.text(this, "›", 20, UiKit.sub(), false));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { albumBucket = b2; albumTab = 1; render(); }
            });
            albumCard.addView(r);
        }
        box.addView(albumCard);
        TextView manage = UiKit.text(this, "管理相册", 13, UiKit.sub(), false);
        manage.setGravity(Gravity.CENTER);
        manage.setPadding(0, dd(6), 0, dd(6));
        manage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                StringBuilder sb = new StringBuilder();
                for (java.util.Map.Entry<String, Integer> e : counts.entrySet())
                    sb.append(e.getKey()).append("  ").append(e.getValue()).append(" 个\n");
                new androidx.appcompat.app.AlertDialog.Builder(FeatureActivity.this)
                    .setTitle("YUEL 相册分组（App 私有目录）")
                    .setMessage(sb.length() == 0 ? "暂无分组" : sb.toString())
                    .setPositiveButton("显示全部", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            albumBucket = ""; albumTab = 0; render();
                        }
                    }).setNeutralButton("文件页", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            startActivity(new Intent(FeatureActivity.this, FilesActivity.class));
                        }
                    }).setNegativeButton("关闭", null).show();
            }
        });
        box.addView(manage);
    }
    private void imageActions(final String path) {
        final String name = path.substring(path.lastIndexOf('/') + 1);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(name)
            .setItems(new String[]{"查看大图 / 播放", "发送到会话（真实文件）", "加入收藏"},
                new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    YuelRepo r = YuelRepo.get(FeatureActivity.this);
                    if (w == 0) { YuelPreview.show(FeatureActivity.this, path, name); }
                    else if (w == 1) {
                        chooseConv(new Consumer<String>() {
                            @Override public void accept(String cid) {
                                boolean ok = r.sendMedia(cid, new java.io.File(path),
                                        YuelStorage.kindOf(name) == YuelStorage.IMG ? 1 : 3, name);
                                toast(ok ? "真实文件已发送" : "发送失败");
                            }
                        });
                    } else {
                        r.addFavorite("image", path, name, path);
                        toast("已加入收藏");
                    }
                }
            }).show();
    }
    private void chooseConv(final Consumer<String> pick) {
        final YuelRepo r = YuelRepo.get(this);
        final List<YuelModels.Conv> cs = r.db().convs(0);
        String[] names = new String[cs.size()];
        for (int i = 0; i < cs.size(); i++) names[i] = cs.get(i).name;
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("选择会话")
            .setItems(names, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) { pick.accept(cs.get(w).id); }
            }).show();
    }

    // ---------- 收藏：真实 favorites 表 + 分类筛选（对应图8） ----------
    private void favorites() {
        final YuelRepo r = YuelRepo.get(this);
        box.addView(segTabs(new String[]{"全部", "链接", "文件"}, favTab,
                new Consumer<Integer>() { @Override public void accept(Integer i) {
                    favTab = i; render();
                }}));
        final List<YuelModels.Favorite> fs = r.db().favorites();
        LinearLayout c = surfaceCard();
        java.text.SimpleDateFormat day = new java.text.SimpleDateFormat("M月d日", Locale.CHINA);
        long bytes = 0;
        int shown = 0;
        for (final YuelModels.Favorite f : fs) {
            String title = f.title == null || f.title.isEmpty() ? f.kind : f.title;
            String content = f.content == null ? "" : f.content;
            bytes += (title + content).getBytes().length;
            boolean link = "link".equals(f.kind) || content.startsWith("http");
            if (favTab == 1 && !link) continue;
            if (favTab == 2 && link) continue;
            String low = title.toLowerCase(Locale.ROOT);
            int color; String sym;
            if (link) { color = 0xFF4C9BFF; sym = "↗"; }
            else if (low.endsWith(".pdf")) { color = 0xFFFF6A5E; sym = "▤"; }
            else if (low.endsWith(".zip") || low.endsWith(".rar") || low.endsWith(".7z")) { color = 0xFFFFA72B; sym = "+"; }
            else if (low.endsWith(".xls") || low.endsWith(".xlsx")) { color = 0xFF20C88A; sym = "▦"; }
            else if (content.contains("录音") || low.contains("录音") || low.endsWith(".mp3")) { color = 0xFF9B6BFF; sym = "♪"; }
            else { color = 0xFF5B9BFF; sym = "★"; }
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dd(9), 0, dd(9));
            row.addView(colorBadge(sym, color, 46));
            LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
            mp.leftMargin = dd(14); mid.setLayoutParams(mp);
            mid.addView(UiKit.text(this, title, 15, UiKit.text(), true));
            mid.addView(UiKit.text(this, day.format(new Date(f.ts)), 12, UiKit.sub(), false));
            row.addView(mid);
            TextView more = UiKit.text(this, "⋮", 20, UiKit.sub(), false); row.addView(more);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { favoriteActions(f); }
            });
            c.addView(row);
            if (shown++ < fs.size() - 1) {
                View ln = new View(this); ln.setBackgroundColor(UiKit.line());
                c.addView(ln, new LinearLayout.LayoutParams(-1, Math.max(1, dd(1))));
            }
        }
        if (shown == 0) c.addView(UiKit.text(this, "暂无收藏，长按聊天消息或点击「新建收藏」", 12, UiKit.sub(), false));
        box.addView(c);
        TextView foot = UiKit.text(this, String.format(Locale.CHINA,
                "共 %d 项收藏 · 占用 %.1f KB（文本记录，SQLite 真实落库）", fs.size(), bytes / 1024f),
                12, UiKit.sub(), false);
        foot.setPadding(dd(4), dd(2), dd(4), dd(16)); box.addView(foot);
        TextView add = UiKit.text(this, "新建收藏", 15, UiKit.brand(), true);
        GradientDrawable ad = rounded(0xFFEAF2FF, 14); add.setBackground(ad);
        add.setGravity(Gravity.CENTER); add.setPadding(dd(14), dd(12), dd(14), dd(12));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-2, -2);
        ap.gravity = Gravity.CENTER_HORIZONTAL; add.setLayoutParams(ap);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { newFavorite(); }
        });
        box.addView(add);
    }
    private void favoriteActions(final YuelModels.Favorite f) {
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(f.title)
            .setMessage(f.content)
            .setItems(new String[]{"复制内容", "删除收藏"}, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    if (w == 0) {
                        try { ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                                .setText(f.content); toast("已复制"); } catch (Throwable ignored) {}
                    } else {
                        YuelRepo.get(FeatureActivity.this).deleteFavorite(f.id);
                        toast("已删除"); render();
                    }
                }
            }).show();
    }
    private void newFavorite() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dd(20), dd(8), dd(20), 0);
        final EditText t = new EditText(this); t.setHint("标题"); t.setTextColor(UiKit.text());
        final EditText c = new EditText(this); c.setHint("内容 / 链接"); c.setTextColor(UiKit.text());
        l.addView(t); l.addView(c);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("新建收藏（真实落库）").setView(l)
            .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    String title = t.getText().toString().trim(), content = c.getText().toString().trim();
                    if (title.isEmpty() && content.isEmpty()) { toast("请输入内容"); return; }
                    YuelRepo.get(FeatureActivity.this).addFavorite(
                            content.startsWith("http") ? "link" : "note", "",
                            title.isEmpty() ? "新建收藏" : title, content);
                    toast("已保存"); render();
                }
            }).setNegativeButton("取消", null).show();
    }

    // ---------- 卡包：真实 CRUD ----------
    private void cards() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "卡包 " + r.db().cards().size() + " 张", 14, UiKit.brand(), true));
            x.addView(btn("添加卡券", UiKit.brand(), new View.OnClickListener() {
                @Override public void onClick(View v) { addCardDialog(); }
            }));
        }});
        for (final YuelModels.Card k : r.db().cards()) {
            LinearLayout c = UiKit.card(this);
            c.addView(UiKit.text(this, k.title, 16, UiKit.text(), true));
            c.addView(UiKit.text(this, "卡号 " + k.no + " · " + (k.note == null ? "" : k.note), 12, UiKit.sub(), false));
            c.addView(btn("删除", UiKit.red(), new View.OnClickListener() {
                @Override public void onClick(View v) { r.deleteCard(k.id); toast("已删除"); }
            }));
            box.addView(c);
        }
    }
    private void addCardDialog() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 8), UiKit.dp(this, 20), 0);
        final EditText t = new EditText(this); t.setHint("卡券名称"); t.setTextColor(UiKit.text());
        final EditText n = new EditText(this); n.setHint("卡号"); n.setTextColor(UiKit.text());
        l.addView(t); l.addView(n);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("添加卡券（真实落库）").setView(l)
            .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    YuelRepo.get(FeatureActivity.this).addCard(t.getText().toString().trim(),
                            n.getText().toString().trim(), "本地卡包");
                    toast("已保存");
                }
            }).setNegativeButton("取消", null).show();
    }

    // ---------- 表情（对应图3）：搜索 / 分类 / 4 列格子 / 萌宠系列，真实最近使用与系列落库 ----------
    private static final String[] EMOJI_CATS = {"最近", "热门", "可爱", "搞怪", "动物", "爱心"};
    private static final String[][] EMOJI_POOL = {
        {},
        {"😀","😂","🥰","😎","😭","👍","🎉","⭐","🔥","💬","🌙","☀"},
        {"😊","🥰","😻","😽","🌸","🍓","🐰","🧸","💖","☺","🌷","🍭"},
        {"😜","🤪","😝","🤡","👻","💀","🙃","😏","🤭","😈","👽","🫠"},
        {"🐶","🐱","🐭","🐹","🦊","🐻","🐼","🐨","🐯","🦁","🐮","🐷"},
        {"❤","💕","💗","💓","💞","💝","💘","💟","❣","💌","😍","🥺"}
    };
    private void emoji() {
        final YuelRepo r = YuelRepo.get(this);
        // 搜索框
        LinearLayout search = new LinearLayout(this);
        search.setOrientation(LinearLayout.HORIZONTAL); search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(rounded(UiKit.surface(), 14));
        search.setPadding(dd(16), dd(6), dd(16), dd(6));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.bottomMargin = dd(14); search.setLayoutParams(sp);
        search.addView(UiKit.text(this, "⌕", 20, UiKit.sub(), false));
        final EditText q = new EditText(this); q.setHint("搜索表情");
        q.setHintTextColor(UiKit.sub()); q.setTextColor(UiKit.text()); q.setTextSize(15);
        q.setBackground(null); q.setSingleLine(true);
        q.setPadding(dd(10), dd(10), dd(4), dd(10));
        q.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence cs, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence cs, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                emojiQuery = e.toString().trim(); syncEmojiChips(); drawEmojiBody(YuelRepo.get(FeatureActivity.this));
            }
        });
        emojiSearchInput = q; search.addView(q); box.addView(search);
        // 分类 chips（横向可滚）
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(chips);
        LinearLayout.LayoutParams hsp = new LinearLayout.LayoutParams(-1, -2);
        hsp.bottomMargin = dd(14); hs.setLayoutParams(hsp);
        for (int i = 0; i < EMOJI_CATS.length; i++) {
            final int idx = i;
            TextView t = UiKit.text(this, EMOJI_CATS[i], 14,
                    i == emojiTab ? 0xFFFFFFFF : UiKit.text(), i == emojiTab);
            t.setBackground(i == emojiTab ? rounded(UiKit.brand(), 999) : outlinedChip());
            t.setGravity(Gravity.CENTER);
            t.setPadding(dd(18), dd(9), dd(18), dd(9));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dd(8); t.setLayoutParams(cp);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    emojiTab = idx; emojiQuery = "";
                    if (emojiSearchInput != null) emojiSearchInput.setText("");
                    syncEmojiChips(); drawEmojiBody(YuelRepo.get(FeatureActivity.this));
                }
            });
            emojiChipViews[i] = t; chips.addView(t);
        }
        box.addView(hs);
        emojiBody = new LinearLayout(this); emojiBody.setOrientation(LinearLayout.VERTICAL);
        box.addView(emojiBody);
        drawEmojiBody(r);
    }
    private void syncEmojiChips() {
        for (int i = 0; i < emojiChipViews.length; i++) {
            TextView t = emojiChipViews[i]; if (t == null) continue;
            boolean on = i == emojiTab;
            t.setTextColor(on ? 0xFFFFFFFF : UiKit.text());
            t.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            t.setBackground(on ? rounded(UiKit.brand(), 999) : outlinedChip());
        }
    }
    private void drawEmojiBody(final YuelRepo r) {
        YecStabilityGuard.guardUi(emojiBody, new Runnable() {
            @Override public void run() { fillEmojiBody(r); }
        });
    }
    private void fillEmojiBody(final YuelRepo r) {
        if (emojiBody == null) return;
        emojiBody.removeAllViews();
        // 表情源：搜索 > 最近 > 分类池
        final List<String> es = emojiSource(r);
        if (emojiQuery.isEmpty() && emojiTab == 0 && es.isEmpty())
            emojiBody.addView(UiKit.text(this, "暂无最近使用，点选任意表情后会出现在这里", 12, UiKit.sub(), false));
        LinearLayout grid = new LinearLayout(this); grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = null;
        for (int i = 0; i < es.size(); i++) {
            if (i % 4 == 0) {
                line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            final String e = es.get(i);
            TextView cell = UiKit.text(this, e, 34, UiKit.text(), false);
            GradientDrawable cd = rounded(UiKit.surface(), 14);
            cd.setStroke(Math.max(1, dd(1)), UiKit.line()); cell.setBackground(cd);
            cell.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dd(84), 1f);
            lp.setMargins(dd(4), dd(4), dd(4), dd(4)); cell.setLayoutParams(lp);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    pushRecent(r, e);
                    Intent i2 = new Intent(); i2.putExtra("emoji", e); setResult(RESULT_OK, i2);
                    toast("已选择 " + e); finish();
                }
            });
            line.addView(cell);
        }
        emojiBody.addView(grid);
        emojiBody.addView(UiKit.gap(this, 16));
        // 底部系列卡：真实最近使用进度 + 系列添加状态
        LinearLayout pack = surfaceCard();
        LinearLayout prow = new LinearLayout(this); prow.setOrientation(LinearLayout.HORIZONTAL);
        prow.setGravity(Gravity.CENTER_VERTICAL);
        TextView face = UiKit.text(this, "🐶", 30, UiKit.text(), false);
        face.setGravity(Gravity.CENTER); face.setBackground(rounded(0xFFFDEFCF, 999));
        face.setLayoutParams(new LinearLayout.LayoutParams(dd(64), dd(64))); prow.addView(face);
        LinearLayout pm = new LinearLayout(this); pm.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams pmp = new LinearLayout.LayoutParams(0, -2, 1f);
        pmp.leftMargin = dd(14); pm.setLayoutParams(pmp);
        pm.addView(UiKit.text(this, "YUEL 萌宠系列", 17, UiKit.text(), true));
        pm.addView(UiKit.text(this, "24个表情", 13, UiKit.sub(), false));
        float used = Math.min(1f, recentEmojis(r).size() / 24f);
        LinearLayout track = new LinearLayout(this); track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(rounded(UiKit.surface2(), 999));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, dd(6));
        tp.topMargin = dd(10); track.setLayoutParams(tp);
        View fill = new View(this); fill.setBackground(rounded(UiKit.brand(), 999));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, Math.max(0.02f, used)));
        track.addView(new View(this), new LinearLayout.LayoutParams(0, -1, Math.max(0f, 1f - used)));
        pm.addView(track);
        prow.addView(pm);
        boolean added = "1".equals(r.setting("emoji_pet", "0"));
        TextView btn = UiKit.text(this, added ? "已添加" : "添加", 15, 0xFFFFFFFF, true);
        btn.setBackground(rounded(UiKit.brand(), 999)); btn.setGravity(Gravity.CENTER);
        btn.setPadding(dd(22), dd(11), dd(22), dd(11));
        btn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean a = !"1".equals(r.setting("emoji_pet", "0"));
                r.setSetting("emoji_pet", a ? "1" : "0");
                toast(a ? "萌宠系列已加入我的表情" : "已移除萌宠系列"); render();
            }
        });
        prow.addView(btn); pack.addView(prow);
        emojiBody.addView(pack);
    }
    private GradientDrawable outlinedChip() {
        GradientDrawable d = rounded(UiKit.surface(), 999);
        d.setStroke(Math.max(1, dd(1)), UiKit.line()); return d;
    }
    private List<String> emojiSource(YuelRepo r) {
        List<String> out = new ArrayList<>();
        if (!emojiQuery.isEmpty()) {
            for (int k = 1; k < EMOJI_POOL.length; k++) for (String e : EMOJI_POOL[k])
                if (e.contains(emojiQuery) || emojiTag(e).contains(emojiQuery) || EMOJI_CATS[k].contains(emojiQuery))
                    if (!out.contains(e)) out.add(e);
            return out;
        }
        if (emojiTab == 0) return recentEmojis(r);
        for (String e : EMOJI_POOL[emojiTab]) out.add(e);
        return out;
    }
    /** 表情中文标签，让搜索框可按"笑/猫/爱心"等关键词真实检索 */
    private String emojiTag(String e) {
        switch (e) {
            case "😀": case "😊": case "😄": return "笑脸 开心 微笑";
            case "😂": case "🤪": case "😜": return "大笑 搞怪 笑哭";
            case "🥰": case "😍": case "😻": case "😽": return "喜欢 可爱 爱心";
            case "😎": return "酷 墨镜"; case "😭": case "🥺": return "哭 委屈";
            case "👍": return "点赞 赞"; case "🎉": return "庆祝 礼花";
            case "⭐": return "星星"; case "🔥": return "火 热门";
            case "🐶": return "狗 萌宠"; case "🐱": return "猫 萌宠";
            case "🐰": return "兔 萌宠"; case "🌸": case "🌷": return "花 可爱";
            case "❤": case "💕": case "💗": case "💓": case "💞":
            case "💝": case "💘": case "💟": case "❣": case "💌": return "爱心 喜欢";
            case "👻": case "💀": case "👽": case "🤡": return "搞怪 鬼脸";
            default: return "表情";
        }
    }
    private List<String> recentEmojis(YuelRepo r) {
        List<String> out = new ArrayList<>();
        String v = r.setting("emoji_recent", "");
        if (v.isEmpty()) return out;
        for (String e : v.split(",")) if (!e.isEmpty() && !out.contains(e) && out.size() < 24) out.add(e);
        return out;
    }
    private void pushRecent(YuelRepo r, String e) {
        List<String> l = new ArrayList<>(); l.add(e);
        for (String x : recentEmojis(r)) if (!l.contains(x) && l.size() < 24) l.add(x);
        StringBuilder sb = new StringBuilder();
        for (String x : l) { if (sb.length() > 0) sb.append(','); sb.append(x); }
        r.setSetting("emoji_recent", sb.toString());
    }
    private void emojiManage() {
        final YuelRepo r = YuelRepo.get(this);
        int n = recentEmojis(r).size();
        boolean added = "1".equals(r.setting("emoji_pet", "0"));
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("管理表情")
            .setMessage("最近使用 " + n + " 个 · 萌宠系列" + (added ? "已添加" : "未添加"))
            .setItems(new String[]{"清空最近使用", added ? "移除萌宠系列" : "添加萌宠系列"},
                new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) { r.setSetting("emoji_recent", ""); toast("已清空最近使用"); }
                        else {
                            boolean a = !"1".equals(r.setting("emoji_pet", "0"));
                            r.setSetting("emoji_pet", a ? "1" : "0");
                            toast(a ? "萌宠系列已添加" : "已移除萌宠系列");
                        }
                        render();
                    }
                }).setNegativeButton("取消", null).show();
    }

    // ---------- 会员中心：深色会员卡 + 权益网格 + 真实续费账本（对应图4） ----------
    private void member() {
        final YuelRepo r = YuelRepo.get(this);
        final boolean on = "1".equals(r.setting("member", "1"));
        String exp = r.setting("member_expire", "");
        // 深色渐变会员卡
        android.widget.FrameLayout hero = new android.widget.FrameLayout(this);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1A2848, 0xFF0E1630, 0xFF101A33});
        gd.setCornerRadius(dd(20)); hero.setBackground(gd);
        hero.setPadding(dd(20), dd(18), dd(20), dd(22));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.bottomMargin = dd(16); hero.setLayoutParams(hp);
        LinearLayout hb = new LinearLayout(this); hb.setOrientation(LinearLayout.VERTICAL);
        LinearLayout topline = new LinearLayout(this); topline.setOrientation(LinearLayout.HORIZONTAL);
        TextView yl = UiKit.text(this, "YUEL", 20, 0xFFFFFFFF, true);
        topline.addView(yl);
        TextView st = UiKit.text(this, on ? "SVIP 已开通至 " + (exp.isEmpty() ? "长期" : exp)
                : "SVIP 未开通", 13, 0xFFE8D8A8, false);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(0, -2, 1f);
        stp.gravity = Gravity.END | Gravity.CENTER_VERTICAL; st.setGravity(Gravity.END);
        st.setLayoutParams(stp); topline.addView(st);
        hb.addView(topline);
        hb.addView(UiKit.gap(this, 22));
        LinearLayout nameRow = new LinearLayout(this); nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(UiKit.text(this, r.selfName(), 30, 0xFFFFFFFF, true));
        TextView badge = colorBadge("◆", 0xFFE0B558, 34);
        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(dd(34), dd(34));
        bp2.leftMargin = dd(12); badge.setLayoutParams(bp2); nameRow.addView(badge);
        hb.addView(nameRow);
        hb.addView(UiKit.text(this, "会员状态写入设置表，抽屉徽章与个人卡实时联动", 11, 0xFF9AA8C4, false));
        hero.addView(hb);
        box.addView(hero);
        // 五项权益圆形图标
        LinearLayout quick = new LinearLayout(this); quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setBackground(rounded(UiKit.surface(), 16));
        quick.setPadding(dd(8), dd(14), dd(8), dd(14));
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, -2);
        qp.bottomMargin = dd(16); quick.setLayoutParams(qp);
        String[] qs = {"专属标识", "超大文件", "消息漫游", "个性装扮", "客服优先"};
        String[] qsym = {"✓", "▣", "◉", "◈", "☺"};
        int[] qc = {0xFF7A6BFF, 0xFFFFA72B, 0xFF4C9BFF, 0xFF9B6BFF, 0xFFFFC24B};
        for (int i = 0; i < qs.length; i++) {
            LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL);
            v.setGravity(Gravity.CENTER_HORIZONTAL);
            v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            TextView circle = colorBadge(qsym[i], qc[i], 42);
            circle.setLayoutParams(new LinearLayout.LayoutParams(dd(42), dd(42)));
            v.addView(circle);
            TextView lab = UiKit.text(this, qs[i], 11, UiKit.text(), false);
            lab.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
            lp2.topMargin = dd(7); lab.setLayoutParams(lp2); v.addView(lab);
            quick.addView(v);
        }
        box.addView(quick);
        box.addView(UiKit.text(this, "会员权益", 16, UiKit.text(), true));
        box.addView(UiKit.gap(this, 8));
        String[][] rights = {
            {"专属标识", "抽屉与个人卡展示 SVIP 徽章", "✓", "0xFF20C88A"},
            {"权益系统", "YEC/1 与 YU盾 完整自检报告", "♥", "0xFF4C9BFF"},
            {"个性漫游", "局域网与蓝牙双链路消息可达", "↗", "0xFFFF6A5E"},
            {"个性装扮", "双图标 / 主题 / 头像真实切换", "◆", "0xFFFFA72B"},
            {"解保支付", "钱包本地账本收支与充值记账", "↓", "0xFF5B8DFF"},
        };
        for (String[] rr : rights) {
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(rounded(UiKit.surface(), 14));
            row.setPadding(dd(14), dd(12), dd(14), dd(12));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.bottomMargin = dd(8); row.setLayoutParams(rp);
            row.addView(colorBadge(rr[2], android.graphics.Color.parseColor("#" + rr[3].substring(2)), 40));
            LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
            mp.leftMargin = dd(12); mid.setLayoutParams(mp);
            mid.addView(UiKit.text(this, rr[0], 14, UiKit.text(), true));
            mid.addView(UiKit.text(this, rr[1], 11, UiKit.sub(), false));
            row.addView(mid);
            row.addView(on ? outlinePill("已解锁", 0xFFB08A3E) : outlinePill("去开通", UiKit.brand()));
            box.addView(row);
        }
        box.addView(UiKit.gap(this, 6));
        // 金色渐变续费按钮：真实写设置表 + 本地账本
        TextView renew = UiKit.text(this, "续费会员 · ¥18/月", 17, 0xFF6B4A12, true);
        GradientDrawable rg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFF7DFA6, 0xFFE8BE62});
        rg.setCornerRadius(dd(999)); renew.setBackground(rg);
        renew.setGravity(Gravity.CENTER); renew.setPadding(dd(14), dd(14), dd(14), dd(14));
        LinearLayout.LayoutParams rrp = new LinearLayout.LayoutParams(-1, -2);
        rrp.topMargin = dd(8); renew.setLayoutParams(rrp);
        renew.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { renewMember(); }
        });
        box.addView(renew);
        TextView note = UiKit.text(this, "本地账本记账，无真实扣费 · 可随时关闭会员", 11, UiKit.sub(), false);
        note.setGravity(Gravity.CENTER); note.setPadding(0, dd(10), 0, dd(4)); box.addView(note);
        TextView off = UiKit.text(this, on ? "关闭会员（真实切换）" : "了解会员状态", 12, UiKit.brand(), false);
        off.setGravity(Gravity.CENTER);
        off.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!on) { toast("当前为普通用户"); return; }
                r.setSetting("member", "0"); YuelBus.get().post("member");
                toast("已关闭会员"); render();
            }
        });
        box.addView(off);
    }
    private void renewMember() {
        YuelRepo r = YuelRepo.get(this);
        // 3.7.0：先真实扣款成功，再写会员状态与有效期；不足时绝不假装续期成功
        if (!r.pay("会员续费 · SVIP8", 18.0, "本地账本记账，不产生真实资金")) {
            toast("余额不足，续费未生效，请先到钱包充值"); render(); return;
        }
        r.setSetting("member", "1");
        String exp = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
                .format(new Date(System.currentTimeMillis() + 365L * 24 * 3600 * 1000));
        r.setSetting("member_expire", exp);
        YuelBus.get().post("member"); YuelBus.get().post("wallet");
        toast("续费成功，已续期至 " + exp + "，¥18 记入本地账本"); render();
    }

    // ---------- 个性装扮（对应图4）：分类 / 2 列商品卡 / 真实购买与应用的本地账本 ----------
    private static final String[] DRESS_CATS = {"全部", "气泡", "头像框", "主题", "挂件"};
    // id, 名称, 分类, 价格（0=免费）, 副标题, 插画资源
    private static final Object[][] DRESS = {
        {"d_ocean", "海洋气泡", "气泡", 0.0, "海合星攻责", R.drawable.ic_dress_ocean_bubble},
        {"d_star", "星野头像框", "头像框", 0.0, "适合星攻景", R.drawable.ic_dress_star_frame},
        {"d_minimal", "极简主题", "主题", 6.00, "适合主攻重", R.drawable.ic_dress_minimal_theme},
        {"d_paw", "猫爪挂件", "挂件", 3.00, "猫合显逋童", R.drawable.ic_dress_cat_paw},
        {"d_night", "夜色气泡", "气泡", 0.0, "海泽薄波童", R.drawable.ic_dress_night_bubble},
        {"d_gold", "金边头像框", "头像框", 12.00, "适合豆域值", R.drawable.ic_dress_gold_frame},
    };
    private void dress() {
        // 分类 chips（横向可滚）
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(chips);
        LinearLayout.LayoutParams hsp = new LinearLayout.LayoutParams(-1, -2);
        hsp.bottomMargin = dd(14); hs.setLayoutParams(hsp);
        for (int i = 0; i < DRESS_CATS.length; i++) {
            final int idx = i;
            TextView t = UiKit.text(this, DRESS_CATS[i], 14,
                    i == dressCat ? 0xFFFFFFFF : UiKit.text(), i == dressCat);
            t.setBackground(i == dressCat ? rounded(UiKit.brand(), 999) : rounded(UiKit.surface2(), 999));
            t.setGravity(Gravity.CENTER); t.setPadding(dd(20), dd(9), dd(20), dd(9));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dd(8); t.setLayoutParams(cp);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { dressCat = idx; syncDressChips(); drawDressBody(); }
            });
            dressChipViews[i] = t; chips.addView(t);
        }
        box.addView(hs);
        dressBody = new LinearLayout(this); dressBody.setOrientation(LinearLayout.VERTICAL);
        box.addView(dressBody);
        drawDressBody();
        TextView manage = UiKit.text(this, "管理装扮", 13, UiKit.sub(), false);
        manage.setGravity(Gravity.CENTER); manage.setPadding(0, dd(12), 0, dd(8));
        manage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dressManage(); }
        });
        box.addView(manage);
    }
    private void syncDressChips() {
        for (int i = 0; i < dressChipViews.length; i++) {
            TextView t = dressChipViews[i]; if (t == null) continue;
            boolean on = i == dressCat;
            t.setTextColor(on ? 0xFFFFFFFF : UiKit.text());
            t.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            t.setBackground(on ? rounded(UiKit.brand(), 999) : rounded(UiKit.surface2(), 999));
        }
    }
    private void drawDressBody() {
        YecStabilityGuard.guardUi(dressBody, new Runnable() {
            @Override public void run() { fillDressBody(); }
        });
    }
    private void fillDressBody() {
        if (dressBody == null) return;
        dressBody.removeAllViews();
        final YuelRepo r = YuelRepo.get(this);
        final java.util.Set<String> owned = dressOwned(r);
        final String active = r.setting("dress_active", ""); // 仅状态展示
        final List<Integer> hits = new ArrayList<>();
        for (int i = 0; i < DRESS.length; i++) {
            String cat = (String) DRESS[i][2];
            if (dressCat != 0 && !DRESS_CATS[dressCat].equals(cat)) continue;
            if (!dressQuery.isEmpty()) {
                String hay = DRESS[i][1] + " " + DRESS[i][4] + " " + cat;
                if (!hay.contains(dressQuery)) continue;
            }
            hits.add(i);
        }
        if (!dressQuery.isEmpty()) {
            TextView cap = UiKit.text(this, "搜索「" + dressQuery + "」· " + hits.size() + " 个装扮", 12, UiKit.sub(), false);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.bottomMargin = dd(10); cap.setLayoutParams(cp); dressBody.addView(cap);
        }
        LinearLayout line = null;
        for (int k = 0; k < hits.size(); k++) {
            if (k % 2 == 0) {
                line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL);
                dressBody.addView(line, new LinearLayout.LayoutParams(-1, -2));
            }
            Object[] d = DRESS[hits.get(k)];
            line.addView(dressCard(r, d, owned, YuelDress.slot(this, (String) d[2])));
        }
        if (hits.isEmpty()) dressBody.addView(UiKit.text(this, "暂无匹配装扮", 12, UiKit.sub(), false));
    }
    /** 单张商品卡：渐变插画 + 名称/价格 + 细分隔线 + 副标题，状态与点击全部真实 */
    private LinearLayout dressCard(final YuelRepo r, final Object[] d,
                                   final java.util.Set<String> owned, final String active) {
        final String id = (String) d[0], name = (String) d[1];
        final double price = (Double) d[3];
        LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(UiKit.surface(), 16));
        c.setPadding(dd(10), dd(10), dd(10), dd(12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.setMargins(kDressMargin(), dd(4), kDressMargin(), dd(10)); c.setLayoutParams(cp);
        ImageView art = new ImageView(this);
        art.setImageResource((Integer) d[5]); art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        art.setBackground(rounded(0xFFEAF6F2, 12));
        c.addView(art, new LinearLayout.LayoutParams(-1, dd(150)));
        // 名称 + 价格/免费/已拥有/使用中
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = dd(12); row.setLayoutParams(rp);
        TextView nm = UiKit.text(this, name, 16, UiKit.text(), true);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1f); nm.setLayoutParams(np);
        row.addView(nm);
        boolean isOwned = owned.contains(id) || price <= 0;
        String priceTxt = price <= 0 ? "免费" : isOwned ? "已拥有"
                : String.format(Locale.CHINA, "%.2f 元", price);
        TextView pr = UiKit.text(this, priceTxt, 14, isOwned ? UiKit.sub() : UiKit.text(), false);
        row.addView(pr); c.addView(row);
        View sep = new View(this); sep.setBackgroundColor(UiKit.line());
        LinearLayout.LayoutParams spp = new LinearLayout.LayoutParams(-1, Math.max(1, dd(1)));
        spp.topMargin = dd(10); spp.bottomMargin = dd(8); c.addView(sep, spp);
        String sub = active.equals(id) ? "使用中 · " + d[4] : (String) d[4];
        c.addView(UiKit.text(this, sub, 12, active.equals(id) ? UiKit.brand() : UiKit.sub(), false));
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dressClick(r, d, owned); }
        });
        return c;
    }
    private int kDressMargin() { return dd(5); }
    private void dressClick(final YuelRepo r, final Object[] d, final java.util.Set<String> owned) {
        final String id = (String) d[0], name = (String) d[1];
        final double price = (Double) d[3];
        boolean isOwned = owned.contains(id) || price <= 0;
        if (!isOwned) {
            new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(name)
                .setMessage(String.format(Locale.CHINA, "¥%.2f 将从本地钱包账本支出，仅本地记账，不产生真实资金往来。", price))
                .setPositiveButton("购买并应用", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface x, int w) {
                        if (!r.pay("装扮 · " + name, price, "个性装扮商城（本地账本）")) {
                            toast("余额不足，请先到钱包充值"); return; }
                        dressAddOwned(r, id); dressApply(r, id, name);
                    }
                }).setNegativeButton("取消", null).show();
        } else {
            dressApply(r, id, name);
        }
    }
    private java.util.Set<String> dressOwned(YuelRepo r) {
        java.util.Set<String> s = new java.util.LinkedHashSet<>();
        String v = r.setting("dress_owned", "d_star"); // 星野头像框默认已拥有
        for (String x : v.split(",")) if (!x.isEmpty()) s.add(x);
        return s;
    }
    private void dressAddOwned(YuelRepo r, String id) {
        java.util.Set<String> s = dressOwned(r); s.add(id);
        StringBuilder sb = new StringBuilder();
        for (String x : s) { if (sb.length() > 0) sb.append(','); sb.append(x); }
        r.setSetting("dress_owned", sb.toString());
    }
    /** 3.0.0 按分类独立应用：只改本类槽位，其他三类原样保留；再点已用项可取消该类装扮 */
    private void dressApply(YuelRepo r, String id, String label) {
        String cat = "";
        for (Object[] d : DRESS) if (id.equals(d[0])) { cat = (String) d[2]; break; }
        if (cat.isEmpty()) return;
        boolean off = id.equals(YuelDress.slot(this, cat));
        YuelDress.setSlot(this, cat, off ? "" : id);
        r.setSetting("dress_active", off ? "" : id);
        YuelDress.sync(this); // 3.7.0 主题立刻作用于全局强调色
        YuelBus.get().post("dress"); YuelBus.get().post("theme");
        toast(off ? "已取消「" + cat + "」装扮，其他分类保持不变"
                : "已应用 " + label + "（" + cat + "）"
                    + ("主题".equals(cat) && !off ? " · 全局按钮与强调色已切换" : ""));
        drawDressBody();
    }
    private void dressSearch() {
        final EditText e = new EditText(this); e.setHint("装扮名称 / 描述 / 分类");
        e.setTextColor(UiKit.text()); e.setPadding(dd(20), dd(10), dd(20), 0);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("搜索装扮").setView(e)
            .setPositiveButton("搜索", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    dressQuery = e.getText().toString().trim(); drawDressBody();
                }
            }).setNeutralButton("清除", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    dressQuery = ""; drawDressBody();
                }
            }).setNegativeButton("取消", null).show();
    }
    /** 管理装扮：保留原有真实图标/头像/夜间能力，并展示当前装扮与已拥有清单 */
    private void dressManage() {
        final YuelRepo r = YuelRepo.get(this);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("管理装扮")
            .setMessage(YuelDress.status(this)
                    + "\n已拥有 " + dressOwned(r).size() + " 件 · " + YuelStorage.status(this)
                    + "\n各分类独立生效，换头像框不会影响已用的气泡")
            .setItems(new String[]{"切换 App 图标（当前：" + YuelIconSwitcher.label(this) + "）",
                    "头像样式", "夜间 / 日间切换", "清空已拥有装扮"},
                new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) {
                            YuelIconSwitcher.use(FeatureActivity.this,
                                    !YuelIconSwitcher.isBlackGold(FeatureActivity.this));
                            toast("图标已切换"); render();
                        } else if (w == 1) {
                            dressAvatar(r);
                        } else if (w == 2) {
                            boolean to = !UiKit.dark;
                            r.setSetting("night", to ? "1" : "0"); UiKit.dark = to;
                            androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(to
                                ? androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                                : androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO);
                            YuelBus.get().post("night"); recreate();
                        } else {
                            r.setSetting("dress_owned", ""); r.setSetting("dress_active", "");
                            for (String k : YuelDress.SLOTS) r.setSetting(k, "");
                            YuelDress.sync(FeatureActivity.this);
                            YuelBus.get().post("dress"); YuelBus.get().post("theme");
                            toast("已清空装扮与四类槽位"); drawDressBody();
                        }
                    }
                }).setNegativeButton("关闭", null).show();
    }
    private void dressAvatar(final YuelRepo r) {
        final String[] names = {"蓝紫", "青绿", "橙金", "粉紫", "深蓝", "灰蓝"};
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("头像样式（真实保存并应用到抽屉）")
            .setItems(names, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    r.updateProfile(r.selfName(), r.setting("signature", ""), w);
                    YuelBus.get().post("profile"); toast("头像已切换为 " + names[w]);
                }
            }).setNegativeButton("取消", null).show();
    }

    private static final class FrameLayoutWrap extends android.widget.FrameLayout {
        FrameLayoutWrap(android.content.Context c) {
            super(c);
            setLayoutParams(new LinearLayout.LayoutParams(UiKit.dp(c, 54), UiKit.dp(c, 54)));
            setPadding(UiKit.dp(c, 4), UiKit.dp(c, 4), UiKit.dp(c, 4), UiKit.dp(c, 4));
        }
        void avatar(android.view.View v) {
            v.setLayoutParams(new android.widget.FrameLayout.LayoutParams(-1, -1));
            addView(v);
        }
    }

    // ---------- 搜索：真实全局检索 ----------
    private void search() {
        final EditText e = new EditText(this); e.setHint("搜会话 / 联系人 / 消息 / 动态");
        e.setTextColor(UiKit.text()); e.setBackground(UiKit.round(UiKit.surface(), 10));
        e.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));
        box.addView(e);
        final LinearLayout res = new LinearLayout(this); res.setOrientation(LinearLayout.VERTICAL);
        box.addView(res);
        final Runnable[] go = new Runnable[1];
        go[0] = new Runnable() {
            @Override public void run() {
                res.removeAllViews();
                String q = e.getText().toString().trim();
                if (q.isEmpty()) return;
                YuelRepo r = YuelRepo.get(FeatureActivity.this);
                for (final YuelModels.Conv x : r.db().convs(-1))
                    if (x.name.contains(q) || (x.summary != null && x.summary.contains(q)))
                        res.addView(UiKit.conversationRow(FeatureActivity.this, x, new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                Intent i = new Intent(FeatureActivity.this, ChatActivity.class);
                                i.putExtra("conv", x.id); startActivity(i);
                            }
                        }));
                for (final YuelModels.Contact x : r.db().contacts(q))
                    res.addView(UiKit.conversationRow(FeatureActivity.this, x.name, "联系人 · " + x.id,
                        x.letter, x.avatar, x.online, 0, true, new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                String cid = YuelRepo.get(FeatureActivity.this).findOrCreateConv(x.id, x.name, 0);
                                Intent i = new Intent(FeatureActivity.this, ChatActivity.class);
                                i.putExtra("conv", cid); startActivity(i);
                            }
                        }));
                Cursor c = r.db().raw("SELECT m.conv_id,m.body,c.name FROM messages m LEFT JOIN conversations c ON c.id=m.conv_id WHERE m.body LIKE ? ORDER BY m.ts DESC LIMIT 20",
                        new String[]{"%" + q + "%"});
                try {
                    while (c.moveToNext()) {
                        final String cid = c.getString(0); String body = c.getString(1);
                        res.addView(UiKit.conversationRow(FeatureActivity.this, "消息 · " + (c.getString(2) == null ? cid : c.getString(2)),
                            body, "", 0, 0, 0, true, new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    Intent i = new Intent(FeatureActivity.this, ChatActivity.class);
                                    i.putExtra("conv", cid); startActivity(i);
                                }
                            }));
                    }
                } finally { c.close(); }
                for (YuelModels.Moment m : r.db().moments())
                    if (m.text.contains(q) || m.author.contains(q))
                        res.addView(UiKit.text(FeatureActivity.this, "动态 · " + m.author + "：" + m.text, 13, UiKit.sub(), false));
            }
        };
        e.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable x) { go[0].run(); }
        });
    }

    // ---------- 状态 / 城市：真实设置并随 HELLO 广播 ----------
    private void status() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "当前状态：" + r.setting("status", "在线"), 15, UiKit.brand(), true));
            for (YuelModels.Peer p : r.activePeers())
                x.addView(UiKit.text(x.getContext(), p.name + " · " + p.status
                        + (p.city == null || p.city.isEmpty() ? "" : " · " + p.city)
                        + " · " + p.ip, 12, UiKit.sub(), false));
        }});
        String[] ss = {"在线", "忙碌", "隐身", "请勿打扰", "Q我吧"};
        for (final String s : ss) row(s, new View.OnClickListener() {
            @Override public void onClick(View v) {
                r.setSetting("status", s);
                r.refreshDiscovery(); // 3.7.0 立即 HELLO 携带新状态，对端 peers 表落库
                YuelBus.get().post("status");
                toast("状态已设为 " + s + "，已广播给 " + r.activePeers().size() + " 台在线对端");
            }
        });
    }
    private void city() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "当前城市：" + r.setting("city", "桂平"), 15, UiKit.brand(), true));
            for (YuelModels.Peer p : r.activePeers())
                x.addView(UiKit.text(x.getContext(), p.name + " · " + p.city
                        + " · " + p.status, 12, UiKit.sub(), false));
        }});
        String[] cs = {"桂平", "贵港", "南宁", "广州", "深圳", "北京"};
        for (final String s : cs) row(s, new View.OnClickListener() {
            @Override public void onClick(View v) {
                r.setSetting("city", s); r.refreshDiscovery();
                YuelBus.get().post("city"); toast("城市已设为 " + s + "，已随 HELLO 广播");
            }
        });
    }

    // ---------- 切换账号：真实多账号 ----------
    private void accounts() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "账号 " + r.db().accounts().size() + " 个 · 当前 " + r.selfName(),
                    14, UiKit.brand(), true));
            x.addView(btn("添加账号", UiKit.green(), new View.OnClickListener() {
                @Override public void onClick(View v) { addAccountDialog(); }
            }));
        }});
        for (final YuelModels.Account a : r.db().accounts()) {
            LinearLayout c = UiKit.card(this);
            c.addView(UiKit.text(this, a.name + (a.active == 1 ? "  ✔ 当前" : ""), 15, UiKit.text(), true));
            c.addView(UiKit.text(this, a.id, 11, UiKit.sub(), false));
            LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL);
            if (a.active == 0) {
                l.addView(btn("切换", UiKit.brand(), new View.OnClickListener() {
                    @Override public void onClick(View v) { r.switchAccount(a.id); toast("已切换账号，身份广播已更新"); }
                }));
                l.addView(btn("删除", UiKit.red(), new View.OnClickListener() {
                    @Override public void onClick(View v) { r.removeAccount(a.id); toast("已删除"); }
                }));
            }
            c.addView(l); box.addView(c);
        }
    }
    private void addAccountDialog() {
        final EditText e = new EditText(this); e.setHint("新账号昵称"); e.setTextColor(UiKit.text());
        e.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 10), UiKit.dp(this, 20), 0);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("添加账号").setView(e)
            .setPositiveButton("创建", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    YuelRepo.get(FeatureActivity.this).addAccount(e.getText().toString());
                    toast("账号已创建，可点击切换");
                }
            }).setNegativeButton("取消", null).show();
    }

    // ---------- QQ 秀：真实头像装扮 ----------
    private void qqshow() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "当前形象：" + r.selfName() + " · 样式 " + r.selfAvatar(), 14, UiKit.brand(), true));
        }});
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "选择 QQ 秀形象（真实保存，抽屉头像同步）", 15, UiKit.text(), true));
        LinearLayout line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 6; i++) {
            final int v = i;
            FrameLayoutWrap f = new FrameLayoutWrap(this);
            f.avatar(UiKit.avatar(this, r.selfName().isEmpty() ? "Y" : r.selfName().substring(0, 1), v, 0));
            f.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    r.updateProfile(r.selfName(), r.setting("signature", ""), v);
                    YuelBus.get().post("profile"); toast("QQ 秀已应用"); render();
                }
            });
            line.addView(f);
        }
        c.addView(line); box.addView(c);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(btn("修改昵称 / 签名", UiKit.brand(), new View.OnClickListener() {
                @Override public void onClick(View v) { edit(); }
            }));
        }});
    }
    private void edit() {
        final YuelRepo r = YuelRepo.get(this);
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 8), UiKit.dp(this, 20), 0);
        final EditText n = new EditText(this); n.setText(r.selfName()); n.setTextColor(UiKit.text());
        final EditText s = new EditText(this); s.setText(r.setting("signature", "")); s.setTextColor(UiKit.text());
        l.addView(n); l.addView(s);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("修改资料").setView(l)
            .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    r.updateProfile(n.getText().toString().trim(), s.getText().toString().trim(), r.selfAvatar());
                    YuelBus.get().post("profile"); toast("已保存");
                }
            }).setNegativeButton("取消", null).show();
    }

    // ---------- 动态流：真实 moments 表 ----------
    private void feed() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "动态 " + r.db().moments().size() + " 条（SQLite 真实数据）",
                    14, UiKit.brand(), true));
            final EditText e = new EditText(x.getContext()); e.setHint("发布一条动态…");
            e.setTextColor(UiKit.text()); x.addView(e);
            x.addView(btn("发布", UiKit.brand(), new View.OnClickListener() {
                @Override public void onClick(View v) { r.addMoment(e.getText().toString()); toast("已发布并落库"); }
            }));
        }});
        for (final YuelModels.Moment m : r.db().moments()) {
            LinearLayout c = UiKit.card(this);
            c.addView(UiKit.text(this, m.author, 14, UiKit.brand(), true));
            TextView t = UiKit.text(this, m.text, 15, UiKit.text(), false);
            t.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 6)); c.addView(t);
            LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL);
            l.addView(btn("👍 " + m.likes, UiKit.green(), new View.OnClickListener() {
                @Override public void onClick(View v) { r.likeMoment(m.id); }
            }));
            l.addView(btn("⭐ 收藏", UiKit.brand(), new View.OnClickListener() {
                @Override public void onClick(View v) { r.addFavorite("moment", m.id, m.author, m.text); toast("已收藏"); }
            }));
            c.addView(l); box.addView(c);
        }
    }

    /** 链路诊断：把收发不对称、ack、重发、蓝牙、两系统自检全部摊开可查 */
    private void diagnostics() {
        final YuelRepo r = YuelRepo.get(this);
        final YuelTransport t = YuelTransport.get();
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "局域网 / 蓝牙链路", 15, UiKit.text(), true));
        c.addView(UiKit.text(this, t.status(), 11, UiKit.sub(), false));
        c.addView(UiKit.text(this, com.yuel.app.net.YuelBt.get().status()
                + " · MAC 绑定 " + com.yuel.app.net.YuelBt.get().boundCount() + " 台", 11, UiKit.sub(), false));
        c.addView(UiKit.text(this, "本端身份 " + r.selfId() + " · 昵称 " + r.selfName(), 11, UiKit.sub(), false));
        for (YuelModels.Peer p : r.db().peers())
            c.addView(UiKit.text(this, "对端 " + p.name + " · " + p.id + " · " + p.ip, 11, UiKit.sub(), false));
        if (r.db().peers().isEmpty())
            c.addView(UiKit.text(this, "未发现对端：两台设备同 WiFi 或蓝牙配对后均打开 YUEL", 11, UiKit.sub(), false));
        box.addView(c);
        LinearLayout m = UiKit.card(this);
        m.addView(UiKit.text(this, "消息送达与重发", 15, UiKit.text(), true));
        android.database.Cursor u = r.db().raw(
            "SELECT COUNT(*), COALESCE(SUM(CASE WHEN delivered=1 THEN 1 ELSE 0 END),0),"
                + " COALESCE(SUM(COALESCE(attempts,0)),0) FROM messages WHERE mine=1", null);
        try { if (u.moveToFirst()) {
            m.addView(UiKit.text(this, "本端发出 " + u.getInt(0) + " 条 · 已送达 " + u.getInt(1)
                    + " 条 · 累计重发 " + u.getInt(2) + " 次", 12, UiKit.sub(), false));
        } } finally { u.close(); }
        m.addView(UiKit.text(this, com.yuel.app.core.yec.YecCrypto.status(), 11, UiKit.sub(), false));
        m.addView(UiKit.text(this, "ack 发 " + t.acksSent() + " / 收 " + t.acksReceived(), 11, UiKit.sub(), false));
        box.addView(m);
        // 3.8.0 来电权限自检：把通知/全屏来电/电池优化这些真因摆到台面上并可直达设置
        LinearLayout perm = UiKit.card(this);
        perm.addView(UiKit.text(this, "来电可达性", 15, UiKit.text(), true));
        perm.addView(UiKit.text(this, com.yuel.app.net.YuelCallPermissions.report(this),
                11, UiKit.sub(), false));
        perm.addView(btn("来电权限自检 / 去开启", UiKit.green(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                new androidx.appcompat.app.AlertDialog.Builder(FeatureActivity.this)
                    .setTitle(com.yuel.app.net.YuelCallPermissions.allOk(FeatureActivity.this)
                            ? "来电权限正常" : "来电可能不显示")
                    .setMessage(com.yuel.app.net.YuelCallPermissions.report(FeatureActivity.this)
                            + "\n\n若对方来电无弹窗，请允许「全屏通知」并保持两台设备同一 WiFi。")
                    .setPositiveButton("去系统设置", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int x) {
                            com.yuel.app.net.YuelCallPermissions.openSettings(FeatureActivity.this);
                        }
                    }).setNegativeButton("关闭", null).show();
            }
        }));
        box.addView(perm);
        LinearLayout sys = UiKit.card(this);
        sys.addView(UiKit.text(this, "两个核心系统", 15, UiKit.text(), true));
        com.yuel.app.core.yec.Yec.Result res = com.yuel.app.core.yec.Yec.selfTest(this);
        sys.addView(UiKit.text(this, "YEC/1 " + res.brief(), 12, UiKit.sub(), false));
        sys.addView(UiKit.text(this, com.yuel.app.core.yus.YuShield.status(this), 12, UiKit.sub(), false));
        box.addView(sys);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(btn("立即重发未送达包", UiKit.brand(), new View.OnClickListener() {
                @Override public void onClick(View v) { toast("已重发 " + r.retryUndelivered() + " 个包"); }
            }));
            x.addView(btn("刷新发现 / 蓝牙重连", UiKit.green(), new View.OnClickListener() {
                @Override public void onClick(View v) {
                    YuelTransport.get().sendHello(true, null);
                    com.yuel.app.net.YuelBt.get().sendHello();
                    render(); toast("已广播发现包");
                }
            }));
        }});
    }

    private void scans() {
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "扫码记录（真实 scans 表）", 15, UiKit.text(), true));
        android.database.Cursor cu = YuelRepo.get(this).db().scans();
        int n = 0;
        try {
            while (cu.moveToNext()) {
                String when = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(cu.getLong(3)));
                c.addView(UiKit.text(this, when + "  " + cu.getString(1) + "  " + cu.getString(2)
                        + "\n" + cu.getString(0), 12, UiKit.sub(), false));
                n++;
            }
        } finally { cu.close(); }
        if (n == 0) c.addView(UiKit.text(this, "暂无扫码记录", 12, UiKit.sub(), false));
        box.addView(c);
    }

    // ---------- 2.6.0 通用美化组件 ----------
    private int dd(int v) { return UiKit.dp(this, v); }
    private GradientDrawable rounded(int color, int r) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color);
        d.setCornerRadius(dd(r)); return d;
    }
    private LinearLayout surfaceCard() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable d = rounded(UiKit.surface(), 16);
        d.setStroke(Math.max(1, dd(1)), UiKit.line());
        l.setBackground(d); l.setPadding(dd(16), dd(14), dd(16), dd(14));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dd(12); l.setLayoutParams(p);
        return l;
    }
    /** 分段 tab：全部/图片/视频 等，蓝色选中，点击回调真实筛选 */
    private LinearLayout segTabs(final String[] names, int sel, final Consumer<Integer> on) {
        LinearLayout bar = new LinearLayout(this); bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackground(rounded(UiKit.surface2(), 14));
        bar.setPadding(dd(4), dd(4), dd(4), dd(4));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.bottomMargin = dd(14); bar.setLayoutParams(bp);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = UiKit.text(this, names[i], 13, i == sel ? 0xFFFFFFFF : UiKit.text(), i == sel);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dd(8), dd(9), dd(8), dd(9));
            if (i == sel) t.setBackground(rounded(UiKit.brand(), 11));
            t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { on.accept(idx); }
            });
            bar.addView(t);
        }
        return bar;
    }
    /** 彩色圆角方块图标（白色几何符号，无外部素材依赖） */
    private TextView colorBadge(String symbol, int color, int size) {
        TextView t = UiKit.text(this, symbol, size >= 40 ? 24 : 17, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rounded(color, size >= 40 ? 12 : 999));
        t.setLayoutParams(new LinearLayout.LayoutParams(dd(size), dd(size)));
        return t;
    }
    private TextView outlinePill(String s, int color) {
        TextView t = UiKit.text(this, s, 12, color, true);
        GradientDrawable d = rounded(UiKit.surface2(), 999);
        d.setStroke(Math.max(1, dd(1)), color);
        t.setBackground(d); t.setGravity(Gravity.CENTER);
        t.setPadding(dd(12), dd(6), dd(12), dd(6));
        return t;
    }
    private TextView wideButton(String s, int color, View.OnClickListener l) {
        TextView t = UiKit.text(this, s, 15, 0xFFFFFFFF, true);
        t.setBackground(rounded(color, 16)); t.setGravity(Gravity.CENTER);
        t.setPadding(dd(14), dd(13), dd(14), dd(13));
        t.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        t.setOnClickListener(l); return t;
    }

    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }

    public static void open(Activity a, String f) {
        Intent i = new Intent(a, FeatureActivity.class); i.putExtra(KEY, f); a.startActivity(i);
    }
    public static void openForResult(Activity a, String f, int req) {
        Intent i = new Intent(a, FeatureActivity.class); i.putExtra(KEY, f); a.startActivityForResult(i, req);
    }
}
