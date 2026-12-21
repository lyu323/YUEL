package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecLifecycleContract;

/** 设置页：安全中心入口与基础项，按设计图的分组卡片形态重制。 */
public final class SettingsActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        YecLifecycleContract.onEnter(this);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout list = findViewById(R.id.settings_list);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 8), UiKit.dp(this, 14), UiKit.dp(this, 8));
        card.addView(UiKit.iconRow(this, "🛡️", "安全中心（YEC/1 与 YU盾）", 36,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        startActivity(new Intent(SettingsActivity.this, SecurityActivity.class));
                    }
                }));
        card.addView(UiKit.divider(this));
        card.addView(UiKit.iconRow(this, "🔔", "消息通知", 36, new View.OnClickListener() {
            @Override public void onClick(View v) { toast("消息通知已开启"); }
        }));
        card.addView(UiKit.divider(this));
        card.addView(UiKit.iconRow(this, "🎨", "主题", 36, new View.OnClickListener() {
            @Override public void onClick(View v) { toast("浅色主题（按设计图）"); }
        }));
        card.addView(UiKit.divider(this));
        card.addView(UiKit.iconRow(this, "ℹ️", "关于 YUEL", 36, new View.OnClickListener() {
            @Override public void onClick(View v) { toast("YUEL 1.0.0 · 全新项目"); }
        }));
        list.addView(card);
    }
    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
    }
}
