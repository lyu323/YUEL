package com.yuel.app.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecCrypto;
import com.yuel.app.core.yec.YecLifecycleContract;

/** 聊天页：左白右蓝气泡、图片/语音气泡；发送走 YEC/1 真实加解密闭环。 */
public final class ChatActivity extends AppCompatActivity {
    private LinearLayout msgList;
    private ScrollView scroll;
    private EditText input;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_chat);
        YecLifecycleContract.onEnter(this);
        String peer = getIntent().getStringExtra("peer");
        if (peer == null || peer.isEmpty()) peer = "好友";
        ((TextView) findViewById(R.id.chat_title)).setText(peer);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        msgList = findViewById(R.id.msg_list);
        scroll = findViewById(R.id.msg_scroll);
        input = findViewById(R.id.input);

        add(false, 0, "在吗", 1);
        add(true, 0, "在的，怎么了", 0);
        add(false, 0, "晚上一起看下新版本", 1);
        add(false, 1, "", 1);
        add(false, 0, "这是刚整理的资料", 1);
        add(true, 2, "12″", 0);
        add(true, 2, "8″", 0);

        findViewById(R.id.btn_send).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = input.getText().toString().trim();
                if (s.isEmpty()) { toast("输入点内容吧"); return; }
                // YEC/1 加密闭环：明文 → AES-256-GCM 封装 → 防重放 → 解封后上屏
                String back = YecCrypto.loopback(ChatActivity.this, s);
                if (back == null) { toast("YEC 封装失败，已拒绝发送"); return; }
                add(true, 0, back, 0);
                input.setText("");
                scroll.post(new Runnable() {
                    @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
                });
            }
        });
    }

    private void add(boolean mine, int type, String s, int variant) {
        msgList.addView(UiKit.bubble(this, mine, type, s, variant));
    }
    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
    }
}
