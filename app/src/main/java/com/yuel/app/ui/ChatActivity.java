package com.yuel.app.ui;

import android.content.Intent;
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
        YuelRepo.setActiveConv(convId);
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
        View emoji = findViewById(R.id.btn_emoji);
        if (emoji != null) emoji.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { FeatureActivity.openForResult(ChatActivity.this, "emoji", 77); }
        });
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 77 && res == RESULT_OK && data != null) {
            String e = data.getStringExtra("emoji");
            if (e != null) input.setText(input.getText().toString() + e);
        }
    }
    @Override protected void onResume() {
        super.onResume();
        YuelRepo.setActiveConv(convId);
        YuelRepo.get(this).clearBadge(convId); // 已读即清红标，并广播刷新会话列表
    }
    @Override protected void onPause() { YuelRepo.setActiveConv(""); super.onPause(); }
    @Override protected void onDestroy() { YuelRepo.setActiveConv(""); YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { render(); }

    protected void render() {
        if (msgList == null) return;
        msgList.removeAllViews();
        for (final YuelModels.Message m : YuelRepo.get(this).db().messages(convId)) {
            LinearLayout row = UiKit.bubble(this, m.mine == 1, m.type, m.body, 1, m.delivered == 1);
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    new androidx.appcompat.app.AlertDialog.Builder(ChatActivity.this)
                        .setTitle("消息操作")
                        .setItems(new String[]{"加入收藏", "转发到会话", "删除消息"},
                            new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    YuelRepo r = YuelRepo.get(ChatActivity.this);
                                    if (w == 0) { r.favoriteMessage(m.id); toast("已加入收藏"); }
                                    else if (w == 1) forward(m.body);
                                    else { r.db().exec("DELETE FROM messages WHERE id=?", m.id); render(); toast("已删除"); }
                                }
                            }).show();
                    return true;
                }
            });
            msgList.addView(row);
        }
        scroll.post(new Runnable() {
            @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
        });
    }
    private void forward(final String body) {
        final java.util.List<YuelModels.Conv> cs = YuelRepo.get(this).db().convs(0);
        String[] names = new String[cs.size()];
        for (int i = 0; i < cs.size(); i++) names[i] = cs.get(i).name;
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("转发到")
            .setItems(names, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int w) {
                    YuelRepo.get(ChatActivity.this).send(cs.get(w).id, body, 0);
                    toast("已转发");
                }
            }).show();
    }
    protected void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
    }
}
