package com.yuel.app.ui;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelDb;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelTransport;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** YUEL 2.1.0 全功能页：所有抽屉/菜单入口都落真实数据或真实系统能力。 */
public final class FeatureActivity extends Activity implements YuelBus.Listener {
    public static final String KEY = "feature";
    private String feature;
    private LinearLayout box;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        feature = getIntent().getStringExtra(KEY);
        if (feature == null) feature = "settings";
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        TextView head = UiKit.text(this, title(), 20, UiKit.text(), true);
        head.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 20), UiKit.dp(this, 18), UiKit.dp(this, 14));
        root.addView(head);
        ScrollView sv = new ScrollView(this); sv.setFillViewport(true);
        box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiKit.dp(this, 14), 0, UiKit.dp(this, 14), UiKit.dp(this, 24));
        sv.addView(box); root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView back = UiKit.button(this, "返回", UiKit.brand());
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        root.addView(back);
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
            case "data": return "免流量 / 数据";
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
        box.removeAllViews();
        int hr = headerIcon();
        if (hr != 0) {
            LinearLayout hc = UiKit.card(this);
            ImageView iv = new ImageView(this); iv.setImageResource(hr);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(UiKit.dp(this, 48), UiKit.dp(this, 48));
            p.gravity = Gravity.CENTER_HORIZONTAL;
            hc.addView(iv, p); box.addView(hc);
        }
        switch (feature) {
            case "album": album(); break;
            case "favorites": favorites(); break;
            case "cards": cards(); break;
            case "emoji": emoji(); break;
            case "member": member(); break;
            case "dress": dress(); break;
            case "data": data(); break;
            case "search": search(); break;
            case "status": status(); break;
            case "city": city(); break;
            case "accounts": accounts(); break;
            case "qqshow": qqshow(); break;
            case "feed": feed(); break;
            case "diagnostics": diagnostics(); break;
            case "scans": scans(); break;
            case "settings": startActivity(new Intent(this, SettingsActivity.class)); finish(); break;
            default: box.addView(UiKit.text(this, "未知功能", 14, UiKit.sub(), false));
        }
    }

    private int headerIcon() {
        switch (feature) {
            case "album": return YuelIcons.of("相册");
            case "favorites": return YuelIcons.of("收藏");
            case "cards": return YuelIcons.of("卡包");
            case "emoji": return YuelIcons.of("表情");
            case "search": return YuelIcons.of("搜索");
            case "settings": return YuelIcons.of("设置");
            case "feed": return YuelIcons.of("相册");
            case "dress": return YuelIcons.of("设置");
            default: return 0;
        }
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

    // ---------- 相册：MediaStore 真实图片 ----------
    private void album() {
        final YuelRepo r = YuelRepo.get(this);
        List<String> paths = new ArrayList<>();
        try {
            String[] proj = {MediaStore.Images.Media._ID, MediaStore.Images.Media.DATA,
                    MediaStore.Images.Media.DISPLAY_NAME};
            Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj,
                    null, null, MediaStore.Images.Media.DATE_ADDED + " DESC LIMIT 60");
            if (c != null) {
                try { while (c.moveToNext()) { String p = c.getString(1); if (p != null) paths.add(p); } }
                finally { c.close(); }
            }
        } catch (Exception ignored) {}
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "本机相册 " + paths.size() + " 张（真实 MediaStore）", 14, UiKit.brand(), true));
        int col = 0; LinearLayout line = null;
        for (final String p : paths) {
            if (col % 3 == 0) { line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL); c.addView(line); }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 8;
            Bitmap bm = BitmapFactory.decodeFile(p, o);
            ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (bm != null) iv.setImageBitmap(bm); else iv.setBackground(UiKit.round(0xFFDDE4F0, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 96), 1f);
            lp.setMargins(UiKit.dp(this, 3), UiKit.dp(this, 3), UiKit.dp(this, 3), UiKit.dp(this, 3));
            iv.setLayoutParams(lp);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { imageActions(p); }
            });
            line.addView(iv); col++;
        }
        box.addView(c);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "点击图片可：查看大图 / 发送到会话 / 加入收藏", 12, UiKit.sub(), false));
            x.addView(btn("刷新相册", UiKit.green(), new View.OnClickListener() {
                @Override public void onClick(View v) { render(); }
            }));
        }});
    }
    private void imageActions(final String path) {
        final String name = path.substring(path.lastIndexOf('/') + 1);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(name)
            .setItems(new String[]{"查看大图", "发送到会话", "加入收藏"}, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    YuelRepo r = YuelRepo.get(FeatureActivity.this);
                    if (w == 0) {
                        ImageView iv = new ImageView(FeatureActivity.this);
                        BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 2;
                        Bitmap bm = BitmapFactory.decodeFile(path, o);
                        if (bm != null) iv.setImageBitmap(bm);
                        new androidx.appcompat.app.AlertDialog.Builder(FeatureActivity.this)
                            .setView(iv).setPositiveButton("关闭", null).show();
                    } else if (w == 1) {
                        chooseConv(new Consumer<String>() {
                            @Override public void accept(String cid) {
                                r.send(cid, "🖼 " + name + " | " + path, 1);
                                toast("图片消息已通过 YEC 加密发送");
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

    // ---------- 收藏：真实表 ----------
    private void favorites() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "收藏 " + r.db().favorites().size() + " 条（SQLite 真实记录）",
                    14, UiKit.brand(), true));
        }});
        for (final YuelModels.Favorite f : r.db().favorites()) {
            LinearLayout c = UiKit.card(this);
            c.addView(UiKit.text(this, f.title.isEmpty() ? f.kind : f.title, 15, UiKit.text(), true));
            TextView t = UiKit.text(this, f.content, 12, UiKit.sub(), false);
            t.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 6)); c.addView(t);
            c.addView(UiKit.text(this, new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(f.ts))
                    + " · " + f.kind, 11, UiKit.sub(), false));
            TextView del = btn("删除", UiKit.red(), new View.OnClickListener() {
                @Override public void onClick(View v) { r.deleteFavorite(f.id); toast("已删除"); }
            });
            c.addView(del); box.addView(c);
        }
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "长按聊天消息、动态或相册图片均可加入收藏", 12, UiKit.sub(), false));
        }});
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

    // ---------- 表情：真实选择器 ----------
    private void emoji() {
        final String[] es = {"😀","😂","🥰","😎","😭","👍","🎉","🌇","🐧","⭐","🔥","💬","🌙","☀","🎮","🎵","🛡️","🖤"};
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "点选表情可插入到聊天输入框", 13, UiKit.sub(), false));
        }});
        LinearLayout c = UiKit.card(this);
        LinearLayout line = null;
        for (int i = 0; i < es.length; i++) {
            if (i % 6 == 0) { line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL); c.addView(line); }
            final String e = es[i];
            TextView t = UiKit.text(this, e, 26, UiKit.text(), false);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, UiKit.dp(this, 52), 1f);
            t.setGravity(Gravity.CENTER); t.setLayoutParams(p);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Intent i2 = new Intent(); i2.putExtra("emoji", e); setResult(RESULT_OK, i2);
                    toast("已选择 " + e); finish();
                }
            });
            line.addView(t);
        }
        box.addView(c);
    }

    // ---------- 会员中心：真实状态 ----------
    private void member() {
        final YuelRepo r = YuelRepo.get(this);
        final boolean on = "1".equals(r.setting("member", "1"));
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), on ? "SVIP8 · 已开通" : "普通用户", 20, UiKit.brand(), true));
            x.addView(UiKit.text(x.getContext(), "会员状态写入设置表，抽屉徽章与个人卡实时联动", 12, UiKit.sub(), false));
        }});
        String[] rights = {"👑 专属徽章", "🎨 个性装扮", "🖤 黑金专属图标", "📶 局域网加速通道", "💾 收藏容量不限", "🛡️ YU盾 安全报告"};
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "会员权益", 15, UiKit.text(), true));
        for (String s : rights) c.addView(UiKit.text(this, (on ? "✔ " : "○ ") + s, 13, UiKit.sub(), false));
        box.addView(c);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(btn(on ? "关闭会员（真实切换）" : "开通 / 续期 SVIP8", UiKit.brand(), new View.OnClickListener() {
                @Override public void onClick(View v) {
                    r.setSetting("member", on ? "0" : "1");
                    YuelBus.get().post("member"); toast(on ? "已关闭会员" : "已开通 SVIP8");
                }
            }));
        }});
    }

    // ---------- 个性装扮：真实主题/图标/头像 ----------
    private void dress() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "当前图标：" + YuelIconSwitcher.label(x.getContext()), 14, UiKit.brand(), true));
            x.addView(btn("切换为" + (YuelIconSwitcher.isBlackGold(x.getContext()) ? "默认蓝紫" : "黑金专属图标"),
                UiKit.brand(), new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        YuelIconSwitcher.use(FeatureActivity.this, !YuelIconSwitcher.isBlackGold(FeatureActivity.this));
                        toast("图标已切换"); render();
                    }
                }));
        }});
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "头像样式（真实保存并应用到抽屉）", 15, UiKit.text(), true));
        LinearLayout line = new LinearLayout(this); line.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 6; i++) {
            final int v = i;
            FrameLayoutWrap f = new FrameLayoutWrap(this);
            f.avatar(UiKit.avatar(this, r.selfName().isEmpty() ? "Y" : r.selfName().substring(0, 1), v, 0));
            f.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    r.updateProfile(r.selfName(), r.setting("signature", ""), v);
                    YuelBus.get().post("profile"); toast("头像已切换");
                }
            });
            line.addView(f);
        }
        c.addView(line); box.addView(c);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(btn("夜间 / 日间切换", UiKit.green(), new View.OnClickListener() {
                @Override public void onClick(View v) {
                    boolean to = !UiKit.dark;
                    r.setSetting("night", to ? "1" : "0"); UiKit.dark = to;
                    androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(to
                        ? androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                        : androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO);
                    YuelBus.get().post("night"); recreate();
                }
            }));
        }});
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

    // ---------- 免流量：真实字节统计 ----------
    private void data() {
        YuelTransport t = YuelTransport.get();
        final YuelRepo r = YuelRepo.get(this);
        LinearLayout c = UiKit.card(this);
        c.addView(UiKit.text(this, "局域网流量（真实计数，不耗移动数据）", 15, UiKit.text(), true));
        c.addView(UiKit.text(this, "发送 " + t.packetsSent() + " 包 / " + t.bytesSent() + " B", 13, UiKit.sub(), false));
        c.addView(UiKit.text(this, "接收 " + t.packetsReceived() + " 包 / " + t.bytesReceived() + " B", 13, UiKit.sub(), false));
        c.addView(UiKit.text(this, "已发现对端 " + r.db().peers().size() + " 台", 13, UiKit.sub(), false));
        c.addView(UiKit.text(this, t.status(), 11, UiKit.sub(), false));
        c.addView(UiKit.text(this, YuelTransport.get().udpState().equals("监听中")
                ? "UDP 监听正常" : "UDP 监听重连中（自动恢复）", 11, UiKit.sub(), false));
        c.addView(UiKit.text(this, com.yuel.app.net.YuelBt.get().status(), 11, UiKit.sub(), false));
        box.addView(c);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(btn("立即刷新发现", UiKit.brand(), new View.OnClickListener() {
                @Override public void onClick(View v) { YuelTransport.get().sendHello(true, null); render(); }
            }));
        }});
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
        }});
        String[] ss = {"在线", "忙碌", "隐身", "请勿打扰", "Q我吧"};
        for (final String s : ss) row(s, new View.OnClickListener() {
            @Override public void onClick(View v) {
                r.setSetting("status", s); YuelTransport.get().sendHello(true, null);
                YuelBus.get().post("status"); toast("状态已设为 " + s + "，并广播给局域网对端");
            }
        });
    }
    private void city() {
        final YuelRepo r = YuelRepo.get(this);
        card(new Consumer<LinearLayout>() { @Override public void accept(LinearLayout x) {
            x.addView(UiKit.text(x.getContext(), "当前城市：" + r.setting("city", "桂平"), 15, UiKit.brand(), true));
        }});
        String[] cs = {"桂平", "贵港", "南宁", "广州", "深圳", "北京"};
        for (final String s : cs) row(s, new View.OnClickListener() {
            @Override public void onClick(View v) { r.setSetting("city", s); YuelBus.get().post("city"); toast("城市已设为 " + s); }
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
        c.addView(UiKit.text(this, com.yuel.app.net.YuelBt.get().status(), 11, UiKit.sub(), false));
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

    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }

    public static void open(Activity a, String f) {
        Intent i = new Intent(a, FeatureActivity.class); i.putExtra(KEY, f); a.startActivity(i);
    }
    public static void openForResult(Activity a, String f, int req) {
        Intent i = new Intent(a, FeatureActivity.class); i.putExtra(KEY, f); a.startActivityForResult(i, req);
    }
}
