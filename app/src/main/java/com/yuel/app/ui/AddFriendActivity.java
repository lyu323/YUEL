package com.yuel.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.yuel.app.data.YuelRepo;

/** 真实加好友/群：输入 YUEL 号 → 落 SQLite 联系人表 → 建会话。 */
public final class AddFriendActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(UiKit.bg());
        root.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 24), UiKit.dp(this, 18), UiKit.dp(this, 18));
        root.addView(UiKit.text(this, "加好友 / 群", 20, UiKit.text(), true));
        final EditText id = new EditText(this); id.setHint("对方 YUEL 号 / ID");
        id.setTextColor(UiKit.text()); root.addView(id);
        final EditText name = new EditText(this); name.setHint("备注名（可留空）");
        name.setTextColor(UiKit.text()); root.addView(name);
        TextView ok = UiKit.button(this, "添加并创建会话", UiKit.brand());
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String x = id.getText().toString().trim();
                if (x.isEmpty()) { id.setError("必填"); return; }
                String n = name.getText().toString().trim();
                YuelRepo r = YuelRepo.get(AddFriendActivity.this);
                r.addContact(x, n.isEmpty() ? x : n);
                String cid = r.findOrCreateConv(x, n.isEmpty() ? x : n, 0);
                Intent i = new Intent(AddFriendActivity.this, ChatActivity.class);
                i.putExtra("conv", cid); startActivity(i); finish();
            }
        });
        root.addView(ok);
        TextView qr = UiKit.button(this, "我的二维码（让对方扫）", UiKit.green());
        qr.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(AddFriendActivity.this, QrActivity.class)); }
        });
        root.addView(qr);
        setContentView(root);
    }
}
