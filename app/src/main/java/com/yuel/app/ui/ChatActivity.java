package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.R;
import com.yuel.app.core.yec.YecLifecycleContract;
import com.yuel.app.core.yec.YecStabilityGuard;
import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 聊天页（2.6.0 重制）：消息来自 SQLite，发送走 YEC 加密 + WiFi/蓝牙双链路；含时间分隔与真实会话操作。 */
public class ChatActivity extends AppCompatActivity implements YuelBus.Listener {
    protected String convId;
    private LinearLayout msgList;
    private ScrollView scroll;
    private EditText input;
    private TextView state;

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
        state = (TextView) findViewById(R.id.chat_state);
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        findViewById(R.id.btn_more).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { more(); }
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
        View plus = findViewById(R.id.btn_plus);
        if (plus != null) plus.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { plusMenu(); }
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
        if (req == 78 && res == RESULT_OK && data != null && data.getData() != null) {
            sendPickedImage(data.getData());
        }
        if (req == 77 && res == RESULT_OK && data != null) {
            String e = data.getStringExtra("emoji");
            if (e != null) input.setText(input.getText().toString() + e);
        }
    }
    @Override protected void onResume() {
        super.onResume();
        YuelRepo.setActiveConv(convId);
        YuelRepo.get(this).clearBadge(convId); // 已读即清红标，并广播刷新会话列表
        updateState();
    }
    @Override protected void onPause() { YuelRepo.setActiveConv(""); super.onPause(); }
    @Override protected void onDestroy() { YuelRepo.setActiveConv(""); YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { render(); }

    /** 顶部状态：按局域网对端/联系人在线状态真实显示 */
    private void updateState() {
        if (state == null) return;
        YuelRepo r = YuelRepo.get(this);
        YuelModels.Conv cv = r.conv(convId);
        String pid = cv == null ? "" : (cv.peerId == null ? "" : cv.peerId);
        boolean found = false;
        for (YuelModels.Peer p : r.db().peers()) if (p.id.equals(pid)) found = true;
        state.setText(found ? "在线 · 局域网可达" : cv != null && cv.kind == 2 ? "频道广播中" : "等待对方上线");
        state.setTextColor(found ? 0xFF07C160 : UiKit.sub());
    }

    protected void render() {
        if (msgList == null) return;
        YecStabilityGuard.guardUi(msgList, new Runnable() {
            @Override public void run() { drawMessages(); }
        });
    }
    private void drawMessages() {
        msgList.removeAllViews();
        updateState();
        final java.util.List<YuelModels.Message> ms = YuelRepo.get(this).db().messages(convId);
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
        long prev = 0;
        for (final YuelModels.Message m : ms) {
            // 间隔超过 5 分钟（或首条）插入居中时间分隔，聊天层次更清楚
            if (prev == 0 || m.ts - prev > 5 * 60 * 1000L) {
                TextView sep = UiKit.text(this, f.format(new Date(m.ts)), 11, UiKit.sub(), false);
                sep.setGravity(Gravity.CENTER);
                android.graphics.drawable.GradientDrawable sd = UiKit.round(UiKit.surface2(), 999);
                sep.setBackground(sd);
                sep.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 4), UiKit.dp(this, 10), UiKit.dp(this, 4));
                LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-2, -2);
                sp2.gravity = Gravity.CENTER_HORIZONTAL;
                sp2.topMargin = UiKit.dp(this, 8); sp2.bottomMargin = UiKit.dp(this, 8);
                sep.setLayoutParams(sp2);
                msgList.addView(sep);
            }
            prev = m.ts;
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

    /** 输入栏 + 号：图片 / 文件 / 二维码 / 会话信息，全部接真实能力 */
    private void plusMenu() {
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("更多")
            .setItems(new String[]{"发送图片", "发送文件（局域网 TCP）", "我的二维码", "会话信息"},
                new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) pickImage();
                        else if (w == 1) startActivity(new Intent(ChatActivity.this, TransferActivity.class));
                        else if (w == 2) startActivity(new Intent(ChatActivity.this, QrActivity.class));
                        else more();
                    }
                }).show();
    }
    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "选择图片"), 78);
    }
    /** 图片落到私有目录后按既有 YEC 图片消息协议发送（缩略图来自真实文件） */
    private void sendPickedImage(android.net.Uri u) {
        try {
            java.io.File dir = new java.io.File(getFilesDir(), "yuel_images");
            if (!dir.exists()) dir.mkdirs();
            String name = "img_" + System.currentTimeMillis() + ".jpg";
            java.io.File out = new java.io.File(dir, name);
            java.io.InputStream in = getContentResolver().openInputStream(u);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) fo.write(b, 0, n);
            fo.close(); in.close();
            YuelRepo.get(this).send(convId, "🖼 " + name + " | " + out.getAbsolutePath(), 1);
            toast("图片消息已通过 YEC 加密发送"); render();
        } catch (Throwable t) { toast("发送图片失败"); }
    }

    /** 会话操作：真实查看/清记录/删会话 */
    private void more() {
        final YuelRepo r = YuelRepo.get(this);
        final YuelModels.Conv cv = r.conv(convId);
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(cv == null ? "会话" : cv.name)
            .setItems(new String[]{"会话信息", "清空聊天记录", "删除会话"},
                new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) {
                            toast("会话 " + (cv == null ? convId : cv.name)
                                    + " · 类型 " + (cv == null ? 0 : cv.kind)
                                    + " · 消息 " + r.db().messages(convId).size() + " 条");
                        } else if (w == 1) {
                            r.db().exec("DELETE FROM messages WHERE conv_id=?", convId);
                            r.db().exec("UPDATE conversations SET badge=0,summary='' WHERE id=?", convId);
                            YuelBus.get().post("message"); render(); toast("已清空");
                        } else {
                            r.deleteConv(convId); finish(); toast("已删除会话");
                        }
                    }
                }).show();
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
