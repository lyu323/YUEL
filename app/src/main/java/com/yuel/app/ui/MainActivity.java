package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;
import com.yuel.app.R;
import com.yuel.app.core.yec.YecLifecycleContract;

/** YUEL 主框架：单 Activity + 4 tab 页面（消息 / 联系人 / 动态 / 我），按设计图重制。 */
public final class MainActivity extends AppCompatActivity {
    private final View[] pages = new View[4];
    private FrameLayout content;
    private BottomNavigationView nav;
    private long lastBack = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        YecLifecycleContract.onEnter(this);
        content = findViewById(R.id.content);
        nav = findViewById(R.id.bottom_nav);
        nav.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override public boolean onNavigationItemSelected(MenuItem item) {
                int id = item.getItemId();
                int i = id == R.id.nav_messages ? 0 : id == R.id.nav_contacts ? 1
                        : id == R.id.nav_moments ? 2 : 3;
                show(i);
                return true;
            }
        });
        show(0);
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
            case 1: return buildContacts();
            case 2: return buildMoments();
            case 3: return buildMe();
            default: return buildMessages();
        }
    }

    private void header(View v, String title, boolean search, boolean add) {
        ((TextView) v.findViewById(R.id.page_title)).setText(title);
        ImageView s = v.findViewById(R.id.btn_search), a = v.findViewById(R.id.btn_add);
        if (!search) s.setVisibility(View.GONE);
        if (!add) a.setVisibility(View.GONE);
        s.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { toast("搜索"); }
        });
        a.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { toast("发起会话 / 添加好友"); }
        });
    }

    private void openChat(String peer) {
        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra("peer", peer);
        startActivity(i);
    }

    private View buildMessages() {
        View v = getLayoutInflater().inflate(R.layout.page_messages, content, false);
        header(v, "消息", true, true);
        LinearLayout list = v.findViewById(R.id.list);
        String[][] d = YuelData.CONVERSATIONS;
        for (int i = 0; i < d.length; i++) {
            final String name = d[i][0];
            LinearLayout row = UiKit.conversationRow(this, name, d[i][1], d[i][2],
                    Integer.parseInt(d[i][3]), Integer.parseInt(d[i][4]),
                    Integer.parseInt(d[i][5]), i % 3 == 0,
                    new View.OnClickListener() {
                        @Override public void onClick(View x) { openChat(name); }
                    });
            list.addView(row);
            if (i < d.length - 1) list.addView(UiKit.divider(this));
        }
        list.addView(UiKit.gap(this, 16));
        return v;
    }

    private View buildContacts() {
        View v = getLayoutInflater().inflate(R.layout.page_contacts, content, false);
        header(v, "联系人", true, false);
        LinearLayout list = v.findViewById(R.id.list);
        String[][] d = YuelData.CONTACTS;
        for (int i = 0; i < d.length; i++) {
            final String name = d[i][0];
            LinearLayout row = UiKit.conversationRow(this, name, "点击开始聊天", "",
                    Integer.parseInt(d[i][1]), Integer.parseInt(d[i][2]), 0, true,
                    new View.OnClickListener() {
                        @Override public void onClick(View x) { openChat(name); }
                    });
            row.setTag(name);
            list.addView(row);
            if (i < d.length - 1) list.addView(UiKit.divider(this));
        }
        LinearLayout az = v.findViewById(R.id.az_index);
        for (String s : YuelData.AZ) {
            final String letter = s;
            TextView t = UiKit.text(this, s, 11, UiKit.SUB, true);
            t.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 2), UiKit.dp(this, 4), UiKit.dp(this, 2));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) { toast("定位 " + letter); }
            });
            az.addView(t);
        }
        EditText search = v.findViewById(R.id.search);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                String q = e.toString().trim();
                int n = list.getChildCount();
                for (int i = 0; i < n; i++) {
                    View child = list.getChildAt(i);
                    Object tag = child.getTag();
                    if (tag == null) continue;
                    child.setVisibility(q.isEmpty() || tag.toString().contains(q)
                            ? View.VISIBLE : View.GONE);
                }
            }
        });
        return v;
    }

    private View buildMoments() {
        View v = getLayoutInflater().inflate(R.layout.page_moments, content, false);
        header(v, "动态", true, false);
        fillGroup(v.findViewById(R.id.group1), YuelData.MOMENTS_1);
        fillGroup(v.findViewById(R.id.group2), YuelData.MOMENTS_2);
        return v;
    }

    private void fillGroup(LinearLayout g, String[][] d) {
        for (int i = 0; i < d.length; i++) {
            final String name = d[i][1];
            g.addView(UiKit.iconRow(this, d[i][0], name, 36,
                    new View.OnClickListener() {
                        @Override public void onClick(View x) { toast("打开 " + name); }
                    }));
            if (i < d.length - 1) g.addView(UiKit.divider(this));
        }
    }

    private View buildMe() {
        View v = getLayoutInflater().inflate(R.layout.page_me, content, false);
        header(v, "我", false, false);
        LinearList(v);
        v.findViewById(R.id.btn_qr).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { toast("我的 YUEL 二维码"); }
        });
        return v;
    }

    private void LinearList(View v) {
        LinearLayout m = v.findViewById(R.id.menu_list);
        String[][] d = YuelData.ME_MENU;
        for (int i = 0; i < d.length; i++) {
            final String name = d[i][1];
            m.addView(UiKit.iconRow(this, d[i][0], name, 36, new View.OnClickListener() {
                @Override public void onClick(View x) {
                    if ("设置".equals(name)) startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                    else toast(name);
                }
            }));
            if (i < d.length - 1) m.addView(UiKit.divider(this));
        }
    }

    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
    }

    @Override public void onBackPressed() {
        long now = System.currentTimeMillis();
        if (now - lastBack < 2000L) { YecLifecycleContract.exit(this); return; }
        lastBack = now;
        toast("再按一次退出 YUEL");
    }
}
