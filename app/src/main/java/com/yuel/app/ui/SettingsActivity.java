package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelTransport;

/** 设置页（精简版）：只保留账号、外观、检索、链路与安全相关的必要项。 */
public final class SettingsActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        YecLifecycleContract.onEnter(this);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        final YuelRepo r = YuelRepo.get(this);
        LinearLayout list = findViewById(R.id.settings_list);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiKit.round(UiKit.surface(), 14));
        card.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 8), UiKit.dp(this, 14), UiKit.dp(this, 8));

        add(card, "切换 App 图标（当前：" + YuelIconSwitcher.label(this) + "）",
            R.drawable.ic_feat_settings, new View.OnClickListener() {
            @Override public void onClick(View v) {
                YuelIconSwitcher.use(SettingsActivity.this, !YuelIconSwitcher.isBlackGold(SettingsActivity.this));
                toast("已切换为 " + YuelIconSwitcher.label(SettingsActivity.this) + "，桌面图标稍后刷新");
                recreate();
            }
        });
        add(card, "夜间模式（当前：" + (UiKit.dark ? "夜间" : "日间") + "）",
            R.drawable.ic_feat_settings, new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean to = !UiKit.dark;
                r.setSetting("night", to ? "1" : "0"); UiKit.dark = to;
                AppCompatDelegate.setDefaultNightMode(to
                        ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
                YuelBus.get().post("night"); recreate();
            }
        });
        String[][] entries = {
            {"修改昵称 / 签名 / 头像", "qqshow"},
            {"在线状态", "status"},
            {"切换账号", "accounts"},
            {"全局搜索", "search"},
            {"扫码记录", "scans"},
            {"链路诊断", "diagnostics"},
        };
        for (final String[] e : entries) add(card, e[0], iconFor(e[0]), new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(SettingsActivity.this, e[1]); }
        });
        add(card, "局域网状态", R.drawable.ic_feat_search, new View.OnClickListener() {
            @Override public void onClick(View v) { toast(YuelTransport.get().status()); }
        });
        add(card, "蓝牙局域网通信（" + com.yuel.app.net.YuelBt.get().status() + "）",
            R.drawable.ic_feat_settings, new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.open(SettingsActivity.this, "diagnostics"); }
        });
        add(card, "安全中心（YEC/1 与 YU盾）", R.drawable.ic_feat_settings, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, SecurityActivity.class)); }
        });
        add(card, "关于 YUEL 2.6.0", R.drawable.ic_feat_settings, new View.OnClickListener() {
            @Override public void onClick(View v) { toast("YUEL 2.6.0 · 双链路 / 透明图标 / 扫码与钱包系统"); }
        });
        list.addView(card);
    }
    private int iconFor(String name) {
        int i = YuelIcons.of(name);
        return i != 0 ? i : R.drawable.ic_feat_settings;
    }
    /** 统一使用透明主体图标，不再出现 emoji 方块底 */
    private void add(LinearLayout c, String name, int icon, View.OnClickListener l) {
        c.addView(UiKit.iconRowIcon(this, icon, name, 34, l));
        c.addView(UiKit.divider(this));
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
