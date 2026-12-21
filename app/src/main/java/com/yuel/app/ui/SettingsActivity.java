package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelTransport;

/** 设置页：真实图标切换 / 夜间模式 / 资料修改 / 局域网状态 / 安全中心。 */
public final class SettingsActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        YecLifecycleContract.onEnter(this);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout list = findViewById(R.id.settings_list);
        final YuelRepo r = YuelRepo.get(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiKit.round(UiKit.surface(), 14));
        card.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 8), UiKit.dp(this, 14), UiKit.dp(this, 8));

        card.addView(UiKit.iconRow(this, "🖤", "切换 App 图标（当前：" + YuelIconSwitcher.label(this) + "）", 36,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        YuelIconSwitcher.use(SettingsActivity.this, !YuelIconSwitcher.isBlackGold(SettingsActivity.this));
                        toast("已切换为 " + YuelIconSwitcher.label(SettingsActivity.this) + "，桌面图标稍后刷新");
                        recreate();
                    }
                }));
        card.addView(UiKit.divider(this));
        card.addView(UiKit.iconRow(this, "🌙", "夜间模式（当前：" + (UiKit.dark ? "夜间" : "日间") + "）", 36,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean to = !UiKit.dark;
                        r.setSetting("night", to ? "1" : "0"); UiKit.dark = to;
                        AppCompatDelegate.setDefaultNightMode(to
                                ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
                        YuelBus.get().post("night"); recreate();
                    }
                }));
        card.addView(UiKit.divider(this));
        card.addView(UiKit.iconRow(this, "✎", "修改昵称 / 签名", 36, new View.OnClickListener() {
            @Override public void onClick(View v) { editProfile(); }
        }));
        card.addView(UiKit.divider(this));
        card.addView(UiKit.iconRow(this, "📶", "局域网状态", 36, new View.OnClickListener() {
            @Override public void onClick(View v) { toast(YuelTransport.get().status()); }
        }));
        card.addView(UiKit.divider(this));
        card.addView(UiKit.iconRow(this, "🛡️", "安全中心（YEC/1 与 YU盾）", 36, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, SecurityActivity.class)); }
        }));
        card.addView(UiKit.divider(this));
        card.addView(UiKit.iconRow(this, "ℹ️", "关于 YUEL 2.0.0", 36, new View.OnClickListener() {
            @Override public void onClick(View v) { toast("YUEL 2.0.0 · 真实数据 / 真实局域网 / 双图标"); }
        }));
        list.addView(card);
    }

    private void editProfile() {
        final YuelRepo r = YuelRepo.get(this);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 10), UiKit.dp(this, 20), 0);
        final EditText n = new EditText(this); n.setText(r.selfName()); n.setTextColor(UiKit.text());
        final EditText s = new EditText(this); s.setText(r.setting("signature", "")); s.setTextColor(UiKit.text());
        box.addView(n); box.addView(s);
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("修改资料（真实落库）")
                .setView(box).setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        r.setSetting("nickname", n.getText().toString().trim());
                        r.setSetting("signature", s.getText().toString().trim());
                        YuelBus.get().post("profile"); toast("已保存");
                    }
                }).setNegativeButton("取消", null).show();
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {} }
}
