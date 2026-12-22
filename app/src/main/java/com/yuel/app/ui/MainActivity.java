package com.yuel.app.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;
import com.yuel.app.R;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelTransport;

import java.util.List;

/** YUEL 2.9.1 主框架：侧滑抽屉 + 4 tab/加号菜单，无演示数据，全部绑定真实 DB 与网络。 */
public final class MainActivity extends AppCompatActivity implements YuelBus.Listener {
    private View[] pages = new View[4];
    private FrameLayout content;
    private DrawerLayout drawer;
    private BottomNavigationView nav;
    private int current = 0;
    private long lastBack = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        YecLifecycleContract.onEnter(this);
        content = findViewById(R.id.content);
        drawer = findViewById(R.id.drawer);
        nav = findViewById(R.id.bottom_nav);
        nav.setItemIconTintList(null); // 动态项使用图7彩色图标，不做统一染色
        final int[] tabIds = {R.id.nav_messages, R.id.nav_channels, R.id.nav_contacts, R.id.nav_moments};
        nav.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override public boolean onNavigationItemSelected(MenuItem item) {
                int id = item.getItemId();
                current = id == tabIds[0] ? 0 : id == tabIds[1] ? 1 : id == tabIds[2] ? 2 : 3;
                show(current);
                tintNav(id);
                return true;
            }
        });
        findViewById(R.id.btn_avatar).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { drawer.openDrawer(GravityCompat.START); }
        });
        findViewById(R.id.btn_plus).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { plusMenu(v); }
        });
        buildDrawer();
        updateHeader();
        show(0);
        tintNav(tabIds[0]);
        YuelBus.get().register(this);
        java.util.List<String> need = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (Build.VERSION.SDK_INT >= 31
                && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (!need.isEmpty())
            ActivityCompat.requestPermissions(this, need.toArray(new String[0]), 93);
    }

    @Override protected void onResume() {
        super.onResume();
        // 回到前台必定唤醒链路并立即补发，修复"上线了也收不到"
        try { com.yuel.app.net.YuelService.ensure(this); } catch (Throwable ignored) {}
        try { YuelRepo.get(this).wakeLink(); } catch (Throwable ignored) {}
        try { buildDrawer(); } catch (Throwable ignored) {}
    }

    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        super.onRequestPermissionsResult(r, p, g);
        if (r == 93 && g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) {
            try { com.yuel.app.net.YuelBt.get().start(this); } catch (Throwable ignored) {}
        }
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }

    @Override public void onDataChanged(String reason) {
        pages = new View[4];
        updateHeader();
        if ("night".equals(reason) || "profile".equals(reason) || "account".equals(reason)
                || "member".equals(reason) || "city".equals(reason) || "dress".equals(reason)) {
            YuelBus.get().unregister(this); recreate(); return;
        }
        show(current);
    }

    /** 消息/联系人/动态使用透明主体艺术图标（彩色选中 / 灰度未选中），频道矢量按选中态染色 */
    private void tintNav(int selectedId) {
        setArt(R.id.nav_messages, R.drawable.ic_tab_message_art, R.drawable.ic_tab_message_art_off, selectedId);
        setArt(R.id.nav_contacts, R.drawable.ic_tab_contact_art, R.drawable.ic_tab_contact_art_off, selectedId);
        setArt(R.id.nav_moments, R.drawable.ic_tab_moment_art, R.drawable.ic_tab_moment_art_off, selectedId);
        Drawable d = ContextCompat.getDrawable(this, R.drawable.ic_tab_channel);
        if (d != null) {
            d = DrawableCompat.wrap(d).mutate();
            DrawableCompat.setTint(d, selectedId == R.id.nav_channels ? UiKit.brand() : 0xFF8A909C);
            nav.getMenu().findItem(R.id.nav_channels).setIcon(d);
        }
    }
    private void setArt(int itemId, int on, int off, int selectedId) {
        nav.getMenu().findItem(itemId).setIcon(selectedId == itemId ? on : off);
    }

    private void updateHeader() {
        YuelRepo r = YuelRepo.get(this);
        ((TextView) findViewById(R.id.head_name)).setText(r.selfName());
        String state = "离线";
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            if (ni != null && ni.isConnected())
                state = ni.getType() == ConnectivityManager.TYPE_WIFI ? "在线 - WiFi" : "在线 - 移动网络";
        } catch (Throwable ignored) {}
        ((TextView) findViewById(R.id.head_state)).setText(state);
    }

    private void show(int i) {
        if (pages[i] == null) pages[i] = build(i);
        content.removeAllViews();
        content.addView(pages[i], new FrameLayout.LayoutParams(-1, -1));
        if (nav.getSelectedItemId() != nav.getMenu().getItem(i).getItemId())
            nav.getMenu().getItem(i).setChecked(true);
    }
    private View build(int i) {
        switch (i) {
            case 1: return buildChannels();
            case 2: return buildContacts();
            case 3: return buildMoments();
            default: return buildMessages();
        }
    }
    private void openChat(String convId) {
        Intent i = new Intent(this, ChatActivity.class); i.putExtra("conv", convId); startActivity(i);
    }

    /** 干净的空状态：直接给出真实功能入口，不留演示内容 */
    private LinearLayout empty(String text, String btnText, View.OnClickListener l) {
        LinearLayout e = new LinearLayout(this);
        e.setOrientation(LinearLayout.VERTICAL); e.setGravity(Gravity.CENTER_HORIZONTAL);
        e.setPadding(UiKit.dp(this, 24), UiKit.dp(this, 56), UiKit.dp(this, 24), UiKit.dp(this, 24));
        TextView t = UiKit.text(this, text, 14, UiKit.sub(), false); t.setGravity(Gravity.CENTER);
        e.addView(t);
        TextView b = UiKit.button(this, btnText, UiKit.brand());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = UiKit.dp(this, 14); b.setLayoutParams(p);
        b.setOnClickListener(l); e.addView(b);
        return e;
    }

    private View buildMessages() {
        View v = getLayoutInflater().inflate(R.layout.page_messages, content, false);
        final LinearLayout list = v.findViewById(R.id.list);
        fillConvs(list, YuelRepo.get(this).db().convs(0));
        EditText s = v.findViewById(R.id.search);
        s.setCompoundDrawables(UiKit.smallIcon(this, R.drawable.ic_feat_search, 16), null, null, null);
        s.setCompoundDrawablePadding(UiKit.dp(this, 6));
        s.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence x, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                String q = e.toString().trim();
                list.removeAllViews();
                List<YuelModels.Conv> r = new java.util.ArrayList<>();
                for (YuelModels.Conv x : YuelRepo.get(MainActivity.this).db().convs(0))
                    if (q.isEmpty() || x.name.contains(q) || (x.summary != null && x.summary.contains(q))) r.add(x);
                fillConvs(list, r);
            }
        });
        return v;
    }
    private void fillConvs(LinearLayout list, List<YuelModels.Conv> cs) {
        for (int i = 0; i < cs.size(); i++) {
            final YuelModels.Conv x = cs.get(i);
            list.addView(UiKit.conversationRow(this, x, new View.OnClickListener() {
                @Override public void onClick(View v) { openChat(x.id); }
            }));
            if (i < cs.size() - 1) list.addView(UiKit.divider(this));
        }
        if (cs.isEmpty()) list.addView(empty("暂无会话，添加好友或创建群聊后即可收发消息", "加好友 / 群",
            new View.OnClickListener() {
                @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, AddFriendActivity.class)); }
            }));
        list.addView(UiKit.gap(this, 16));
    }

    private View buildChannels() {
        View v = getLayoutInflater().inflate(R.layout.page_channels, content, false);
        LinearLayout list = v.findViewById(R.id.list);
        List<YuelModels.Conv> cs = YuelRepo.get(this).db().convs(2);
        for (int i = 0; i < cs.size(); i++) {
            final YuelModels.Conv x = cs.get(i);
            list.addView(UiKit.conversationRow(this, x, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Intent it = new Intent(MainActivity.this, ChannelActivity.class);
                    it.putExtra("conv", x.id); startActivity(it);
                }
            }));
            if (i < cs.size() - 1) list.addView(UiKit.divider(this));
        }
        if (cs.isEmpty()) list.addView(empty("暂无频道，创建一个即可开始广播消息", "创建频道",
            new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Intent i = new Intent(MainActivity.this, CreateActivity.class);
                    i.putExtra("kind", 2); startActivity(i);
                }
            }));
        list.addView(UiKit.gap(this, 16));
        return v;
    }

    private View buildContacts() {
        View v = getLayoutInflater().inflate(R.layout.page_contacts, content, false);
        final LinearLayout list = v.findViewById(R.id.list);
        EditText search = v.findViewById(R.id.search);
        search.setCompoundDrawables(UiKit.smallIcon(this, R.drawable.ic_feat_search, 16), null, null, null);
        search.setCompoundDrawablePadding(UiKit.dp(this, 6));
        LinearLayout az = v.findViewById(R.id.az_index);
        renderContacts(list, "");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence x, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) { renderContacts(list, e.toString().trim()); }
        });
        String[] azs = {"A","B","C","D","I","L","Q","T","W","Z"};
        for (final String letter : azs) {
            TextView t = UiKit.text(this, letter, 11, UiKit.sub(), true);
            t.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 2), UiKit.dp(this, 4), UiKit.dp(this, 2));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) { FeatureActivity.open(MainActivity.this, "search"); }
            });
            az.addView(t);
        }
        return v;
    }
    private void renderContacts(LinearLayout list, String q) {
        list.removeAllViews();
        List<YuelModels.Contact> cs = YuelRepo.get(this).db().contacts(q);
        for (int i = 0; i < cs.size(); i++) {
            final YuelModels.Contact x = cs.get(i);
            LinearLayout row = UiKit.conversationRow(this, x.name, x.online == 1 ? "在线" : "离线", x.letter,
                    x.avatar, x.online, 0, true, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            openChat(YuelRepo.get(MainActivity.this).findOrCreateConv(x.id, x.name, 0));
                        }
                    });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("联系人 " + x.name)
                        .setItems(new String[]{"发消息", "删除联系人"}, new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(android.content.DialogInterface d, int w) {
                                YuelRepo repo = YuelRepo.get(MainActivity.this);
                                if (w == 0) openChat(repo.findOrCreateConv(x.id, x.name, 0));
                                else { repo.deleteContact(x.id); renderContacts(list, ""); toast("已删除联系人"); }
                            }
                        }).show();
                    return true;
                }
            });
            list.addView(row);
            if (i < cs.size() - 1) list.addView(UiKit.divider(this));
        }
        if (cs.isEmpty()) list.addView(empty("暂无联系人，添加局域网好友或扫描名片", "添加好友",
            new View.OnClickListener() {
                @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, AddFriendActivity.class)); }
            }));
    }

    private View buildMoments() {
        View v = getLayoutInflater().inflate(R.layout.page_moments, content, false);
        // 删除 emoji 占位行，换成 8 个真实功能快捷入口（使用裁剪图标）
        fillFeatureGroup(v.findViewById(R.id.group1),
            new String[]{"相册","收藏","扫一扫","搜索"});
        fillFeatureGroup(v.findViewById(R.id.group2),
            new String[]{"卡包","表情","钱包","设置"});
        LinearLayout ml = v.findViewById(R.id.moment_list);
        List<YuelModels.Moment> ms = YuelRepo.get(this).db().moments();
        for (final YuelModels.Moment m : ms) {
            LinearLayout c = UiKit.card(this);
            c.addView(UiKit.text(this, m.author, 14, UiKit.brand(), true));
            TextView t = UiKit.text(this, m.text, 15, UiKit.text(), false);
            t.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 6)); c.addView(t);
            final TextView like = UiKit.text(this, "赞 " + m.likes + "  ·  点赞", 12, UiKit.sub(), false);
            like.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) { YuelRepo.get(MainActivity.this).likeMoment(m.id); }
            });
            c.addView(like); ml.addView(c);
        }
        if (ms.isEmpty()) ml.addView(empty("暂无动态，发布第一条", "发布动态", new View.OnClickListener() {
            @Override public void onClick(View x) { publishMoment(); }
        }));
        v.findViewById(R.id.btn_publish).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { publishMoment(); }
        });
        return v;
    }
    private void fillFeatureGroup(LinearLayout g, String[] names) {
        for (int i = 0; i < names.length; i++) {
            final String n = names[i];
            g.addView(UiKit.iconRowIcon(this, YuelIcons.of(n), n, 36, new View.OnClickListener() {
                @Override public void onClick(View x) { onFeatureEntry(n); }
            }));
            if (i < names.length - 1) g.addView(UiKit.divider(this));
        }
    }
    private void onFeatureEntry(String n) {
        switch (n) {
            case "扫一扫": startActivity(new Intent(this, ScanActivity.class)); break;
            case "搜索": FeatureActivity.open(this, "search"); break;
            case "相册": FeatureActivity.open(this, "album"); break;
            case "收藏": FeatureActivity.open(this, "favorites"); break;
            case "卡包": FeatureActivity.open(this, "cards"); break;
            case "表情": FeatureActivity.open(this, "emoji"); break;
            case "钱包": startActivity(new Intent(this, WalletActivity.class)); break;
            case "账号安全中心": startActivity(new Intent(this, SecurityActivity.class)); break;
            case "设置": startActivity(new Intent(this, SettingsActivity.class)); break;
            case "创建群聊": case "创建频道": case "加好友/群": case "传文件": case "收付款":
                plusMenu(findViewById(R.id.btn_plus)); break;
            case "文件": startActivity(new Intent(this, FilesActivity.class)); break;
            case "会员中心": FeatureActivity.open(this, "member"); break;
            case "个性装扮": FeatureActivity.open(this, "dress"); break;
            default: FeatureActivity.open(this, "diagnostics"); break;
        }
    }
    private void publishMoment() {
        final EditText e = new EditText(this);
        e.setHint("说点什么…"); e.setTextColor(UiKit.text());
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("发布动态（真实落库）").setView(e)
            .setPositiveButton("发布", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    YuelRepo.get(MainActivity.this).addMoment(e.getText().toString());
                }
            }).setNegativeButton("取消", null).show();
    }

    /** 加号菜单 6 项全部接真实功能，图标统一为透明主体素材 */
    private void plusMenu(View anchor) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(UiKit.round(UiKit.surface(), 14));
        box.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 8));
        String[] names = {"创建群聊", "创建频道", "加好友/群", "扫一扫", "传文件", "收付款"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout row = UiKit.iconRowIcon(this, plusIcon(names[i]), names[i], 32,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { onPlus(idx); }
                    });
            row.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 6), UiKit.dp(this, 8), UiKit.dp(this, 6));
            box.addView(row);
        }
        PopupWindow p = new PopupWindow(box, UiKit.dp(this, 220), LinearLayout.LayoutParams.WRAP_CONTENT, true);
        p.setBackgroundDrawable(UiKit.round(UiKit.surface(), 14));
        p.setElevation(UiKit.dp(this, 8));
        p.showAsDropDown(anchor, -UiKit.dp(this, 192), 0);
    }
    private int plusIcon(String n) {
        if ("创建频道".equals(n)) return R.drawable.ic_tab_channel;
        if ("创建群聊".equals(n) || "加好友/群".equals(n)) return R.drawable.ic_tab_contact_art;
        if ("扫一扫".equals(n)) return R.drawable.ic_feat_scan;
        if ("传文件".equals(n)) return R.drawable.ic_feat_cards;
        return R.drawable.ic_feat_wallet;
    }
    private void onPlus(int i) {
        switch (i) {
            case 0: case 1:
                Intent c = new Intent(this, CreateActivity.class);
                c.putExtra("kind", i == 0 ? 1 : 2); startActivity(c); break;
            case 2: startActivity(new Intent(this, AddFriendActivity.class)); break;
            case 3: startActivity(new Intent(this, ScanActivity.class)); break;
            case 4: startActivity(new Intent(this, TransferActivity.class)); break;
            default: startActivity(new Intent(this, WalletActivity.class)); break;
        }
    }

    /** 抽屉个人区（2.7.0 对齐参考图）：淡绿渐变上直接放头像/昵称/签名，
     *  冗余的状态胶囊、关闭 X、二维码与标签 chips 全部删除；功能列表图标保持原样。 */
    private void buildDrawer() {
        final YuelRepo r = YuelRepo.get(this);
        com.yuel.app.core.yec.YecStabilityGuard.guardUi(findViewById(R.id.drawer_profile),
            new Runnable() { @Override public void run() { drawProfile(r); } });
        LinearLayout menu = findViewById(R.id.drawer_menu);
        menu.removeAllViews();
        String[] names = {"相册","收藏","文件","钱包","会员中心","个性装扮","账号安全中心","设置"};
        for (int i = 0; i < names.length; i++) {
            final String n = names[i];
            // 功能 UI 图标不变：继续使用原有彩色裁剪图标
            LinearLayout row = UiKit.iconRowIcon(this, YuelIcons.of(n), n, 26,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { onDrawerItem(n); }
                    });
            row.setMinimumHeight(UiKit.dp(this, 54));
            menu.addView(row);
            if (i < names.length - 1) menu.addView(UiKit.divider(this));
        }
        ((TextView) findViewById(R.id.btn_city)).setText("☀ " + r.setting("city", "桂平"));
        findViewById(R.id.btn_night).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean to = !UiKit.dark;
                r.setSetting("night", to ? "1" : "0"); UiKit.dark = to;
                AppCompatDelegate.setDefaultNightMode(to
                        ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
                YuelBus.get().post("night"); recreate();
            }
        });
        findViewById(R.id.btn_city).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(MainActivity.this, "city"); }
        });
    }
    private void drawProfile(final YuelRepo r) {
        FrameLayout host = findViewById(R.id.drawer_profile);
        host.removeAllViews();
        LinearLayout p = new LinearLayout(this); p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(UiKit.dp(this, 22), UiKit.dp(this, 12), UiKit.dp(this, 20), 0);
        // 头像行：淡青灰圆头像 + 绿点 + 黑色昵称 + 签名 + 切换账号胶囊
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout av = new FrameLayout(this);
        av.setLayoutParams(new LinearLayout.LayoutParams(UiKit.dp(this, 74), UiKit.dp(this, 74)));
        GradientDrawable circle = new GradientDrawable(); circle.setColor(0xFFC6DDD6);
        circle.setCornerRadius(UiKit.dp(this, 37)); av.setBackground(circle);
        String letter = r.selfName().isEmpty() ? "Y" : r.selfName().substring(0, 1);
        TextView lt = UiKit.text(this, letter, 30, 0xFFFFFFFF, true); lt.setGravity(Gravity.CENTER);
        av.addView(lt, new FrameLayout.LayoutParams(-1, -1));
        View dot = new View(this); dot.setBackgroundResource(R.drawable.bg_dot_green);
        FrameLayout.LayoutParams dp2 = new FrameLayout.LayoutParams(UiKit.dp(this, 14), UiKit.dp(this, 14));
        dp2.gravity = Gravity.END | Gravity.BOTTOM; av.addView(dot, dp2);
        GradientDrawable frame = YuelDress.frame(this);
        if (frame != null) { View ring = new View(this); ring.setBackground(frame);
            av.addView(ring, new FrameLayout.LayoutParams(-1, -1)); }
        if (YuelDress.hasPendant(this)) {
            TextView paw = UiKit.text(this, "🐾", 16, 0xFFFFFFFF, false);
            paw.setGravity(Gravity.CENTER); paw.setBackground(UiKit.round(YuelDress.accent(this), 999));
            FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(UiKit.dp(this, 24), UiKit.dp(this, 24));
            pp.gravity = Gravity.END | Gravity.BOTTOM; av.addView(paw, pp);
        }
        top.addView(av);
        LinearLayout mid = new LinearLayout(this); mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
        mp.leftMargin = UiKit.dp(this, 16); mid.setLayoutParams(mp);
        mid.addView(UiKit.text(this, r.selfName().isEmpty() ? "YUEL" : r.selfName(), 27, 0xFF1A1C22, true));
        String sig = r.setting("signature", "");
        TextView sign = UiKit.text(this, sig.isEmpty() ? "点击设置个性签名" : sig, 14, 0xFF6B7280, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = UiKit.dp(this, 6); sign.setLayoutParams(sp);
        sign.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(MainActivity.this, "qqshow"); }
        });
        mid.addView(sign);
        top.addView(mid);
        TextView sw = UiKit.text(this, "切换账号", 12, 0xFF5A6472, false);
        GradientDrawable swd = new GradientDrawable(); swd.setColor(0x88FFFFFF);
        swd.setCornerRadius(UiKit.dp(this, 999));
        swd.setStroke(Math.max(1, UiKit.dp(this, 1)), 0x22000000);
        sw.setBackground(swd);
        sw.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 7), UiKit.dp(this, 12), UiKit.dp(this, 7));
        sw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(MainActivity.this, "accounts"); }
        });
        top.addView(sw);
        p.addView(top);
        p.addView(UiKit.text(this, ("1".equals(r.setting("member", "0")) ? "SVIP8 · 会员" : "普通用户")
                        + " · " + YuelDress.label(this),
                13, 0xFF6B7280, false), new LinearLayout.LayoutParams(-2, -2));
        ((TextView) p.getChildAt(1)).setPadding(0, UiKit.dp(this, 18), 0, UiKit.dp(this, 16));
        View sep = new View(this); sep.setBackgroundColor(0x22000000);
        p.addView(sep, new LinearLayout.LayoutParams(-1, Math.max(1, UiKit.dp(this, 1))));
        // 互动数据 + 创建QQ秀
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL); bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(0, UiKit.dp(this, 14), 0, UiKit.dp(this, 4));
        TextView it = UiKit.text(this, interactionText(r), 14, 0xFF1A1C22, false);
        it.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); bottom.addView(it);
        TextView make = UiKit.text(this, "创建QQ秀", 12, 0xFF5A6472, false);
        GradientDrawable md = new GradientDrawable(); md.setColor(0x88FFFFFF);
        md.setCornerRadius(UiKit.dp(this, 999));
        md.setStroke(Math.max(1, UiKit.dp(this, 1)), 0x22000000);
        make.setBackground(md);
        make.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 7), UiKit.dp(this, 14), UiKit.dp(this, 7));
        make.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(MainActivity.this, "qqshow"); }
        });
        bottom.addView(make); p.addView(bottom);
        host.addView(p, new FrameLayout.LayoutParams(-1, -2));
    }
    private String interactionText(YuelRepo r) {
        android.database.Cursor c = r.db().raw(
            "SELECT (SELECT COUNT(*) FROM messages), (SELECT COALESCE(SUM(likes),0) FROM moments),"
                + " (SELECT COALESCE(SUM(badge),0) FROM conversations)", null);
        String s = "0条互动 · 赞0";
        try { if (c.moveToFirst()) s = c.getInt(0) + "条互动 · 赞" + c.getInt(1)
                + (c.getInt(2) > 0 ? " · 未读" + c.getInt(2) : ""); }
        finally { c.close(); }
        return s;
    }
    private void onDrawerItem(String n) {
        switch (n) {
            case "钱包": startActivity(new Intent(this, WalletActivity.class)); break;
            case "文件": startActivity(new Intent(this, FilesActivity.class)); break;
            case "相册": FeatureActivity.open(this, "album"); break;
            case "收藏": FeatureActivity.open(this, "favorites"); break;
            case "会员中心": FeatureActivity.open(this, "member"); break;
            case "个性装扮": FeatureActivity.open(this, "dress"); break;
            case "账号安全中心": startActivity(new Intent(this, SecurityActivity.class)); break;
            case "设置": startActivity(new Intent(this, SettingsActivity.class)); break;
            case "扫一扫": startActivity(new Intent(this, ScanActivity.class)); break;
            case "搜索": FeatureActivity.open(this, "search"); break;
            case "表情": FeatureActivity.open(this, "emoji"); break;
            case "卡包": FeatureActivity.open(this, "cards"); break;
            case "文件": case "相册": case "会员中心": case "个性装扮": case "账号安全中心":
                onFeatureEntry(n); break;
            default: FeatureActivity.open(this, "diagnostics"); break;
        }
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }

    @Override public void onBackPressed() {
        if (drawer.isDrawerOpen(GravityCompat.START)) { drawer.closeDrawer(GravityCompat.START); return; }
        long now = System.currentTimeMillis();
        if (now - lastBack < 2000L) { YecLifecycleContract.exit(this); return; }
        lastBack = now; toast("再按一次退出 YUEL");
    }
}
