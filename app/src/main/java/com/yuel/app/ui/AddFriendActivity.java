package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.data.YuelBus;
import com.yuel.app.data.YuelModels;
import com.yuel.app.data.YuelRepo;
import com.yuel.app.net.YuelTransport;

/** 加好友/群：局域网已发现对端一键添加 + 手动 YUEL 号 + 扫名片，全部真实落库并建定向会话。 */
public final class AddFriendActivity extends AppCompatActivity implements YuelBus.Listener {
    private LinearLayout peersBox;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 20), UiKit.dp(this, 18), UiKit.dp(this, 18));
        root.addView(UiKit.text(this, "加好友 / 群", 20, UiKit.text(), true));
        final EditText id = new EditText(this); id.setHint("对方 YUEL 号 / ID");
        id.setTextColor(UiKit.text()); root.addView(id);
        final EditText name = new EditText(this); name.setHint("备注名（可留空）");
        name.setTextColor(UiKit.text()); root.addView(name);
        TextView ok = UiKit.button(this, "按 YUEL 号添加并创建会话", UiKit.brand());
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String x = id.getText().toString().trim();
                if (x.isEmpty()) { id.setError("必填"); return; }
                String n = name.getText().toString().trim();
                YuelRepo r = YuelRepo.get(AddFriendActivity.this);
                if (!r.addContact(x, n.isEmpty() ? x : n)) { toast("ID 无效或不能添加自己"); return; }
                String cid = r.findOrCreateConv(x, n.isEmpty() ? x : n, 0);
                toast("已添加，定向会话已建立（同 WiFi 可发消息）");
                Intent i = new Intent(AddFriendActivity.this, ChatActivity.class);
                i.putExtra("conv", cid); startActivity(i); finish();
            }
        });
        root.addView(ok);
        TextView qr = UiKit.button(this, "扫名片 / 我的二维码", UiKit.green());
        qr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new androidx.appcompat.app.AlertDialog.Builder(AddFriendActivity.this)
                    .setTitle("二维码加好友")
                    .setItems(new String[]{"扫对方名片", "显示我的二维码"}, new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int w) {
                            startActivity(new Intent(AddFriendActivity.this,
                                w == 0 ? ScanActivity.class : QrActivity.class));
                        }
                    }).show();
            }
        });
        root.addView(qr);
        TextView refresh = UiKit.button(this, "刷新局域网发现", UiKit.brand());
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                YuelTransport.get().sendHello(true, null);
                toast("已广播发现包，稍候列表刷新");
            }
        });
        root.addView(refresh);
        peersBox = new LinearLayout(this); peersBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(peersBox);
        setContentView(root);
        render();
        YuelBus.get().register(this);
    }
    @Override protected void onDestroy() { YuelBus.get().unregister(this); super.onDestroy(); }
    @Override public void onDataChanged(String reason) { render(); }

    private void render() {
        peersBox.removeAllViews();
        YuelRepo r = YuelRepo.get(this);
        LinearLayout card = UiKit.card(this);
        card.addView(UiKit.text(this, "局域网已发现 " + r.db().peers().size() + " 台设备（点击即加好友）",
                14, UiKit.brand(), true));
        for (final YuelModels.Peer p : r.db().peers()) {
            LinearLayout row = UiKit.conversationRow(this, p.name, p.id + " · " + p.ip, "在线",
                    0, 1, 0, true, new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            YuelRepo repo = YuelRepo.get(AddFriendActivity.this);
                            repo.addPeerAsContact(p.id);
                            String cid = repo.findOrCreateConv(p.id, p.name, 0);
                            toast("已添加 " + p.name + "，消息将定向发往 " + p.ip);
                            Intent i = new Intent(AddFriendActivity.this, ChatActivity.class);
                            i.putExtra("conv", cid); startActivity(i);
                        }
                    });
            card.addView(row);
        }
        if (r.db().peers().isEmpty())
            card.addView(UiKit.text(this, "暂无对端：两台设备连同一 WiFi，各装 YUEL 并打开即可互相发现", 12, UiKit.sub(), false));
        peersBox.addView(card);
    }
    private void toast(String s) { try { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); } catch (Throwable ignored) {} }
}
