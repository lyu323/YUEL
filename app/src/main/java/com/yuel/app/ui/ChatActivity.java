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
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;

/** 真实聊天页：消息全部来自 SQLite，发送走 YEC 加密 + 局域网 UDP。 */
public class ChatActivity extends AppCompatActivity implements YuelBus.Listener {
    protected String convId;
    private LinearLayout msgList;
    private ScrollView scroll;
    private EditText input;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_chat);
        YecLifecycleContract.onEnter(this);
        convId = getIntent().getStringExtra("conv");
        if (convId == null) convId = "";
        YuelRepo.get(this).clearBadge(convId);
        YuelModels.Conv c = YuelRepo.get(this).conv(convId);
        ((TextView) findViewById(R.id.chat_title)).setText(c == null ? "会话" : c.name);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        msgList = findViewById(R.id.msg_list);
        scroll = findViewById(R.id.msg_scroll);
        input = findViewById(R.id.input);
        findViewById(R.id.btn_send).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = input.getText().toString().trim();
                if (s.isEmpty()) { toast("输入点内容吧"); return; }
                boolean ok = YuelRepo.get(ChatActivity.this).sendText(convId, s);
                if (!ok) { toast("YEC 封装/发送失败，已拒绝"); return; }
                input.setText("");
                render();
            }
        });
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { render(); }

    protected void render() {
        if (msgList == null) return;
        msgList.removeAllViews();
        for (YuelModels.Message m : YuelRepo.get(this).db().messages(convId))
            msgList.addView(UiKit.bubble(this, m.mine == 1, m.type, m.body, 1));
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        });
    }
    protected void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
    }
}
